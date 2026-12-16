package com.example.proyecto_final_lot.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.UUID

data class Telemetria(
    val humedad: Int?,
    val temperatura: Int?,
    val lluvia: Boolean?,
    val alarmaActiva: Boolean?,
    // true = el Arduino informó "--" (sensor desconectado); null = la línea no habla de ese sensor
    val fallaDht: Boolean?,
    val fallaLluvia: Boolean?
)

// Cada dato se busca por separado, así sirve con distintos formatos del Arduino:
//   "H: 45% | T: 24C | Lluvia: NO | Alarma: ACTIVA"
//   "H:45.5,T:24.3"   "Humedad=45 Temperatura=24 °C"   "T: 24C | H: --%"
private const val SIN_LECTURA = "--"
private const val NUM = """(-?\d+(?:\.\d+)?|--)"""
private val REGEX_HUMEDAD = Regex("""\bH(?:umedad)?\s*[:=]\s*$NUM""", RegexOption.IGNORE_CASE)
private val REGEX_TEMP = Regex("""\bT(?:emp(?:eratura)?)?\s*[:=]\s*$NUM""", RegexOption.IGNORE_CASE)
private val REGEX_LLUVIA = Regex("""Lluvia\s*[:=]\s*(S[IÍ]|NO|--)""", RegexOption.IGNORE_CASE)
private val REGEX_ALARMA = Regex("""Alarma\s*[:=]?\s*(ACTIVA|SILENCIADA)""", RegexOption.IGNORE_CASE) // también "Alarma ACTIVADA"

private fun aEntero(texto: String?): Int? =
    texto?.toDoubleOrNull()?.let { Math.round(it).toInt() }

/** Convierte una línea del Arduino en datos. Devuelve null si no trae ninguno. */
internal fun interpretarReporte(linea: String): Telemetria? {
    val h = REGEX_HUMEDAD.find(linea)?.groupValues?.get(1)
    val t = REGEX_TEMP.find(linea)?.groupValues?.get(1)
    val lluvia = REGEX_LLUVIA.find(linea)?.groupValues?.get(1)
    val alarma = REGEX_ALARMA.find(linea)?.groupValues?.get(1)
    if (h == null && t == null && lluvia == null && alarma == null) return null

    return Telemetria(
        humedad = aEntero(h),
        temperatura = aEntero(t),
        lluvia = lluvia?.takeIf { it != SIN_LECTURA }?.let { !it.equals("NO", ignoreCase = true) },
        alarmaActiva = when (alarma?.uppercase()) {
            "ACTIVA" -> true
            "SILENCIADA" -> false
            else -> null
        },
        fallaDht = if (h == null && t == null) null else h == SIN_LECTURA || t == SIN_LECTURA,
        fallaLluvia = lluvia?.let { it == SIN_LECTURA }
    )
}

@SuppressLint("MissingPermission")
class BluetoothHC(
    contexto: Context,
    private val alCambiarEstado: (String) -> Unit,
    private val alRecibirDatos: (Telemetria) -> Unit,
    private val alRecibirMensaje: (String) -> Unit,
    private val alFallar: (BluetoothDevice) -> Unit = {}
) {
    companion object {
        private val SPP_UUID: UUID = UUID.fromString(
            "00001101-0000-1000-8000-00805F9B34FB"
        )

        // ---- Bluetooth LE (módulos "HC-06" que en realidad son BLE: HM-10, JDY, CC2541...) ----
        // Canal serie típico de estos módulos: servicio FFE0, característica FFE1 (lee y escribe)
        private val UUID_FFE1: UUID = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")
        // Nordic UART (otros módulos BLE): RX = escribir, TX = notificaciones
        private val UUID_NUS_RX: UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
        private val UUID_NUS_TX: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
        // Descriptor estándar para activar las notificaciones
        private val UUID_CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val TIEMPO_MAXIMO_BLE = 15_000L
    }

    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var sesion = 0

    @Volatile
    private var socket: BluetoothSocket? = null

    @Volatile
    private var salida: OutputStream? = null

    private val bloqueoEscritura = Any()

    private val contexto = contexto.applicationContext

    // Estado de la conexión BLE
    @Volatile
    private var gatt: BluetoothGatt? = null

    @Volatile
    private var caracEscritura: BluetoothGattCharacteristic? = null

    private val bufferBle = StringBuilder()

    fun conectar(dispositivo: BluetoothDevice) {
        desconectarInterno()

        val id = sesion

        publicar(id) {
            alCambiarEstado("Conectando...")
            alRecibirMensaje("Conectando con ${dispositivo.name ?: "dispositivo Bluetooth"}...")
        }

        // El módulo de la maqueta es BLE: se usa GATT en vez del puerto serie clásico
        if (dispositivo.type == BluetoothDevice.DEVICE_TYPE_LE) {
            conectarBle(dispositivo, id)
            return
        }

        Thread {
            var conexion: BluetoothSocket? = null
            var conectado = false

            try {
                // cancelDiscovery() es asíncrono: si se conecta mientras la búsqueda
                // sigue activa, connect() falla. Se espera a que termine de verdad.
                try {
                    @Suppress("DEPRECATION")
                    val adaptador = BluetoothAdapter.getDefaultAdapter()
                    adaptador?.cancelDiscovery()
                    var espera = 0
                    while (adaptador?.isDiscovering == true && espera < 3000) {
                        Thread.sleep(100)
                        espera += 100
                    }
                } catch (_: SecurityException) {
                }
                Thread.sleep(300)

                conexion = abrirConexion(dispositivo, id)

                if (id != sesion) {
                    conexion.close()
                    return@Thread
                }

                socket = conexion
                salida = conexion.outputStream
                conectado = true

                publicar(id) {
                    alCambiarEstado("Conectado")
                    alRecibirMensaje("Conexión Bluetooth establecida correctamente")
                }

                val lector = BufferedReader(
                    InputStreamReader(
                        conexion.inputStream,
                        Charsets.UTF_8
                    )
                )

                while (id == sesion) {
                    val linea = lector.readLine()
                        ?: throw IOException("El dispositivo cerró la comunicación")

                    procesar(id, linea.trim())
                }

            } catch (e: Exception) {
                if (id == sesion) {
                    val mensaje = e.message ?: e.javaClass.simpleName

                    if (conectado) {
                        publicar(id) {
                            alRecibirMensaje(
                                "Se interrumpió la conexión: $mensaje"
                            )
                        }
                    } else {
                        publicar(id) {
                            alRecibirMensaje(
                                "No se pudo conectar: $mensaje"
                            )
                            alFallar(dispositivo)
                        }
                    }
                }

            } finally {
                try {
                    conexion?.close()
                } catch (_: Exception) {
                }

                if (id == sesion) {
                    socket = null
                    salida = null

                    publicar(id) {
                        alCambiarEstado("Desconectado")
                    }
                }
            }
        }.apply {
            name = "Bluetooth-HC06"
            isDaemon = true
            start()
        }
    }

    /**
     * Intenta abrir el canal con el HC-06 de tres formas distintas:
     *  1. SPP seguro (por UUID)
     *  2. SPP inseguro (por UUID)
     *  3. Directo al canal RFCOMM 1 (truco clásico para HC-05/HC-06,
     *     soluciona el error "read failed, socket might closed or timeout")
     * Si las tres fallan, espera 1 segundo y lo intenta todo otra vez.
     */
    private fun abrirConexion(
        dispositivo: BluetoothDevice,
        id: Int
    ): BluetoothSocket {
        val errores = mutableListOf<String>()

        val metodos: List<Pair<String, () -> BluetoothSocket>> = listOf(
            "SPP seguro" to {
                dispositivo.createRfcommSocketToServiceRecord(SPP_UUID)
            },
            "SPP inseguro" to {
                dispositivo.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
            },
            "Canal 1" to {
                dispositivo.javaClass
                    .getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                    .invoke(dispositivo, 1) as BluetoothSocket
            }
        )

        repeat(2) { ronda ->
            for ((nombre, crear) in metodos) {
                // Si el usuario canceló o eligió otro dispositivo, se deja de intentar
                if (id != sesion) throw IOException("Conexión cancelada")

                var conexion: BluetoothSocket? = null
                try {
                    conexion = crear()
                    conexion.connect()
                    return conexion
                } catch (e: Exception) {
                    errores.add("$nombre: ${e.message ?: e.javaClass.simpleName}")
                    try {
                        conexion?.close()
                    } catch (_: Exception) {
                    }
                    // El HC-06 necesita un momento después de un intento fallido
                    Thread.sleep(600)
                }
            }

            // El HC-06 a veces necesita una pausa (sobre todo justo después de vincular)
            if (ronda == 0) Thread.sleep(1000)
        }

        throw IOException(errores.takeLast(3).joinToString(" | "))
    }

    fun desconectar() {
        desconectarInterno()

        main.post {
            alCambiarEstado("Desconectado")
        }
    }

    private fun desconectarInterno() {
        sesion++

        try {
            socket?.close()
        } catch (_: Exception) {
        }

        socket = null
        salida = null

        val g = gatt
        gatt = null
        caracEscritura = null
        synchronized(bufferBle) { bufferBle.setLength(0) }
        try {
            g?.disconnect()
            g?.close()
        } catch (_: Exception) {
        }
    }

    fun enviar(comando: Char) {
        val g = gatt
        val c = caracEscritura
        if (g != null && c != null) {
            enviarBle(g, c, byteArrayOf(comando.code.toByte()))
            return
        }

        Thread {
            try {
                synchronized(bloqueoEscritura) {
                    val flujo = salida
                        ?: throw IOException("No existe conexión Bluetooth")

                    flujo.write(comando.code)
                    flujo.flush()
                }
            } catch (e: Exception) {
                main.post {
                    alRecibirMensaje(
                        "Error enviando comando: ${e.message}"
                    )
                }
            }
        }.apply {
            name = "Bluetooth-Enviar"
            isDaemon = true
            start()
        }
    }

    // ======================= Bluetooth LE =======================

    private fun conectarBle(dispositivo: BluetoothDevice, id: Int) {
        try {
            @Suppress("DEPRECATION")
            BluetoothAdapter.getDefaultAdapter()?.cancelDiscovery()
        } catch (_: SecurityException) {
        }

        val nuevo = dispositivo.connectGatt(contexto, false, callbackBle(id, dispositivo), BluetoothDevice.TRANSPORT_LE)
        if (nuevo == null) {
            publicar(id) {
                alRecibirMensaje("No se pudo conectar: el teléfono no abrió la conexión BLE")
                alFallar(dispositivo)
                alCambiarEstado("Desconectado")
            }
            return
        }
        gatt = nuevo

        // Si en 15 s no quedó lista, se cancela
        main.postDelayed({
            if (id == sesion && caracEscritura == null) {
                desconectarInterno()
                alRecibirMensaje("No se pudo conectar: el módulo no respondió (tiempo agotado)")
                alFallar(dispositivo)
                alCambiarEstado("Desconectado")
            }
        }, TIEMPO_MAXIMO_BLE)
    }

    private fun callbackBle(id: Int, dispositivo: BluetoothDevice) = object : BluetoothGattCallback() {
        private var listo = false

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, nuevoEstado: Int) {
            if (id != sesion) {
                g.close()
                return
            }
            if (nuevoEstado == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                // Pedir paquetes más grandes; al responder se buscan los servicios
                if (!g.requestMtu(185)) g.discoverServices()
            } else if (nuevoEstado == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                val estabaListo = listo
                desconectarInterno()
                publicar(id + 1) { // desconectarInterno() ya avanzó la sesión
                    alRecibirMensaje(
                        if (estabaListo) "Se interrumpió la conexión con la maqueta"
                        else "No se pudo conectar (código BLE $status). Revisa que nada más esté conectado al módulo"
                    )
                    if (!estabaListo) alFallar(dispositivo)
                    alCambiarEstado("Desconectado")
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            if (id == sesion) g.discoverServices()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (id != sesion) return
            val todas = g.services.flatMap { it.characteristics }
            fun puedeEscribir(c: BluetoothGattCharacteristic) = c.properties and
                    (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
            fun notifica(c: BluetoothGattCharacteristic) = c.properties and
                    (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0

            // 1) FFE1 (HM-10/JDY)  2) Nordic UART  3) cualquiera que notifique y acepte escritura
            val ffe1 = todas.firstOrNull { it.uuid == UUID_FFE1 }
            val lectura = ffe1 ?: todas.firstOrNull { it.uuid == UUID_NUS_TX }
                ?: todas.firstOrNull { notifica(it) && puedeEscribir(it) }
            val escritura = ffe1 ?: todas.firstOrNull { it.uuid == UUID_NUS_RX }
                ?: lectura?.takeIf { puedeEscribir(it) }

            if (lectura == null || escritura == null) {
                val servicios = g.services.joinToString { it.uuid.toString().substring(4, 8) }
                desconectarInterno()
                publicar(id + 1) {
                    alRecibirMensaje("No se encontró el canal serie del módulo (servicios: $servicios)")
                    alFallar(dispositivo)
                    alCambiarEstado("Desconectado")
                }
                return
            }

            g.setCharacteristicNotification(lectura, true)
            val cccd = lectura.getDescriptor(UUID_CCCD)
            if (cccd == null) {
                marcarListo(g, escritura)
                return
            }
            val valor = if (lectura.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0)
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeDescriptor(cccd, valor)
            } else {
                @Suppress("DEPRECATION")
                cccd.value = valor
                @Suppress("DEPRECATION")
                g.writeDescriptor(cccd)
            }
            // Se espera onDescriptorWrite para marcar la conexión como lista
            pendienteEscritura = escritura
        }

        private var pendienteEscritura: BluetoothGattCharacteristic? = null

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            val escritura = pendienteEscritura ?: return
            pendienteEscritura = null
            if (id == sesion) marcarListo(g, escritura)
        }

        private fun marcarListo(g: BluetoothGatt, escritura: BluetoothGattCharacteristic) {
            listo = true
            caracEscritura = escritura
            publicar(id) {
                alCambiarEstado("Conectado")
                alRecibirMensaje("Conexión Bluetooth establecida correctamente")
            }
        }

        // Android 13 o mayor
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, valor: ByteArray) {
            recibirBle(id, valor)
        }

        // Android 12 o menor
        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            c.value?.let { recibirBle(id, it) }
        }
    }

    /** Los datos BLE llegan en trozos de pocos bytes: se juntan hasta tener líneas completas. */
    private fun recibirBle(id: Int, bytes: ByteArray) {
        if (id != sesion) return
        val lineas = mutableListOf<String>()
        synchronized(bufferBle) {
            bufferBle.append(String(bytes, Charsets.UTF_8))
            while (true) {
                val fin = bufferBle.indexOf("\n")
                if (fin < 0) break
                lineas += bufferBle.substring(0, fin)
                bufferBle.delete(0, fin + 1)
            }
            if (bufferBle.length > 1024) bufferBle.setLength(0) // por si nunca llega un salto de línea
        }
        lineas.forEach { procesar(id, it.trim()) }
    }

    private fun enviarBle(g: BluetoothGatt, c: BluetoothGattCharacteristic, datos: ByteArray) {
        val tipo = if (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0)
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT

        val enviado = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(c, datos, tipo) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                c.writeType = tipo
                @Suppress("DEPRECATION")
                c.value = datos
                @Suppress("DEPRECATION")
                g.writeCharacteristic(c)
            }
        } catch (_: Exception) {
            false
        }
        if (!enviado) main.post { alRecibirMensaje("Error enviando comando, intenta de nuevo") }
    }

    private fun procesar(id: Int, linea: String) {
        if (linea.isBlank()) return

        val datos = interpretarReporte(linea)
        publicar(id) {
            if (datos != null) alRecibirDatos(datos)
            // Los mensajes y respuestas como "Alarma SILENCIADA" también se muestran como aviso
            if (datos?.fallaDht == null) alRecibirMensaje(linea)
        }
    }

    private fun publicar(
        id: Int,
        accion: () -> Unit
    ) {
        main.post {
            if (id == sesion) {
                accion()
            }
        }
    }
}
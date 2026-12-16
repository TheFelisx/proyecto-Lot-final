package com.example.proyecto_final_lot

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.proyecto_final_lot.avisos.DetectorAlertas
import com.example.proyecto_final_lot.avisos.DetectorFalla
import com.example.proyecto_final_lot.avisos.DetectorFalla.Cambio
import com.example.proyecto_final_lot.avisos.Notificaciones
import com.example.proyecto_final_lot.avisos.ServicioMonitoreo
import com.example.proyecto_final_lot.bluetooth.BluetoothHC
import com.example.proyecto_final_lot.bluetooth.BuscadorBluetooth
import com.example.proyecto_final_lot.bluetooth.Telemetria
import com.example.proyecto_final_lot.ui.theme.Proyecto_final_lotTheme
import com.example.proyecto_final_lot.vistas.DispositivoUi
import com.example.proyecto_final_lot.vistas.LoginScreen
import com.example.proyecto_final_lot.vistas.MonitoreoScreen
import com.example.proyecto_final_lot.vistas.RecuperarScreen
import com.example.proyecto_final_lot.vistas.RegistroScreen
import com.example.proyecto_final_lot.vistas.colorFondoMonitoreo
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException

// Traducion de los errores técnicos de Firebase //
private fun mensajeError(e: Exception?): String = when (e) {
    is FirebaseAuthInvalidUserException,
    is FirebaseAuthInvalidCredentialsException -> "Correo o contraseña incorrectos"
    is FirebaseAuthUserCollisionException -> "Ese correo ya está registrado"
    is FirebaseAuthWeakPasswordException -> "La contraseña es demasiado débil"
    is FirebaseTooManyRequestsException -> "Demasiados intentos. Espera unos minutos"
    is FirebaseNetworkException -> "Sin conexión a internet"
    else -> "Ocurrió un error. Intenta de nuevo"
}

private const val CLAVE_NOCTURNO = "modo_nocturno"

/** La maqueta reporta cada 3 s: 15 s sin nada son cinco reportes perdidos. */
private const val TIEMPO_SIN_DATOS = 15_000L

class MainActivity : ComponentActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var bluetooth: BluetoothHC
    private lateinit var buscador: BuscadorBluetooth

    // ---- Datos reales de la maqueta (llegan por Bluetooth) ----
    private var humedadActual by mutableStateOf<Int?>(null)
    private var temperaturaActual by mutableStateOf<Int?>(null)
    private var lluviaActual by mutableStateOf<Boolean?>(null)
    private var alarmaActiva by mutableStateOf(true)
    private var estadoDeConexion by mutableStateOf("Desconectado")
    private var nombreConectado by mutableStateOf<String?>(null)
    private var ultimoMensaje by mutableStateOf<String?>(null)

    // ---- Modo nocturno (se guarda en el teléfono) ----
    private val ajustes by lazy { getSharedPreferences("ajustes", MODE_PRIVATE) }
    private var modoNocturno by mutableStateOf(false)

    // ---- Reconexión automática ----
    // Dirección de la maqueta elegida por el usuario. Mientras no sea null, si la conexión
    // se pierde se reintenta cada 5 segundos hasta volver a conectar.
    private var direccionAutomatica: String? = null
    private var intentosReconexion = 0
    private val temporizador = Handler(Looper.getMainLooper())
    private val reintentar = Runnable { reconectar() }

    // ---- Avisos en el celular (humedad alta y lluvia) ----
    private val detector = DetectorAlertas()
    private val notificaciones by lazy { Notificaciones(this) }

    // ---- Fallas: sensor desconectado o maqueta que dejó de enviar datos ----
    private var fallaDht = DetectorFalla()
    private var fallaLluvia = DetectorFalla()
    private var fallas by mutableStateOf<List<String>>(emptyList())
    private var sinDatos = false
    private val alQuedarSinDatos = Runnable {
        sinDatos = true
        borrarLecturas()
        actualizarFallas()
        notificaciones.avisarSinDatos(conectado = estadoDeConexion == "Conectado")
    }

    // ---- Selector de dispositivo ----
    private var dispositivos by mutableStateOf<List<DispositivoUi>>(emptyList())
    private var mostrarSelector by mutableStateOf(false)
    private var buscando by mutableStateOf(false)

    // Permisos de Bluetooth: Android 12+ (CONNECT y SCAN) o ubicación en Android 11 o menos
    private val pedirPermisosBluetooth =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            // Las notificaciones son opcionales: sin ellas igual se puede conectar
            if (permisosBluetooth().all { tienePermiso(it) }) abrirSelector()
            else ultimoMensaje = "Sin los permisos de Bluetooth no se puede buscar ni conectar a la maqueta"
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        auth = FirebaseAuth.getInstance()

        // Primera vez: sigue el tema del teléfono. Después: lo que el usuario haya elegido.
        modoNocturno = if (ajustes.contains(CLAVE_NOCTURNO)) {
            ajustes.getBoolean(CLAVE_NOCTURNO, false)
        } else {
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }

        bluetooth = BluetoothHC(
            contexto = this,
            alCambiarEstado = { estado ->
                estadoDeConexion = estado
                when (estado) {
                    "Conectado" -> {
                        temporizador.removeCallbacks(reintentar)
                        if (intentosReconexion > 0) ultimoMensaje = "Reconectado con la maqueta"
                        intentosReconexion = 0
                        // Por si conecta pero nunca llega un dato. Si ya se avisó, no se repite
                        if (!sinDatos) esperarDatos()
                    }
                    "Desconectado" -> {
                        borrarLecturas()
                        programarReconexion()
                    }
                }
            },
            alRecibirDatos = { alLlegarDatos(it) },
            alRecibirMensaje = { ultimoMensaje = it },
            alFallar = { alFallarConexion(it) }
        )

        buscador = BuscadorBluetooth(
            contexto = this,
            alEncontrar = { agregarDispositivo(it) },
            alTerminarBusqueda = { buscando = false }
        )

        enableEdgeToEdge()
        setContent {
            Proyecto_final_lotTheme(darkTheme = modoNocturno) {
                val navController = rememberNavController()

                // Pantalla actual (mientras NavHost arranca, se usa la de inicio)
                val rutaActual = navController.currentBackStackEntryAsState().value?.destination?.route
                    ?: if (auth.currentUser != null) "monitoreo" else "login"
                val enMonitoreo = rutaActual == "monitoreo"

                // Todas las pantallas siguen el modo claro/oscuro
                val barrasOscuras = modoNocturno
                DisposableEffect(barrasOscuras) {
                    val estilo = if (barrasOscuras) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = estilo, navigationBarStyle = estilo)
                    onDispose { }
                }

                var cargando by rememberSaveable { mutableStateOf(false) }
                var errorMensaje by rememberSaveable { mutableStateOf<String?>(null) }
                var exitoMensaje by rememberSaveable { mutableStateOf<String?>(null) }

                fun limpiarMensajes() {
                    errorMensaje = null
                    exitoMensaje = null
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = if (enMonitoreo) colorFondoMonitoreo(modoNocturno) else if (modoNocturno) Color(0xFF07142B) else Color(0xFFEAF3FF)
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        NavHost(
                            navController = navController,
                            // Si ya hay sesión guardada, entra directo al monitoreo
                            startDestination = if (auth.currentUser != null) "monitoreo" else "login"
                        ) {
                            // 1. LOGIN
                            composable("login") {
                                LoginScreen(
                                    cargando = cargando,
                                    error = errorMensaje,
                                    onIniciarSesion = { correo, clave ->
                                        cargando = true
                                        limpiarMensajes()
                                        auth.signInWithEmailAndPassword(correo, clave)
                                            .addOnCompleteListener { task ->
                                                cargando = false
                                                if (task.isSuccessful) {
                                                    navController.navigate("monitoreo") {
                                                        popUpTo("login") { inclusive = true }
                                                    }
                                                } else {
                                                    errorMensaje = mensajeError(task.exception)
                                                }
                                            }
                                    },
                                    onIrARegistro = {
                                        limpiarMensajes()
                                        navController.navigate("register")
                                    },
                                    onIrARecuperar = {
                                        limpiarMensajes()
                                        navController.navigate("recuperar")
                                    },
                                    modoNocturno = modoNocturno,
                                    onCambiarModoNocturno = { cambiarModoNocturno(it) }
                                )
                            }

                            // 2. REGISTRO
                            composable("register") {
                                RegistroScreen(
                                    cargando = cargando,
                                    error = errorMensaje,
                                    onRegistrar = { correo, clave ->
                                        cargando = true
                                        limpiarMensajes()
                                        auth.createUserWithEmailAndPassword(correo, clave)
                                            .addOnCompleteListener { task ->
                                                cargando = false
                                                if (task.isSuccessful) {
                                                    navController.navigate("monitoreo") {
                                                        popUpTo("login") { inclusive = true }
                                                    }
                                                } else {
                                                    errorMensaje = mensajeError(task.exception)
                                                }
                                            }
                                    },
                                    onVolverALogin = {
                                        limpiarMensajes()
                                        navController.popBackStack()
                                    },
                                    modoNocturno = modoNocturno,
                                    onCambiarModoNocturno = { cambiarModoNocturno(it) }
                                )
                            }

                            // 3. RECUPERAR CONTRASEÑA
                            composable("recuperar") {
                                RecuperarScreen(
                                    cargando = cargando,
                                    error = errorMensaje,
                                    mensajeExito = exitoMensaje,
                                    onEnviarCorreo = { correo ->
                                        cargando = true
                                        limpiarMensajes()
                                        auth.sendPasswordResetEmail(correo)
                                            .addOnCompleteListener { task ->
                                                cargando = false
                                                if (task.isSuccessful) {
                                                    exitoMensaje = "Si el correo está registrado, recibirás un enlace para crear una contraseña nueva."
                                                } else {
                                                    errorMensaje = mensajeError(task.exception)
                                                }
                                            }
                                    },
                                    onVolverALogin = {
                                        limpiarMensajes()
                                        navController.popBackStack()
                                    },
                                    modoNocturno = modoNocturno,
                                    onCambiarModoNocturno = { cambiarModoNocturno(it) }
                                )
                            }

                            // 4. MONITOREO (IoT)
                            composable("monitoreo") {
                                // "Atrás" minimiza en vez de cerrar: si se cerrara, se cortaría
                                // la conexión y no llegarían los avisos
                                BackHandler { moveTaskToBack(true) }
                                MonitoreoScreen(
                                    humedad = humedadActual,
                                    temperatura = temperaturaActual,
                                    lluvia = lluviaActual,
                                    alarmaActiva = alarmaActiva,
                                    estadoConexion = estadoDeConexion,
                                    nombreDispositivo = nombreConectado,
                                    ultimoMensaje = ultimoMensaje,
                                    fallas = fallas,
                                    modoNocturno = modoNocturno,
                                    onCambiarModoNocturno = { cambiarModoNocturno(it) },
                                    dispositivos = dispositivos,
                                    mostrarSelector = mostrarSelector,
                                    buscando = buscando,
                                    onBuscar = { buscarDispositivos() },
                                    onConectar = { alPresionarConectar() },
                                    onElegirDispositivo = { direccion -> conectarA(direccion) },
                                    onCerrarSelector = { cerrarSelector() },
                                    onSilenciar = { bluetooth.enviar('S') },
                                    onActivarAlarma = { bluetooth.enviar('B') },
                                    onCerrarSesion = {
                                        auth.signOut()
                                        detenerReconexion()
                                        bluetooth.desconectar()
                                        ultimoMensaje = null
                                        limpiarMensajes()
                                        navController.navigate("login") {
                                            popUpTo("monitoreo") { inclusive = true }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        buscador.liberar()
        detenerReconexion()
        // Siempre se cierra: si quedara abierta, el HC-06 (que acepta una sola conexión)
        // rechazaría la siguiente.
        bluetooth.desconectar()
    }

    // ---------------- Datos, alertas y fallas ----------------

    private fun alLlegarDatos(d: Telemetria) {
        d.alarmaActiva?.let { alarmaActiva = it }

        d.fallaDht?.let { falla ->
            humedadActual = d.humedad
            temperaturaActual = d.temperatura
            when (fallaDht.revisar(falla)) {
                Cambio.FALLO -> notificaciones.avisarFallaHumedad()
                Cambio.RECUPERADO -> notificaciones.quitarFallaHumedad()
                Cambio.NINGUNO -> Unit
            }
            d.humedad?.let { if (detector.humedadPasoElLimite(it)) notificaciones.avisarHumedad(it) }
        }
        d.fallaLluvia?.let { falla ->
            lluviaActual = d.lluvia
            when (fallaLluvia.revisar(falla)) {
                Cambio.FALLO -> notificaciones.avisarFallaLluvia()
                Cambio.RECUPERADO -> notificaciones.quitarFallaLluvia()
                Cambio.NINGUNO -> Unit
            }
            d.lluvia?.let { if (detector.empezoALlover(it)) notificaciones.avisarLluvia() }
        }

        if (sinDatos) {
            sinDatos = false
            notificaciones.quitarSinDatos()
        }
        esperarDatos()
        actualizarFallas()
    }

    /** Reinicia la cuenta: si no llega otro dato a tiempo, se avisa. */
    private fun esperarDatos() {
        temporizador.removeCallbacks(alQuedarSinDatos)
        temporizador.postDelayed(alQuedarSinDatos, TIEMPO_SIN_DATOS)
    }

    private fun borrarLecturas() {
        humedadActual = null
        temperaturaActual = null
        lluviaActual = null
    }

    private fun actualizarFallas() {
        fallas = if (sinDatos) listOf("La maqueta dejó de enviar datos") else listOfNotNull(
            "Sensor de humedad desconectado".takeIf { fallaDht.enFalla },
            "Sensor de lluvia desconectado".takeIf { fallaLluvia.enFalla }
        )
    }

    /** Al cerrar sesión o elegir otra maqueta se parte de cero. */
    private fun reiniciarFallas() {
        temporizador.removeCallbacks(alQuedarSinDatos)
        fallaDht = DetectorFalla()
        fallaLluvia = DetectorFalla()
        sinDatos = false
        fallas = emptyList()
        notificaciones.quitarFallaHumedad()
        notificaciones.quitarFallaLluvia()
        notificaciones.quitarSinDatos()
    }

    // ---------------- Modo nocturno ----------------

    private fun cambiarModoNocturno(activado: Boolean) {
        modoNocturno = activado
        ajustes.edit().putBoolean(CLAVE_NOCTURNO, activado).apply()
    }

    // ---------------- Bluetooth ----------------

    /** Permisos que hacen falta según la versión de Android. */
    private fun permisosBluetooth(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    /** Desde Android 13 hay que pedir permiso para mostrar notificaciones. */
    private fun permisoNotificaciones(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            emptyArray()
        }

    private fun tienePermiso(permiso: String): Boolean =
        ContextCompat.checkSelfPermission(this, permiso) == PackageManager.PERMISSION_GRANTED

    private fun alPresionarConectar() {
        val faltan = (permisosBluetooth() + permisoNotificaciones()).filterNot { tienePermiso(it) }
        if (faltan.isNotEmpty()) pedirPermisosBluetooth.launch(faltan.toTypedArray())
        else abrirSelector()
    }

    // Se llama solo después de comprobar los permisos
    @SuppressLint("MissingPermission")
    private fun abrirSelector() {
        val adaptador = getSystemService(BluetoothManager::class.java)?.adapter
        when {
            adaptador == null -> ultimoMensaje = "Este dispositivo no tiene Bluetooth"
            !adaptador.isEnabled -> ultimoMensaje = "Activa el Bluetooth e intenta de nuevo"
            else -> {
                // Primero los ya vinculados; la búsqueda agrega los demás
                dispositivos = ordenar(adaptador.bondedDevices.map {
                    DispositivoUi(it.name ?: "Sin nombre", it.address, true)
                })
                mostrarSelector = true
                // Solo se busca sola si no hay ninguno vinculado: una búsqueda activa hace
                // fallar la conexión. Para buscar otros está el botón "Buscar de nuevo".
                if (dispositivos.isEmpty()) buscarDispositivos() else buscando = false
            }
        }
    }

    private fun buscarDispositivos() {
        buscando = buscador.iniciarBusqueda()
        if (!buscando) {
            ultimoMensaje = "No se pudo iniciar la búsqueda. Revisa que el Bluetooth esté activado" +
                    " (en Android 11 o menos, también la ubicación del celular)"
        }
    }

    private fun cerrarSelector() {
        buscador.detenerBusqueda()
        buscando = false
        mostrarSelector = false
    }

    /** Agrega (o actualiza) un dispositivo encontrado por la búsqueda. */
    @SuppressLint("MissingPermission")
    private fun agregarDispositivo(d: BluetoothDevice) {
        val nuevo = DispositivoUi(d.name ?: "Sin nombre", d.address, d.bondState == BluetoothDevice.BOND_BONDED)
        val existe = dispositivos.any { it.direccion == nuevo.direccion }
        dispositivos = ordenar(
            if (existe) dispositivos.map {
                if (it.direccion == nuevo.direccion && nuevo.nombre != "Sin nombre") nuevo else it
            } else dispositivos + nuevo
        )
    }

    /** Los que parecen HC-05/HC-06 van primero. */
    private fun ordenar(lista: List<DispositivoUi>): List<DispositivoUi> =
        lista.sortedWith(
            compareByDescending<DispositivoUi> { it.nombre.contains("HC", ignoreCase = true) }
                .thenByDescending { it.vinculado }
        )

    @SuppressLint("MissingPermission")
    private fun conectarA(direccion: String) {
        buscador.detenerBusqueda()
        buscando = false
        mostrarSelector = false

        val adaptador = getSystemService(BluetoothManager::class.java)?.adapter ?: return
        ultimoMensaje = null
        nombreConectado = dispositivos.firstOrNull { it.direccion == direccion }?.nombre
        // Desde ahora, si esta maqueta se desconecta, se reconecta sola
        temporizador.removeCallbacks(reintentar)
        direccionAutomatica = direccion
        reiniciarFallas()
        intentosReconexion = 0
        // Para seguir recibiendo datos (y avisar) con la app minimizada o la pantalla apagada
        ServicioMonitoreo.iniciar(this)
        val dispositivo = adaptador.getRemoteDevice(direccion)

        // Los módulos BLE no necesitan vincularse con PIN: se conecta directo
        if (dispositivo.bondState == BluetoothDevice.BOND_BONDED ||
            dispositivo.type == BluetoothDevice.DEVICE_TYPE_LE
        ) {
            bluetooth.conectar(dispositivo)
        } else {
            // Dispositivo nuevo: primero se vincula (Android pide el PIN) y luego se conecta
            estadoDeConexion = "Conectando..."
            ultimoMensaje = "Vinculando con el PIN 1234..."
            buscador.vincular(
                dispositivo,
                alListo = {
                    ultimoMensaje = null
                    bluetooth.conectar(dispositivo)
                },
                alFallar = {
                    estadoDeConexion = "Desconectado"
                    ultimoMensaje = "No se pudo vincular. Verifica que el PIN sea 1234 o 0000 e intenta de nuevo"
                }
            )
        }
    }

    /** Un fallo de socket no significa que el emparejamiento esté dañado.
     * Se conserva el vínculo del sistema y se informa el error para poder diagnosticarlo. */
    private fun alFallarConexion(dispositivo: BluetoothDevice) {
        estadoDeConexion = "Desconectado"
        if (direccionAutomatica != null) return // el mensaje lo pone programarReconexion()
        ultimoMensaje = (ultimoMensaje?.let { "$it\n\n" } ?: "") +
                "Revisa que la maqueta esté encendida (LED del HC-06 parpadeando) y que " +
                "ninguna otra aplicación o teléfono esté conectado a ${dispositivo.address}."
    }

    // ---------------- Reconexión automática ----------------

    private fun programarReconexion() {
        if (direccionAutomatica == null) return
        temporizador.removeCallbacks(reintentar)
        temporizador.postDelayed(reintentar, 5_000)
        ultimoMensaje = if (intentosReconexion == 0) "Se perdió la conexión. Reconectando en 5 segundos..."
        else "No se pudo reconectar (intento $intentosReconexion). Reintentando en 5 segundos..."
    }

    @SuppressLint("MissingPermission")
    private fun reconectar() {
        val direccion = direccionAutomatica ?: return
        if (estadoDeConexion == "Conectado" || estadoDeConexion == "Conectando...") return

        val adaptador = getSystemService(BluetoothManager::class.java)?.adapter
        if (adaptador == null || !adaptador.isEnabled) {
            // Con el Bluetooth apagado no se puede: se vuelve a revisar en 5 s
            intentosReconexion++
            temporizador.postDelayed(reintentar, 5_000)
            ultimoMensaje = "El Bluetooth está apagado. Actívalo para reconectar con la maqueta"
            return
        }
        intentosReconexion++
        try {
            bluetooth.conectar(adaptador.getRemoteDevice(direccion))
        } catch (_: SecurityException) {
            detenerReconexion()
            ultimoMensaje = "Falta el permiso de Bluetooth. Toca Conectar para darlo"
        }
    }

    private fun detenerReconexion() {
        direccionAutomatica = null
        intentosReconexion = 0
        temporizador.removeCallbacks(reintentar)
        reiniciarFallas()
        ServicioMonitoreo.detener(this)
    }
}

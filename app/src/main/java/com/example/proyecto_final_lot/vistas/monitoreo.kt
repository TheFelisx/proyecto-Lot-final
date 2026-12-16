package com.example.proyecto_final_lot.vistas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Dispositivo Bluetooth que se muestra en el selector (vinculado o encontrado en la búsqueda). */
data class DispositivoUi(val nombre: String, val direccion: String, val vinculado: Boolean = true)

private class Paleta(
    val fondo: Color, val tarjeta: Color, val tarjetaSecundaria: Color,
    val titulo: Color, val secundario: Color, val humedad: Color,
    val temperatura: Color, val abierta: Color, val cerrada: Color,
    val acento: Color, val borde: Color
)

private val PaletaDia = Paleta(
    fondo = Color(0xFFF1F6FF), tarjeta = Color.White, tarjetaSecundaria = Color(0xFFE7F0FF),
    titulo = Color(0xFF102653), secundario = Color(0xFF61718F), humedad = Color(0xFF1687F8),
    temperatura = Color(0xFFFF455B), abierta = Color(0xFF0AA66A), cerrada = Color(0xFFE63950),
    acento = Color(0xFF0868E8), borde = Color(0xFFD6E4FA)
)

private val PaletaNoche = Paleta(
    fondo = Color(0xFF081326), tarjeta = Color(0xFF172640), tarjetaSecundaria = Color(0xFF203451),
    titulo = Color(0xFFF2F6FF), secundario = Color(0xFFB5C5E2), humedad = Color(0xFF27B9F4),
    temperatura = Color(0xFFFF526B), abierta = Color(0xFF28D887), cerrada = Color(0xFFFF526B),
    acento = Color(0xFF12A8F5), borde = Color(0xFF2B4162)
)

fun colorFondoMonitoreo(nocturno: Boolean): Color = if (nocturno) PaletaNoche.fondo else PaletaDia.fondo

@Composable
fun MonitoreoScreen(
    humedad: Int?, temperatura: Int?, lluvia: Boolean?, alarmaActiva: Boolean,
    estadoConexion: String, nombreDispositivo: String?, ultimoMensaje: String?, fallas: List<String>, modoNocturno: Boolean,
    onCambiarModoNocturno: (Boolean) -> Unit, dispositivos: List<DispositivoUi>, mostrarSelector: Boolean,
    buscando: Boolean, onBuscar: () -> Unit,
    onConectar: () -> Unit, onElegirDispositivo: (String) -> Unit, onCerrarSelector: () -> Unit,
    onSilenciar: () -> Unit, onActivarAlarma: () -> Unit, onCerrarSesion: () -> Unit
) {
    val p = if (modoNocturno) PaletaNoche else PaletaDia
    val conectado = estadoConexion == "Conectado"
    val colorSenal = when (estadoConexion) {
        "Conectado" -> p.abierta
        "Conectando..." -> Color(0xFFFFB547)
        else -> p.cerrada
    }
    val iconoBluetooth = when (estadoConexion) {
        "Conectado" -> Icons.Default.BluetoothConnected
        "Conectando..." -> Icons.Default.Bluetooth
        else -> Icons.Default.BluetoothDisabled
    }

    // Selector de dispositivos: vinculados + los que encuentra la búsqueda
    if (mostrarSelector) {
        AlertDialog(
            onDismissRequest = onCerrarSelector,
            containerColor = p.tarjeta,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Selecciona tu maqueta", color = p.titulo, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (buscando) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = p.acento)
                    }
                }
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        if (buscando) "Buscando dispositivos cercanos..." else "Búsqueda terminada",
                        color = p.secundario, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    if (dispositivos.isEmpty()) {
                        Text(
                            "Aún no se encontró nada. Verifica que el LED del HC-06 parpadee rápido.",
                            color = p.secundario, fontSize = 13.sp
                        )
                    }
                    dispositivos.forEach { d ->
                        TextButton(onClick = { onElegirDispositivo(d.direccion) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(d.nombre, color = p.titulo, fontWeight = FontWeight.Bold)
                                Text(d.direccion, color = p.secundario, fontSize = 12.sp)
                                Text(
                                    if (d.vinculado) "Vinculado" else "Nuevo · se pedirá el PIN (1234 o 0000)",
                                    color = if (d.vinculado) p.abierta else p.acento,
                                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onBuscar, enabled = !buscando) { Text("Buscar de nuevo", color = p.acento) }
            },
            dismissButton = { TextButton(onClick = onCerrarSelector) { Text("Cancelar", color = p.secundario) } }
        )
    }

    Column(
        Modifier.fillMaxSize().background(p.fondo).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Encabezado y modo claro/oscuro
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Monitoreo IoT", color = p.titulo, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text("Humedad, temperatura y lluvia", color = p.secundario, fontSize = 13.sp)
            }
            Surface(shape = RoundedCornerShape(50), color = p.tarjetaSecundaria) {
                TextButton(onClick = { onCambiarModoNocturno(!modoNocturno) }) {
                    Icon(
                        if (modoNocturno) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = null, tint = p.acento, modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (modoNocturno) "Claro" else "Oscuro", color = p.acento, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // Estado de la conexión
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = if (conectado) colorSenal.copy(alpha = 0.14f) else p.tarjeta,
            border = BorderStroke(1.dp, p.borde)
        ) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(colorSenal, CircleShape))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(estadoConexion, color = colorSenal, fontWeight = FontWeight.Bold)
                    Text(nombreDispositivo ?: "Ninguna maqueta seleccionada", color = p.secundario, fontSize = 12.sp)
                }
                Icon(iconoBluetooth, contentDescription = null, tint = p.acento, modifier = Modifier.size(26.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onConectar,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(15.dp),
            colors = ButtonDefaults.buttonColors(containerColor = p.acento, contentColor = Color.White)
        ) {
            Text(if (conectado) "Cambiar dispositivo Bluetooth" else "Conectar a la maqueta", fontWeight = FontWeight.Bold)
        }
        if (!ultimoMensaje.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Surface(modifier = Modifier.fillMaxWidth(), color = p.tarjetaSecundaria, shape = RoundedCornerShape(12.dp)) {
                Text(ultimoMensaje, modifier = Modifier.padding(12.dp), color = p.secundario, fontSize = 12.sp)
            }
        }
        // Fallas: sensores desconectados o maqueta sin enviar datos
        fallas.forEach { falla ->
            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(), color = p.cerrada.copy(alpha = 0.15f),
                shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, p.cerrada)
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = p.cerrada, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(falla, color = p.titulo, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // Humedad y temperatura (la barra refleja el valor real: 0-100 % y 0-50 °C)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TarjetaDato(
                "Humedad", humedad?.let { "$it%" } ?: "--%", Icons.Default.WaterDrop,
                p.humedad, (humedad ?: 0) / 100f, p, Modifier.weight(1f)
            )
            TarjetaDato(
                "Temperatura", temperatura?.let { "$it°C" } ?: "--°C", Icons.Default.Thermostat,
                p.temperatura, (temperatura ?: 0) / 50f, p, Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TarjetaEstado(
                "Lluvia",
                when (lluvia) { true -> "SÍ"; false -> "NO"; null -> "--" },
                when (lluvia) { true -> "Está lloviendo"; false -> "Sin lluvia"; null -> "Sin datos" },
                Icons.Default.Cloud, if (lluvia == true) p.temperatura else p.humedad, p, Modifier.weight(1f)
            )
            TarjetaEstado(
                "Alarma", if (alarmaActiva) "ACTIVA" else "SILENCIADA",
                if (alarmaActiva) "Buzzer activo" else "Buzzer en silencio",
                if (alarmaActiva) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                if (alarmaActiva) p.abierta else p.secundario, p, Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(14.dp))

        // Control de la alarma: solo se puede cambiar al estado contrario del actual
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp), color = p.tarjeta, border = BorderStroke(1.dp, p.borde)
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("Control de alarma", color = p.titulo, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    "Suena con humedad alta o lluvia", color = p.secundario, fontSize = 12.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    BotonAccion(
                        "SILENCIAR", Icons.Default.NotificationsOff, p.cerrada, p,
                        conectado && alarmaActiva, onSilenciar, Modifier.weight(1f)
                    )
                    BotonAccion(
                        "ACTIVAR", Icons.Default.NotificationsActive, p.abierta, p,
                        conectado && !alarmaActiva, onActivarAlarma, Modifier.weight(1f)
                    )
                }
            }
        }

        TextButton(onClick = onCerrarSesion, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = p.secundario, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Cerrar sesión", color = p.secundario)
        }
        Spacer(Modifier.height(10.dp))
    }
}

/** Botón relleno. Deshabilitado se ve gris azulado con texto legible, en modo claro y oscuro. */
@Composable
private fun BotonAccion(
    texto: String, icono: ImageVector, color: Color, p: Paleta,
    habilitado: Boolean, onClick: () -> Unit, modifier: Modifier
) {
    Button(
        onClick = onClick, enabled = habilitado,
        modifier = modifier.height(52.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color, contentColor = Color.White,
            disabledContainerColor = p.borde, disabledContentColor = p.secundario
        )
    ) {
        Icon(icono, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(texto, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TarjetaDato(
    titulo: String, valor: String, icono: ImageVector, color: Color,
    progreso: Float, p: Paleta, modifier: Modifier
) {
    Surface(modifier = modifier, shape = RoundedCornerShape(20.dp), color = p.tarjeta, border = BorderStroke(1.dp, p.borde)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icono, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text(titulo, color = p.secundario, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text(valor, color = p.titulo, fontSize = 29.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(7.dp))
            Box(Modifier.fillMaxWidth().height(7.dp).background(p.borde, RoundedCornerShape(50))) {
                Box(
                    Modifier.fillMaxWidth(progreso.coerceIn(0f, 1f)).fillMaxHeight()
                        .background(color, RoundedCornerShape(50))
                )
            }
        }
    }
}

@Composable
private fun TarjetaEstado(
    titulo: String, valor: String, descripcion: String, icono: ImageVector,
    color: Color, p: Paleta, modifier: Modifier
) {
    Surface(modifier = modifier, shape = RoundedCornerShape(20.dp), color = p.tarjeta, border = BorderStroke(1.dp, p.borde)) {
        Column(Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icono, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(7.dp))
                Text(titulo, color = p.secundario, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
            Text(valor, color = p.titulo, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(5.dp))
            Surface(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(50)) {
                Text(
                    descripcion, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }
    }
}

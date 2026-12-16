package com.example.proyecto_final_lot.vistas

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Pantalla de inicio de sesion.
@Composable
fun LoginScreen(
    cargando: Boolean,
    error: String?,
    onIniciarSesion: (String, String) -> Unit,
    onIrARegistro: () -> Unit,
    onIrARecuperar: () -> Unit,
    modoNocturno: Boolean,
    onCambiarModoNocturno: (Boolean) -> Unit
) {
    var correo by remember { mutableStateOf("") }
    var clave by remember { mutableStateOf("") }
    var aviso by remember { mutableStateOf<String?>(null) }

    AuthLayout(modoNocturno, onCambiarModoNocturno) { c ->
        Text(
            "Iniciar sesión", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = c.title,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Text(
            "Accede a tu sistema de monitoreo", color = c.secondary,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 18.dp)
        )

        AuthField("Correo electrónico", correo, { correo = it; aviso = null }, c, Icons.Default.Email, teclado = KeyboardType.Email)
        Spacer(Modifier.height(12.dp))
        AuthField("Contraseña", clave, { clave = it; aviso = null }, c, Icons.Default.Lock, esClave = true)

        MensajeError(aviso, error)
        Spacer(Modifier.height(16.dp))

        AuthButton("Ingresar", cargando, c) {
            aviso = when {
                !correoValido(correo) -> "Ingresa un correo válido"
                clave.isEmpty() -> "Ingresa tu contraseña"
                else -> null
            }
            if (aviso == null) onIniciarSesion(correo.trim(), clave)
        }

        TextButton(
            onClick = onIrARecuperar,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 5.dp)
        ) { Text("¿Olvidaste tu contraseña?", color = c.accent) }

        HorizontalDivider(color = c.border, modifier = Modifier.padding(vertical = 10.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("¿No tienes cuenta? ", color = c.secondary)
            TextButton(onClick = onIrARegistro) { Text("Registrarse", color = c.accent, fontWeight = FontWeight.Bold) }
        }
    }
}

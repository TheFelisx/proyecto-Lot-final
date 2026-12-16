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

// Pantalla de registro (crear cuenta).
@Composable
fun RegistroScreen(
    cargando: Boolean,
    error: String?,
    onRegistrar: (String, String) -> Unit,
    onVolverALogin: () -> Unit,
    modoNocturno: Boolean,
    onCambiarModoNocturno: (Boolean) -> Unit
) {
    var correo by remember { mutableStateOf("") }
    var clave by remember { mutableStateOf("") }
    var confirmar by remember { mutableStateOf("") }
    var aviso by remember { mutableStateOf<String?>(null) }

    AuthLayout(modoNocturno, onCambiarModoNocturno) { c ->
        Text(
            "Crear cuenta", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = c.title,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Text(
            "Regístrate para controlar tu maqueta", color = c.secondary,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 18.dp)
        )

        AuthField("Correo electrónico", correo, { correo = it; aviso = null }, c, Icons.Default.Email, teclado = KeyboardType.Email)
        Spacer(Modifier.height(12.dp))
        AuthField("Contraseña (mín. 6 caracteres)", clave, { clave = it; aviso = null }, c, Icons.Default.Lock, esClave = true)
        Spacer(Modifier.height(12.dp))
        AuthField("Confirmar contraseña", confirmar, { confirmar = it; aviso = null }, c, Icons.Default.Lock, esClave = true)

        MensajeError(aviso, error)
        Spacer(Modifier.height(16.dp))

        AuthButton("Crear cuenta", cargando, c) {
            aviso = when {
                !correoValido(correo) -> "Correo no válido"
                clave.length < 6 -> "La contraseña debe tener al menos 6 caracteres"
                clave != confirmar -> "Las contraseñas no coinciden"
                else -> null
            }
            if (aviso == null) onRegistrar(correo.trim(), clave)
        }

        TextButton(
            onClick = onVolverALogin,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)
        ) { Text("Ya tengo cuenta · Iniciar sesión", color = c.accent) }
    }
}

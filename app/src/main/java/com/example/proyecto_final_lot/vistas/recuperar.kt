package com.example.proyecto_final_lot.vistas

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Pantalla de recuperar contrasena.
@Composable
fun RecuperarScreen(
    cargando: Boolean,
    error: String?,
    mensajeExito: String?,
    onEnviarCorreo: (String) -> Unit,
    onVolverALogin: () -> Unit,
    modoNocturno: Boolean,
    onCambiarModoNocturno: (Boolean) -> Unit
) {
    var correo by remember { mutableStateOf("") }
    var aviso by remember { mutableStateOf<String?>(null) }

    AuthLayout(modoNocturno, onCambiarModoNocturno) { c ->
        Text(
            "Recuperar contraseña", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = c.title,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Text(
            "Te enviaremos un enlace para restablecerla", color = c.secondary,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 5.dp, bottom = 18.dp)
        )

        AuthField("Correo electrónico", correo, { correo = it; aviso = null }, c, Icons.Default.Email, teclado = KeyboardType.Email)

        MensajeError(aviso, error)
        if (!mensajeExito.isNullOrBlank()) {
            Text(mensajeExito, color = ColorExito, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
        }
        Spacer(Modifier.height(16.dp))

        AuthButton("Enviar enlace", cargando, c) {
            aviso = if (correoValido(correo)) null else "Ingresa un correo válido"
            if (aviso == null) onEnviarCorreo(correo.trim())
        }

        TextButton(
            onClick = onVolverALogin,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)
        ) { Text("Volver a iniciar sesión", color = c.accent) }
    }
}

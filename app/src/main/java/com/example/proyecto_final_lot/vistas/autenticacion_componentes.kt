package com.example.proyecto_final_lot.vistas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Piezas compartidas por login.kt, registros.kt y recuperar.kt:
// colores, fondo con tarjeta (AuthLayout), campo de texto, boton y mensaje de error.
// Si algo cambia en las TRES pantallas, se edita aqui.

// ---------------- Colores ----------------

internal data class AuthColors(
    val bg: Color, val panel: Color, val title: Color, val secondary: Color,
    val field: Color, val accent: Color, val border: Color
)

internal fun authColors(dark: Boolean): AuthColors =
    if (dark) AuthColors(
        bg = Color(0xFF07142B), panel = Color(0xFF142744), title = Color.White,
        secondary = Color(0xFFB8C9E8), field = Color(0xFF203553),
        accent = Color(0xFF16B5F7), border = Color(0xFF375171)
    ) else AuthColors(
        bg = Color(0xFFEAF3FF), panel = Color.White, title = Color(0xFF112653),
        secondary = Color(0xFF5D7094), field = Color(0xFFF6FAFF),
        accent = Color(0xFF0874F9), border = Color(0xFFD2E2FA)
    )

internal val ColorError = Color(0xFFE34C5B)
internal val ColorExito = Color(0xFF16A66A)

internal fun correoValido(correo: String): Boolean =
    android.util.Patterns.EMAIL_ADDRESS.matcher(correo.trim()).matches()

// ---------------- Componentes ----------------

/** Fondo, logo y tarjeta central. El contenido recibe ColumnScope para poder usar Modifier.align. */
@Composable
internal fun AuthLayout(
    dark: Boolean,
    onTheme: (Boolean) -> Unit,
    content: @Composable ColumnScope.(AuthColors) -> Unit
) {
    val c = authColors(dark)
    val fondoFinal = if (dark) Color(0xFF0B2450) else Color(0xFFD8E9FF)

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.bg, fondoFinal)))) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onTheme(!dark) }) {
                    Icon(
                        if (dark) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (dark) "Modo claro" else "Modo oscuro", color = c.accent, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(8.dp))
            Icon(Icons.Default.Home, contentDescription = null, tint = c.accent, modifier = Modifier.size(68.dp))
            Text("Monitoreo IoT", fontSize = 29.sp, fontWeight = FontWeight.ExtraBold, color = c.title)
            Text("Tu hogar, siempre conectado", color = c.secondary, fontSize = 14.sp)
            Spacer(Modifier.height(24.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = c.panel,
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, c.border),
                shadowElevation = if (dark) 0.dp else 8.dp
            ) {
                Column(Modifier.fillMaxWidth().padding(22.dp)) { content(c) }
            }

            Spacer(Modifier.height(18.dp))
            Text("Conexión inteligente para tu hogar", color = c.secondary, fontSize = 12.sp)
        }
    }
}

@Composable
internal fun AuthField(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    c: AuthColors,
    icono: ImageVector,
    esClave: Boolean = false,
    teclado: KeyboardType = KeyboardType.Text
) {
    var visible by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        leadingIcon = { Icon(icono, contentDescription = null, tint = c.secondary) },
        trailingIcon = if (esClave) ({
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (visible) "Ocultar contraseña" else "Mostrar contraseña",
                    tint = c.secondary
                )
            }
        }) else null,
        visualTransformation = if (esClave && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (esClave) KeyboardType.Password else teclado),
        shape = RoundedCornerShape(15.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = c.accent, unfocusedBorderColor = c.border,
            focusedLabelColor = c.accent, unfocusedLabelColor = c.secondary,
            focusedTextColor = c.title, unfocusedTextColor = c.title,
            cursorColor = c.accent,
            focusedContainerColor = c.field, unfocusedContainerColor = c.field
        )
    )
}

/** El spinner solo aparece cuando [cargando] es true; [habilitado] solo apaga el botón. */
@Composable
internal fun AuthButton(
    texto: String,
    cargando: Boolean,
    c: AuthColors,
    habilitado: Boolean = true,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = habilitado && !cargando,
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = c.accent, contentColor = Color.White,
            disabledContainerColor = c.accent.copy(alpha = 0.45f),
            disabledContentColor = Color.White.copy(alpha = 0.85f)
        )
    ) {
        if (cargando) {
            CircularProgressIndicator(modifier = Modifier.size(21.dp), color = Color.White, strokeWidth = 2.dp)
        } else {
            Text(texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

@Composable
internal fun MensajeError(texto: String?, extra: String? = null) {
    val mensaje = texto ?: extra
    if (!mensaje.isNullOrBlank()) {
        Text(mensaje, color = ColorError, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
    }
}

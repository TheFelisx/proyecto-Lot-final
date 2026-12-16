# Monitoreo IoT

Aplicación Android que se conecta por Bluetooth a una maqueta con Arduino Uno para vigilar la humedad, la temperatura y la lluvia de una habitación, y así prevenir hongos.

**Video del proyecto funcionando:** https://youtube.com/shorts/GxCT_CLsxoM

## Qué hace

- Registro, inicio de sesión y recuperación de contraseña con Firebase Authentication.
- Muestra en tiempo real la humedad, la temperatura, la lluvia y el estado de la alarma.
- Silencia y reactiva la alarma de la maqueta.
- Avisa en el teléfono si la humedad llega a 55 % o se detecta lluvia, también con la pantalla apagada.
- Avisa si se desconecta un sensor o si pasan 15 segundos sin recibir datos.
- Se reconecta sola cada 5 segundos si se pierde la conexión.

## Cómo ejecutarla

1. Clonar el repositorio y abrirlo en Android Studio.
2. Copiar el archivo `google-services.json` del proyecto de Firebase en la carpeta `app/`. No se incluye aquí porque el repositorio es público, y sin él la app no compila.
3. Ejecutar en un teléfono con Android 7.0 o superior y Bluetooth.

## Dónde está cada cosa

Dentro de `app/src/main/java/com/example/proyecto_final_lot/`:

| Carpeta o archivo | Contenido |
|---|---|
| `MainActivity.kt` | Navegación, reconexión automática y manejo de los datos |
| `bluetooth/` | Conexión BLE y Bluetooth clásico, y lectura de los reportes |
| `avisos/` | Notificaciones, detección de fallas y servicio en segundo plano |
| `vistas/` | Pantallas hechas con Jetpack Compose |

Hecha con Kotlin, Jetpack Compose y Material Design 3.

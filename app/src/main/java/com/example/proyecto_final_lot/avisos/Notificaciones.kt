package com.example.proyecto_final_lot.avisos

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.proyecto_final_lot.R

/** Notificaciones del celular: alertas, fallas y el aviso fijo de monitoreo activo. */
class Notificaciones(contexto: Context) {
    private val contexto = contexto.applicationContext

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val alertas = NotificationChannel(
                CANAL_ALERTAS, "Alertas de la maqueta", NotificationManager.IMPORTANCE_HIGH
            ).apply { enableVibration(true) }
            val monitoreo = NotificationChannel(
                CANAL_MONITOREO, "Monitoreo activo", NotificationManager.IMPORTANCE_LOW
            )
            contexto.getSystemService(NotificationManager::class.java)
                .createNotificationChannels(listOf(alertas, monitoreo))
        }
    }

    fun avisarHumedad(humedad: Int) = mostrar(
        ID_HUMEDAD, "Humedad alta: $humedad %",
        "Ventila la pieza para evitar hongos."
    )

    fun avisarLluvia() = mostrar(
        ID_LLUVIA, "Lluvia detectada",
        "El sensor detectó lluvia. Revisa las ventanas."
    )

    fun avisarFallaHumedad() = mostrar(
        ID_FALLA_DHT, "Sensor de humedad desconectado",
        "No hay datos de humedad ni temperatura. Revisa los cables del DHT11."
    )

    fun avisarFallaLluvia() = mostrar(
        ID_FALLA_LLUVIA, "Sensor de lluvia desconectado",
        "No se puede detectar lluvia. Revisa los cables del sensor."
    )

    fun avisarSinDatos(conectado: Boolean) = mostrar(
        ID_SIN_DATOS, "La maqueta dejó de enviar datos",
        if (conectado) "El Bluetooth sigue conectado, pero no llegan datos. Revisa el Arduino."
        else "Se perdió la conexión. Revisa que la maqueta esté encendida y cerca."
    )

    // Cuando el problema se arregla, su aviso se quita solo
    fun quitarFallaHumedad() = quitar(ID_FALLA_DHT)
    fun quitarFallaLluvia() = quitar(ID_FALLA_LLUVIA)
    fun quitarSinDatos() = quitar(ID_SIN_DATOS)

    private fun quitar(id: Int) = NotificationManagerCompat.from(contexto).cancel(id)

    /** Notificación fija que Android exige para seguir conectado en segundo plano. */
    fun monitoreoActivo(): Notification = base(CANAL_MONITOREO)
        .setContentTitle("Monitoreo activo")
        .setContentText("Te avisaremos si sube la humedad, llueve o algo falla")
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setOngoing(true)
        .build()

    @SuppressLint("MissingPermission") // se comprueba con areNotificationsEnabled()
    private fun mostrar(id: Int, titulo: String, texto: String) {
        val gestor = NotificationManagerCompat.from(contexto)
        if (!gestor.areNotificationsEnabled()) return
        gestor.notify(
            id,
            base(CANAL_ALERTAS)
                .setContentTitle(titulo)
                .setContentText(texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .build()
        )
    }

    private fun base(canal: String) = NotificationCompat.Builder(contexto, canal)
        .setSmallIcon(R.drawable.ic_aviso)
        .setContentIntent(abrirApp())

    /** Al tocar la notificación se vuelve a la app ya abierta, sin crear otra pantalla. */
    private fun abrirApp(): PendingIntent? =
        contexto.packageManager.getLaunchIntentForPackage(contexto.packageName)?.let {
            PendingIntent.getActivity(
                contexto, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

    companion object {
        private const val CANAL_ALERTAS = "alertas"
        private const val CANAL_MONITOREO = "monitoreo"
        const val ID_MONITOREO = 1
        private const val ID_HUMEDAD = 2
        private const val ID_LLUVIA = 3
        private const val ID_FALLA_DHT = 4
        private const val ID_FALLA_LLUVIA = 5
        private const val ID_SIN_DATOS = 6
    }
}

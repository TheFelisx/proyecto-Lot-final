package com.example.proyecto_final_lot.avisos

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat

/**
 * Mantiene viva la app mientras está conectada a la maqueta, aunque esté minimizada o con la
 * pantalla apagada. Sin esto Android la congela y las alertas no llegan.
 * La conexión Bluetooth la sigue manejando MainActivity.
 */
class ServicioMonitoreo : Service() {

    private var bloqueo: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(
                this,
                Notificaciones.ID_MONITOREO,
                Notificaciones(this).monitoreoActivo(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
            )
            // Con el teléfono dormido los temporizadores se detienen: sin esto no se notaría a
            // tiempo que dejaron de llegar datos, ni se reintentaría la conexión
            if (bloqueo == null) {
                bloqueo = getSystemService(PowerManager::class.java)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MonitoreoIoT:vigilancia")
                    .apply { setReferenceCounted(false) }
            }
            @Suppress("WakelockTimeout") // se suelta en onDestroy
            bloqueo?.acquire()
        } catch (e: Exception) {
            Log.e("ServicioMonitoreo", "No se pudo activar el segundo plano", e)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        bloqueo?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    // Si se cierra la app desde "recientes", se termina el monitoreo
    override fun onTaskRemoved(rootIntent: Intent?) = stopSelf()

    companion object {
        /** Llamar con la app en pantalla y el permiso de Bluetooth ya concedido. */
        fun iniciar(contexto: Context) {
            try {
                contexto.startService(Intent(contexto, ServicioMonitoreo::class.java))
            } catch (e: Exception) {
                Log.e("ServicioMonitoreo", "No se pudo iniciar", e)
            }
        }

        fun detener(contexto: Context) {
            contexto.stopService(Intent(contexto, ServicioMonitoreo::class.java))
        }
    }
}

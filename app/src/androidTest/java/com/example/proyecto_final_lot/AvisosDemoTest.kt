package com.example.proyecto_final_lot

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.proyecto_final_lot.avisos.Notificaciones
import com.example.proyecto_final_lot.avisos.ServicioMonitoreo
import org.junit.Test
import org.junit.runner.RunWith

/** Muestra los avisos en el celular durante unos segundos, sin necesitar la maqueta. */
@RunWith(AndroidJUnit4::class)
class AvisosDemoTest {
    @Test
    fun mostrarAvisos() {
        val instrumentacion = InstrumentationRegistry.getInstrumentation()
        val contexto = instrumentacion.targetContext
        instrumentacion.startActivitySync(
            Intent(contexto, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        ServicioMonitoreo.iniciar(contexto)
        val avisos = Notificaciones(contexto)
        Thread.sleep(2_000)
        avisos.avisarHumedad(62)
        Thread.sleep(8_000)
        avisos.avisarLluvia()
        Thread.sleep(40_000)
    }
}
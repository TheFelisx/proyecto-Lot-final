package com.example.proyecto_final_lot

import com.example.proyecto_final_lot.avisos.DetectorFalla
import com.example.proyecto_final_lot.avisos.DetectorFalla.Cambio.FALLO
import com.example.proyecto_final_lot.avisos.DetectorFalla.Cambio.NINGUNO
import com.example.proyecto_final_lot.avisos.DetectorFalla.Cambio.RECUPERADO
import com.example.proyecto_final_lot.bluetooth.interpretarReporte
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetectorFallaTest {
    @Test
    fun avisaUnaVezYSeRecupera() {
        val d = DetectorFalla()
        val cambios = listOf(false, true, false, true, true, true, false, false).map { d.revisar(it) }
        assertEquals(
            listOf(NINGUNO, NINGUNO, NINGUNO, NINGUNO, FALLO, NINGUNO, RECUPERADO, NINGUNO), cambios
        )
    }

    @Test
    fun reporteNormal() {
        val d = interpretarReporte("H: 62% | T: 24C | Lluvia: SI | Alarma: ACTIVA")!!
        assertEquals(62, d.humedad)
        assertEquals(24, d.temperatura)
        assertEquals(true, d.lluvia)
        assertEquals(true, d.alarmaActiva)
        assertEquals(false, d.fallaDht)
        assertEquals(false, d.fallaLluvia)
    }

    @Test
    fun sensoresDesconectados() {
        val d = interpretarReporte("H: --% | T: --C | Lluvia: -- | Alarma: SILENCIADA")!!
        assertNull(d.humedad)
        assertNull(d.lluvia)
        assertEquals(false, d.alarmaActiva)
        assertEquals(true, d.fallaDht)
        assertEquals(true, d.fallaLluvia)
    }

    @Test
    fun unMensajeSinSensoresNoInformaFallas() {
        val d = interpretarReporte("Alarma SILENCIADA")!!
        assertNull(d.fallaDht)
        assertNull(d.fallaLluvia)
        assertNull(interpretarReporte("ALERTA DE LLUVIA!"))
    }
}

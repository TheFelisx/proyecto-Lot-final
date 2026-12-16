package com.example.proyecto_final_lot

import com.example.proyecto_final_lot.avisos.DetectorAlertas
import org.junit.Assert.assertEquals
import org.junit.Test

class DetectorAlertasTest {
    @Test
    fun humedadAvisaUnaVezPorEvento() {
        val d = DetectorAlertas()
        // Pasa a 55: avisa. Entre 50 y 54 no se rearma. Al bajar de 50 sí.
        val avisos = listOf(54, 55, 60, 52, 56, 49, 55).map { d.humedadPasoElLimite(it) }
        assertEquals(listOf(false, true, false, false, false, false, true), avisos)
    }

    @Test
    fun lluviaAvisaSoloAlEmpezar() {
        val d = DetectorAlertas()
        val avisos = listOf(false, true, true, false, true).map { d.empezoALlover(it) }
        assertEquals(listOf(false, true, false, false, true), avisos)
    }
}

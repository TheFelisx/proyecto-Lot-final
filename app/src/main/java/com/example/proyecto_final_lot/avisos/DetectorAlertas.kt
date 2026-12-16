package com.example.proyecto_final_lot.avisos

/**
 * Decide cuándo corresponde avisar. La maqueta manda datos cada 3 segundos, así que se avisa
 * una sola vez por evento y no en cada lectura.
 * Usa los mismos límites del Arduino: alerta desde 55 % y vuelve a normal bajo 50 %.
 */
class DetectorAlertas {
    private var humedadAlta = false
    private var lloviendo = false

    /** Devuelve true solo cuando la humedad recién pasó el límite. */
    fun humedadPasoElLimite(humedad: Int): Boolean {
        if (humedad < HUMEDAD_NORMAL) humedadAlta = false
        if (humedad < HUMEDAD_ALTA || humedadAlta) return false
        humedadAlta = true
        return true
    }

    /** Devuelve true solo cuando recién empezó a llover. */
    fun empezoALlover(lluvia: Boolean): Boolean {
        val empezo = lluvia && !lloviendo
        lloviendo = lluvia
        return empezo
    }

    companion object {
        const val HUMEDAD_ALTA = 55
        const val HUMEDAD_NORMAL = 50
    }
}

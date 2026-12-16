package com.example.proyecto_final_lot.avisos

/**
 * Sigue el estado de un sensor. El Arduino informa "--" cuando no responde.
 * Se exigen dos reportes malos seguidos para no avisar por un dato suelto, y se avisa una
 * sola vez hasta que el sensor vuelva.
 */
class DetectorFalla {
    enum class Cambio { NINGUNO, FALLO, RECUPERADO }

    var enFalla = false
        private set
    private var malosSeguidos = 0

    fun revisar(falla: Boolean): Cambio {
        malosSeguidos = if (falla) malosSeguidos + 1 else 0
        return when {
            !enFalla && malosSeguidos >= REPORTES_PARA_AVISAR -> {
                enFalla = true
                Cambio.FALLO
            }
            enFalla && !falla -> {
                enFalla = false
                Cambio.RECUPERADO
            }
            else -> Cambio.NINGUNO
        }
    }

    private companion object {
        const val REPORTES_PARA_AVISAR = 2
    }
}

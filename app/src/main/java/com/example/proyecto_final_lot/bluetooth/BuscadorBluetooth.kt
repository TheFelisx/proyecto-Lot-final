
package com.example.proyecto_final_lot.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

@SuppressLint("MissingPermission")
class BuscadorBluetooth(
    contexto: Context,
    private val alEncontrar: (BluetoothDevice) -> Unit,
    private val alTerminarBusqueda: () -> Unit
) {
    private val contexto = contexto.applicationContext

    private val adaptador: BluetoothAdapter? =
        this.contexto.getSystemService(BluetoothManager::class.java)?.adapter

    private val main = Handler(Looper.getMainLooper())

    private var receptorBusqueda: BroadcastReceiver? = null
    private var receptorVinculo: BroadcastReceiver? = null

    fun iniciarBusqueda(): Boolean {
        val bluetooth = adaptador ?: return false

        detenerBusqueda()

        val filtro = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }

        val receptor = object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent
            ) {
                when (intent.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        obtenerDispositivo(intent)?.let { dispositivo ->
                            alEncontrar(dispositivo)
                        }
                    }

                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        quitarReceptorBusqueda()
                        alTerminarBusqueda()
                    }
                }
            }
        }

        ContextCompat.registerReceiver(
            contexto,
            receptor,
            filtro,
            ContextCompat.RECEIVER_EXPORTED
        )

        receptorBusqueda = receptor

        val iniciada = try {
            bluetooth.startDiscovery()
        } catch (_: SecurityException) {
            false
        }

        if (!iniciada) {
            quitarReceptorBusqueda()
        }

        return iniciada
    }

    fun detenerBusqueda() {
        try {
            adaptador?.cancelDiscovery()
        } catch (_: SecurityException) {
        }

        quitarReceptorBusqueda()
    }

    private fun quitarReceptorBusqueda() {
        val receptor = receptorBusqueda ?: return

        try {
            contexto.unregisterReceiver(receptor)
        } catch (_: IllegalArgumentException) {
        }

        receptorBusqueda = null
    }

    fun vincular(
        dispositivo: BluetoothDevice,
        alListo: () -> Unit,
        alFallar: () -> Unit
    ) {
        if (dispositivo.bondState == BluetoothDevice.BOND_BONDED) {
            alListo()
            return
        }

        cancelarVinculacion()

        val receptor = object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent
            ) {
                if (intent.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) {
                    return
                }

                val otro = obtenerDispositivo(intent) ?: return

                if (otro.address != dispositivo.address) return

                when (
                    intent.getIntExtra(
                        BluetoothDevice.EXTRA_BOND_STATE,
                        BluetoothDevice.BOND_NONE
                    )
                ) {
                    BluetoothDevice.BOND_BONDED -> {
                        cancelarVinculacion()
                        alListo()
                    }

                    BluetoothDevice.BOND_NONE -> {
                        cancelarVinculacion()
                        alFallar()
                    }
                }
            }
        }

        ContextCompat.registerReceiver(
            contexto,
            receptor,
            IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED
        )

        receptorVinculo = receptor

        val iniciado = try {
            dispositivo.createBond()
        } catch (_: SecurityException) {
            false
        }

        if (!iniciado) {
            cancelarVinculacion()
            alFallar()
        }
    }

    private fun cancelarVinculacion() {
        val receptor = receptorVinculo ?: return

        try {
            contexto.unregisterReceiver(receptor)
        } catch (_: IllegalArgumentException) {
        }

        receptorVinculo = null
    }

    fun liberar() {
        detenerBusqueda()
        cancelarVinculacion()
        main.removeCallbacksAndMessages(null)
    }

    private fun obtenerDispositivo(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(
                BluetoothDevice.EXTRA_DEVICE,
                BluetoothDevice::class.java
            )
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }
}


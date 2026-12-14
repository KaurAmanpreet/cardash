package com.cardash

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/** Opens CarDash when the phone connects to the car's Bluetooth, and winds down when it disconnects. */
class CarBtReceiver : BroadcastReceiver() {

    override fun onReceive(ctx: Context, intent: Intent) {
        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        val address = device?.address ?: return
        if (address != Prefs.carAddress(ctx)) return

        when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                CarState.set { it.copy(carConnected = true) }
                try {
                    ctx.startActivity(
                        Intent(ctx, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                            .putExtra(MainActivity.EXTRA_CAR, true)
                    )
                } catch (e: Exception) {
                    // Android blocked it ("Open automatically" not allowed yet)
                }
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                CarState.set { it.copy(carConnected = false) }
                ctx.stopService(Intent(ctx, DriveService::class.java))
            }
        }
    }
}

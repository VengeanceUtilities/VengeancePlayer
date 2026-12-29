/*
 * Vengeance Player (Vengeance Utilities)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.constants.AutoStartOnBluetoothKey
import moe.rukamori.archivetune.utils.dataStore
import timber.log.Timber

class BluetoothAutoStartReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent?,
    ) {
        val action = intent?.action ?: return
        val shouldHandle =
            when (action) {
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                -> intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) == BluetoothProfile.STATE_CONNECTED

                BluetoothDevice.ACTION_ACL_CONNECTED -> isAudioOrCarBluetoothDevice(intent)
                else -> false
            }
        if (!shouldHandle) return

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val enabled =
                    runCatching {
                        context.dataStore.data.first()[AutoStartOnBluetoothKey] ?: false
                    }.getOrDefault(false)
                if (!enabled) return@launch

                val serviceIntent =
                    Intent(context, MusicService::class.java).apply {
                        this.action = MusicService.ACTION_BLUETOOTH_AUTO_START
                    }
                runCatching {
                    ContextCompat.startForegroundService(context, serviceIntent)
                }.onFailure { error ->
                    Timber.tag(TAG).w(error, "Unable to start MusicService from background on Bluetooth connect")
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun isAudioOrCarBluetoothDevice(intent: Intent): Boolean {
        val device =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            } ?: return false

        return try {
            val btClass = device.bluetoothClass ?: return true
            val majorClass = btClass.majorDeviceClass
            majorClass == BluetoothClass.Device.Major.AUDIO_VIDEO ||
                majorClass == BluetoothClass.Device.Major.WEARABLE ||
                majorClass == BluetoothClass.Device.Major.UNCATEGORIZED ||
                btClass.hasService(BluetoothClass.Service.AUDIO) ||
                btClass.hasService(BluetoothClass.Service.RENDER)
        } catch (_: SecurityException) {
            true
        }
    }

    private companion object {
        const val TAG = "BluetoothAutoStart"
        val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

package com.example.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.example.domain.AudioOutputDevice
import com.example.domain.AudioOutputType
import com.example.domain.RoutingApplyResult
import com.example.domain.StandardRoutingBackend
import com.example.service.MicRoutingForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class StandardAudioRoutingBackend(
    private val context: Context,
) : StandardRoutingBackend {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    override suspend fun enforceBuiltInMic(
        output: AudioOutputDevice,
        engineLabel: String,
    ): RoutingApplyResult = withContext(Dispatchers.Main.immediate) {
        val manager = audioManager ?: return@withContext RoutingApplyResult(
            success = false,
            errorMessage = "AudioManager unavailable",
        )

        runCatching {
            MicRoutingForegroundService.startOrUpdate(
                context = context,
                outputLabel = output.name,
                engineLabel = engineLabel,
            )
        }

        var hfpSuppressed = false
        var iemOverrideApplied = false

        runCatching {
            if (output.isBluetooth) {
                @Suppress("DEPRECATION")
                manager.stopBluetoothSco()
                @Suppress("DEPRECATION")
                manager.isBluetoothScoOn = false
                hfpSuppressed = true
            }

            applyCommunicationOutput(manager, output)

            if (output.isMisdetectedHeadset || output.type == AudioOutputType.WIRED_IEM) {
                iemOverrideApplied = true
            }
        }

        RoutingApplyResult(
            success = true,
            hfpSuppressed = hfpSuppressed,
            iemOverrideApplied = iemOverrideApplied,
        )
    }

    override suspend fun selectOutputDevice(output: AudioOutputDevice): Boolean =
        withContext(Dispatchers.Main.immediate) {
            val manager = audioManager ?: return@withContext false
            runCatching {
                applyCommunicationOutput(manager, output)
                true
            }.getOrDefault(false)
        }

    override suspend fun restoreDefaults(): Boolean = withContext(Dispatchers.Main.immediate) {
        runCatching {
            val manager = audioManager
            if (manager != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    manager.clearCommunicationDevice()
                }
                @Suppress("DEPRECATION")
                manager.isSpeakerphoneOn = false
                @Suppress("DEPRECATION")
                manager.stopBluetoothSco()
                @Suppress("DEPRECATION")
                manager.isBluetoothScoOn = false
            }
            MicRoutingForegroundService.stop(context)
            true
        }.getOrDefault(false)
    }

    private fun applyCommunicationOutput(manager: AudioManager, output: AudioOutputDevice) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val commDevices = manager.availableCommunicationDevices
            val preferred = when (output.type) {
                AudioOutputType.WIRED_IEM -> commDevices.firstOrNull {
                    it.id == output.id ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
                }
                AudioOutputType.USB_AUDIO -> commDevices.firstOrNull {
                    it.id == output.id ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_USB_DEVICE
                }
                AudioOutputType.BLUETOOTH_A2DP, AudioOutputType.BLUETOOTH_LE -> commDevices.firstOrNull {
                    it.id == output.id ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                }
                AudioOutputType.EARPIECE -> commDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                AudioOutputType.SPEAKER -> commDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
            }
            if (preferred != null) {
                manager.setCommunicationDevice(preferred)
            } else if (output.type == AudioOutputType.SPEAKER) {
                @Suppress("DEPRECATION")
                manager.isSpeakerphoneOn = true
            }
        } else {
            @Suppress("DEPRECATION")
            manager.isSpeakerphoneOn = (output.type == AudioOutputType.SPEAKER)
        }
    }
}

package com.example.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.domain.AudioDeviceMonitor
import com.example.domain.AudioDeviceSnapshot
import com.example.domain.AudioInputDevice
import com.example.domain.AudioInputType
import com.example.domain.AudioOutputDevice
import com.example.domain.AudioOutputType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AndroidAudioDeviceMonitor(
    context: Context,
) : AudioDeviceMonitor {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var monitoring = false

    private val _deviceSnapshot = MutableStateFlow(AudioDeviceSnapshot())
    override val deviceSnapshot: StateFlow<AudioDeviceSnapshot> = _deviceSnapshot.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshNow()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshNow()
        }
    }

    override fun startMonitoring() {
        if (monitoring) return
        monitoring = true
        refreshNow()
        runCatching {
            audioManager?.registerAudioDeviceCallback(callback, mainHandler)
        }
    }

    override fun stopMonitoring() {
        if (!monitoring) return
        monitoring = false
        runCatching {
            audioManager?.unregisterAudioDeviceCallback(callback)
        }
    }

    override fun refreshNow() {
        val manager = audioManager ?: return
        val outputs = runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        }.getOrDefault(emptyList())
        val inputs = runCatching {
            manager.getDevices(AudioManager.GET_DEVICES_INPUTS).toList()
        }.getOrDefault(emptyList())

        val hasWiredHeadsetInput = inputs.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
        val hasExternalMic = inputs.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }

        val availableOutputs = buildAvailableOutputs(outputs, hasWiredHeadsetInput)
        val availableInputs = buildAvailableInputs(inputs)
        val selectedOutput = pickPreferredOutput(availableOutputs)

        val btAddresses = outputs
            .filter {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
            .mapNotNull { device ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    device.address.takeIf { it.isNotBlank() && it != "00:00:00:00:00:00" }
                } else {
                    null
                }
            }
            .distinct()

        _deviceSnapshot.value = AudioDeviceSnapshot(
            activeOutput = selectedOutput,
            availableOutputs = availableOutputs,
            availableInputs = availableInputs,
            hasExternalMicPresent = hasExternalMic,
            activeInputLabel = if (hasExternalMic) "Headset Mic" else "Phone Mic",
            connectedBluetoothAddresses = btAddresses,
        )
    }

    private fun buildAvailableOutputs(
        outputs: List<AudioDeviceInfo>,
        hasWiredHeadsetInput: Boolean,
    ): List<AudioOutputDevice> {
        val result = mutableListOf<AudioOutputDevice>()

        outputs.filter {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
        }.forEach { wired ->
            result.add(
                AudioOutputDevice(
                    id = wired.id,
                    name = wired.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Wired IEM",
                    type = AudioOutputType.WIRED_IEM,
                    isMisdetectedHeadset = wired.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || hasWiredHeadsetInput,
                ),
            )
        }

        outputs.filter {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }.forEach { usb ->
            result.add(
                AudioOutputDevice(
                    id = usb.id,
                    name = usb.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB Audio",
                    type = AudioOutputType.USB_AUDIO,
                    isMisdetectedHeadset = usb.type == AudioDeviceInfo.TYPE_USB_HEADSET,
                ),
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            outputs.filter { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }.forEach { btLe ->
                result.add(
                    AudioOutputDevice(
                        id = btLe.id,
                        name = btLe.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth",
                        type = AudioOutputType.BLUETOOTH_LE,
                        address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            btLe.address.takeIf { it.isNotBlank() }
                        } else {
                            null
                        },
                    ),
                )
            }
        }

        outputs.filter {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }.forEach { bt ->
            result.add(
                AudioOutputDevice(
                    id = bt.id,
                    name = bt.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth",
                    type = AudioOutputType.BLUETOOTH_A2DP,
                    address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        bt.address.takeIf { it.isNotBlank() }
                    } else {
                        null
                    },
                ),
            )
        }

        val speaker = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        result.add(
            AudioOutputDevice(
                id = speaker?.id ?: -1,
                name = "Speaker",
                type = AudioOutputType.SPEAKER,
            ),
        )

        val earpiece = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
        result.add(
            AudioOutputDevice(
                id = earpiece?.id ?: -2,
                name = "Earpiece",
                type = AudioOutputType.EARPIECE,
            ),
        )

        return result.distinctBy { "${it.type}_${it.name.lowercase()}" }
    }

    private fun buildAvailableInputs(inputs: List<AudioDeviceInfo>): List<AudioInputDevice> {
        val result = mutableListOf<AudioInputDevice>()

        val builtin = inputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
        result.add(
            AudioInputDevice(
                id = builtin?.id ?: -1,
                name = "Phone",
                type = AudioInputType.BUILTIN_MIC,
            ),
        )

        inputs.filter { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }.forEach { wired ->
            result.add(
                AudioInputDevice(
                    id = wired.id,
                    name = wired.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Wired Mic",
                    type = AudioInputType.WIRED_HEADSET_MIC,
                ),
            )
        }

        inputs.filter {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }.forEach { usb ->
            result.add(
                AudioInputDevice(
                    id = usb.id,
                    name = usb.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB Mic",
                    type = AudioInputType.USB_MIC,
                ),
            )
        }

        inputs.filter {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }.forEach { bt ->
            result.add(
                AudioInputDevice(
                    id = bt.id,
                    name = bt.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth Mic",
                    type = AudioInputType.BLUETOOTH_MIC,
                    address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        bt.address.takeIf { it.isNotBlank() }
                    } else {
                        null
                    },
                ),
            )
        }

        return result.distinctBy { "${it.type}_${it.name.lowercase()}" }
    }

    private fun pickPreferredOutput(availableOutputs: List<AudioOutputDevice>): AudioOutputDevice {
        return availableOutputs.firstOrNull { it.type == AudioOutputType.WIRED_IEM }
            ?: availableOutputs.firstOrNull { it.type == AudioOutputType.USB_AUDIO }
            ?: availableOutputs.firstOrNull { it.type == AudioOutputType.BLUETOOTH_LE }
            ?: availableOutputs.firstOrNull { it.type == AudioOutputType.BLUETOOTH_A2DP }
            ?: availableOutputs.firstOrNull { it.type == AudioOutputType.SPEAKER }
            ?: AudioOutputDevice()
    }
}

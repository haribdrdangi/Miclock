package com.example.domain

enum class RoutingEngineMode {
    SHIZUKU,
    STANDARD,
    IDLE,
}

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    BINDING,
    READY,
    BINDER_DEAD,
}

enum class AudioOutputType {
    WIRED_IEM,
    USB_AUDIO,
    BLUETOOTH_A2DP,
    BLUETOOTH_LE,
    SPEAKER,
    EARPIECE,
}

enum class AudioInputType {
    BUILTIN_MIC,
    WIRED_HEADSET_MIC,
    USB_MIC,
    BLUETOOTH_MIC,
}

data class AudioOutputDevice(
    val id: Int = -1,
    val name: String = "Speaker",
    val type: AudioOutputType = AudioOutputType.SPEAKER,
    val address: String? = null,
    val isMisdetectedHeadset: Boolean = false,
) {
    val isExternalHeadphones: Boolean
        get() = type == AudioOutputType.WIRED_IEM ||
            type == AudioOutputType.USB_AUDIO ||
            type == AudioOutputType.BLUETOOTH_A2DP ||
            type == AudioOutputType.BLUETOOTH_LE

    val isBluetooth: Boolean
        get() = type == AudioOutputType.BLUETOOTH_A2DP || type == AudioOutputType.BLUETOOTH_LE
}

data class AudioInputDevice(
    val id: Int = -1,
    val name: String = "Phone",
    val type: AudioInputType = AudioInputType.BUILTIN_MIC,
    val address: String? = null,
)

data class AudioDeviceSnapshot(
    val activeOutput: AudioOutputDevice = AudioOutputDevice(),
    val availableOutputs: List<AudioOutputDevice> = listOf(
        AudioOutputDevice(id = -1, name = "Speaker", type = AudioOutputType.SPEAKER),
        AudioOutputDevice(id = -2, name = "Earpiece", type = AudioOutputType.EARPIECE),
    ),
    val availableInputs: List<AudioInputDevice> = listOf(
        AudioInputDevice(id = -1, name = "Phone", type = AudioInputType.BUILTIN_MIC),
    ),
    val hasExternalMicPresent: Boolean = false,
    val activeInputLabel: String = "Phone Mic",
    val connectedBluetoothAddresses: List<String> = emptyList(),
)

data class PermissionSnapshot(
    val hasRecordAudio: Boolean = false,
    val hasBluetoothConnect: Boolean = true,
    val hasPostNotifications: Boolean = true,
) {
    val hasStandardRoutingRequirements: Boolean
        get() = hasRecordAudio

    val hasAnyMissing: Boolean
        get() = !hasRecordAudio || !hasBluetoothConnect || !hasPostNotifications
}

data class RoutingApplyResult(
    val success: Boolean,
    val hfpSuppressed: Boolean = false,
    val iemOverrideApplied: Boolean = false,
    val errorMessage: String? = null,
)

data class RoutingSnapshot(
    val isLoading: Boolean = true,
    val isEnabled: Boolean = false,
    val isTransitioning: Boolean = false,
    val activeEngine: RoutingEngineMode = RoutingEngineMode.IDLE,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    val deviceSnapshot: AudioDeviceSnapshot = AudioDeviceSnapshot(),
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val hfpSuppressed: Boolean = false,
    val iemOverrideApplied: Boolean = false,
    val selectedInputOverride: AudioInputDevice? = null,
    val selectedOutputOverride: AudioOutputDevice? = null,
    val lastError: String? = null,
) {
    val effectiveOutput: AudioOutputDevice
        get() = selectedOutputOverride ?: deviceSnapshot.activeOutput

    val effectiveInput: AudioInputDevice
        get() = when {
            isEnabled -> AudioInputDevice(id = -1, name = "Phone", type = AudioInputType.BUILTIN_MIC)
            selectedInputOverride != null -> selectedInputOverride
            deviceSnapshot.hasExternalMicPresent -> {
                deviceSnapshot.availableInputs.firstOrNull { it.type != AudioInputType.BUILTIN_MIC }
                    ?: AudioInputDevice(id = -10, name = "External", type = AudioInputType.WIRED_HEADSET_MIC)
            }
            else -> deviceSnapshot.availableInputs.firstOrNull { it.type == AudioInputType.BUILTIN_MIC }
                ?: AudioInputDevice(id = -1, name = "Phone", type = AudioInputType.BUILTIN_MIC)
        }

    val preferredEnginePreview: RoutingEngineMode
        get() = when {
            activeEngine != RoutingEngineMode.IDLE -> activeEngine
            shizukuStatus == ShizukuStatus.READY -> RoutingEngineMode.SHIZUKU
            else -> RoutingEngineMode.STANDARD
        }

    val isSetupAttentionNeeded: Boolean
        get() = shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED ||
            shizukuStatus == ShizukuStatus.BINDER_DEAD ||
            (!permissions.hasRecordAudio && shizukuStatus != ShizukuStatus.READY)
}

sealed interface RoutingEvent {
    data object FallbackToStandard : RoutingEvent
    data object ShizukuReconnected : RoutingEvent
    data object PermissionsRequired : RoutingEvent
    data object RoutingRestored : RoutingEvent
    data class Error(val message: String) : RoutingEvent
}

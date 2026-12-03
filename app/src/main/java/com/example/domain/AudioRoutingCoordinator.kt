package com.example.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AudioRoutingCoordinator(
    private val repository: RoutingPreferencesRepository,
    private val deviceMonitor: AudioDeviceMonitor,
    private val shizukuBackend: ShizukuRoutingBackend,
    private val standardBackend: StandardRoutingBackend,
    private val permissionChecker: PermissionChecker,
    private val tileSyncNotifier: TileSyncNotifier,
    private val scope: CoroutineScope,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val debounceWindowMs: Long = 220L,
) {
    private val routingMutex = Mutex()
    private var started = false
    private var lastToggleAcceptedAtMs: Long = Long.MIN_VALUE

    private val _state = MutableStateFlow(
        RoutingSnapshot(
            isLoading = true,
            shizukuStatus = shizukuBackend.status.value,
            deviceSnapshot = deviceMonitor.deviceSnapshot.value,
            permissions = permissionChecker.currentPermissions(),
        ),
    )
    val state: StateFlow<RoutingSnapshot> = _state.asStateFlow()

    private val _events = MutableSharedFlow<RoutingEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<RoutingEvent> = _events.asSharedFlow()

    fun start() {
        if (started) return
        started = true

        deviceMonitor.startMonitoring()
        shizukuBackend.initialize()
        refreshPermissions()

        scope.launch {
            val savedEnabled = repository.isForcePhoneMicEnabled.first()
            _state.update {
                it.copy(
                    isLoading = false,
                    shizukuStatus = shizukuBackend.status.value,
                    deviceSnapshot = deviceMonitor.deviceSnapshot.value,
                    permissions = permissionChecker.currentPermissions(),
                )
            }
            if (savedEnabled) {
                applyRoutingLocked(targetEnabled = true, persist = false, emitRestoreEvent = false)
            } else {
                tileSyncNotifier.requestTileUpdate()
            }
        }

        // Observe live audio hot-plug events
        scope.launch {
            var initialized = false
            deviceMonitor.deviceSnapshot.collect { snapshot ->
                _state.update { current ->
                    val keptOutputOverride = current.selectedOutputOverride?.takeIf { selected ->
                        selected.id < 0 || snapshot.availableOutputs.any { it.id == selected.id }
                    }
                    val keptInputOverride = current.selectedInputOverride?.takeIf { selected ->
                        selected.type == AudioInputType.BUILTIN_MIC ||
                            selected.id < 0 ||
                            snapshot.availableInputs.any { it.id == selected.id }
                    }
                    current.copy(
                        deviceSnapshot = snapshot,
                        selectedOutputOverride = keptOutputOverride,
                        selectedInputOverride = keptInputOverride,
                    )
                }
                if (!initialized) {
                    initialized = true
                    return@collect
                }
                if (_state.value.isEnabled) {
                    applyRoutingLocked(targetEnabled = true, persist = false, emitRestoreEvent = false)
                } else {
                    tileSyncNotifier.requestTileUpdate()
                }
            }
        }

        // Observe Shizuku lifecycle transitions (binder death, reconnect, permission grant)
        scope.launch {
            var previousStatus: ShizukuStatus? = null
            shizukuBackend.status.collect { newStatus ->
                val prev = previousStatus
                previousStatus = newStatus
                _state.update { it.copy(shizukuStatus = newStatus) }

                if (prev == null) return@collect

                val current = _state.value
                if (!current.isEnabled) {
                    tileSyncNotifier.requestTileUpdate()
                    return@collect
                }

                when {
                    // Binder died or Shizuku stopped while active -> fail over cleanly to Standard
                    current.activeEngine == RoutingEngineMode.SHIZUKU &&
                        newStatus != ShizukuStatus.READY -> {
                        applyRoutingLocked(
                            targetEnabled = true,
                            persist = false,
                            emitRestoreEvent = false,
                            forceStandard = true,
                        )
                        _events.tryEmit(RoutingEvent.FallbackToStandard)
                    }

                    // Shizuku came back online while running in Standard fallback -> auto-upgrade
                    current.activeEngine == RoutingEngineMode.STANDARD &&
                        newStatus == ShizukuStatus.READY -> {
                        standardBackend.restoreDefaults()
                        applyRoutingLocked(
                            targetEnabled = true,
                            persist = false,
                            emitRestoreEvent = false,
                        )
                        _events.tryEmit(RoutingEvent.ShizukuReconnected)
                    }
                }
            }
        }
    }

    fun toggle(): Boolean {
        val now = clockMs()
        if (lastToggleAcceptedAtMs != Long.MIN_VALUE && (now - lastToggleAcceptedAtMs) < debounceWindowMs) {
            return false
        }
        lastToggleAcceptedAtMs = now
        val target = !_state.value.isEnabled
        if (!target) {
            _state.update { it.copy(selectedInputOverride = null) }
        }
        scope.launch {
            applyRoutingLocked(targetEnabled = target, persist = true, emitRestoreEvent = !target)
        }
        return true
    }

    fun setEnabled(enabled: Boolean) {
        lastToggleAcceptedAtMs = clockMs()
        if (!enabled) {
            _state.update { it.copy(selectedInputOverride = null) }
        }
        scope.launch {
            applyRoutingLocked(targetEnabled = enabled, persist = true, emitRestoreEvent = !enabled)
        }
    }

    fun selectInput(input: AudioInputDevice) {
        scope.launch {
            if (input.type == AudioInputType.BUILTIN_MIC) {
                _state.update { it.copy(selectedInputOverride = input) }
                applyRoutingLocked(targetEnabled = true, persist = true, emitRestoreEvent = false)
            } else {
                _state.update { it.copy(selectedInputOverride = input) }
                if (_state.value.isEnabled) {
                    applyRoutingLocked(targetEnabled = false, persist = true, emitRestoreEvent = false)
                } else {
                    tileSyncNotifier.requestTileUpdate()
                }
            }
        }
    }

    fun selectOutput(output: AudioOutputDevice) {
        scope.launch {
            _state.update { it.copy(selectedOutputOverride = output) }
            if (_state.value.isEnabled) {
                applyRoutingLocked(targetEnabled = true, persist = false, emitRestoreEvent = false)
            } else {
                routingMutex.withLock {
                    runCatching { standardBackend.selectOutputDevice(output) }
                    tileSyncNotifier.requestTileUpdate()
                }
            }
        }
    }

    fun refreshPermissions() {
        val latest = permissionChecker.currentPermissions()
        _state.update { it.copy(permissions = latest) }
        tileSyncNotifier.requestTileUpdate()
    }

    fun requestShizukuPermission() {
        shizukuBackend.requestPermission()
    }

    fun retryShizukuBind() {
        shizukuBackend.retryBind()
    }

    private suspend fun applyRoutingLocked(
        targetEnabled: Boolean,
        persist: Boolean,
        emitRestoreEvent: Boolean,
        forceStandard: Boolean = false,
    ) = routingMutex.withLock {
        val perms = permissionChecker.currentPermissions()
        val device = deviceMonitor.deviceSnapshot.value
        val shizukuStatus = shizukuBackend.status.value
        val targetOutput = _state.value.selectedOutputOverride ?: device.activeOutput

        _state.update {
            it.copy(
                isTransitioning = true,
                permissions = perms,
                deviceSnapshot = device,
                shizukuStatus = shizukuStatus,
                lastError = null,
            )
        }

        if (!targetEnabled) {
            // Defensive teardown across both backends to guarantee clean system audio & HFP restore
            runCatching { shizukuBackend.restoreDefaults() }
            runCatching { standardBackend.restoreDefaults() }
            val explicitOutput = _state.value.selectedOutputOverride
            if (explicitOutput != null) {
                runCatching { standardBackend.selectOutputDevice(explicitOutput) }
            }
            if (persist) {
                repository.setForcePhoneMicEnabled(false)
            }
            _state.update {
                it.copy(
                    isEnabled = false,
                    isTransitioning = false,
                    activeEngine = RoutingEngineMode.IDLE,
                    hfpSuppressed = false,
                    iemOverrideApplied = false,
                    lastError = null,
                )
            }
            tileSyncNotifier.requestTileUpdate()
            if (emitRestoreEvent) {
                _events.tryEmit(RoutingEvent.RoutingRestored)
            }
            return@withLock
        }

        // Primary path: Shizuku shell-level routing (uid 2000)
        if (!forceStandard && shizukuStatus == ShizukuStatus.READY) {
            val shizukuResult = shizukuBackend.enforceBuiltInMic(targetOutput)
            if (shizukuResult.success) {
                if (persist) {
                    repository.setForcePhoneMicEnabled(true)
                }
                _state.update {
                    it.copy(
                        isEnabled = true,
                        isTransitioning = false,
                        activeEngine = RoutingEngineMode.SHIZUKU,
                        hfpSuppressed = shizukuResult.hfpSuppressed,
                        iemOverrideApplied = shizukuResult.iemOverrideApplied,
                        selectedInputOverride = null,
                        lastError = null,
                    )
                }
                tileSyncNotifier.requestTileUpdate()
                return@withLock
            }
        }

        // Fallback path: Standard AudioManager + ForegroundService
        if (!perms.hasStandardRoutingRequirements) {
            if (persist) {
                repository.setForcePhoneMicEnabled(false)
            }
            _state.update {
                it.copy(
                    isEnabled = false,
                    isTransitioning = false,
                    activeEngine = RoutingEngineMode.IDLE,
                    hfpSuppressed = false,
                    iemOverrideApplied = false,
                )
            }
            tileSyncNotifier.requestTileUpdate()
            _events.tryEmit(RoutingEvent.PermissionsRequired)
            return@withLock
        }

        val standardResult = standardBackend.enforceBuiltInMic(
            output = targetOutput,
            engineLabel = "Standard",
        )
        if (standardResult.success) {
            if (persist) {
                repository.setForcePhoneMicEnabled(true)
            }
            _state.update {
                it.copy(
                    isEnabled = true,
                    isTransitioning = false,
                    activeEngine = RoutingEngineMode.STANDARD,
                    hfpSuppressed = standardResult.hfpSuppressed,
                    iemOverrideApplied = standardResult.iemOverrideApplied,
                    selectedInputOverride = null,
                    lastError = null,
                )
            }
            tileSyncNotifier.requestTileUpdate()
        } else {
            if (persist) {
                repository.setForcePhoneMicEnabled(false)
            }
            _state.update {
                it.copy(
                    isEnabled = false,
                    isTransitioning = false,
                    activeEngine = RoutingEngineMode.IDLE,
                    hfpSuppressed = false,
                    iemOverrideApplied = false,
                    lastError = standardResult.errorMessage,
                )
            }
            tileSyncNotifier.requestTileUpdate()
            _events.tryEmit(RoutingEvent.Error(standardResult.errorMessage ?: "Routing failed"))
        }
    }
}

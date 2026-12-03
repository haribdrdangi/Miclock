package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.AudioInputDevice
import com.example.domain.AudioOutputDevice
import com.example.domain.AudioRoutingCoordinator
import com.example.domain.RoutingEvent
import com.example.domain.RoutingSnapshot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DevicePickerKind {
    MIC,
    SPEAKER,
}

data class MicLockUiState(
    val routing: RoutingSnapshot = RoutingSnapshot(),
    val isSetupSheetVisible: Boolean = false,
    val activePicker: DevicePickerKind? = null,
)

sealed interface MicLockUiEvent {
    data object ShowFallbackSnackbar : MicLockUiEvent
    data object ShowShizukuReconnectedSnackbar : MicLockUiEvent
    data object ShowPermissionsPrompt : MicLockUiEvent
    data object ShowRestoredWithUndo : MicLockUiEvent
    data class ShowError(val message: String) : MicLockUiEvent
}

class MainViewModel(
    private val coordinator: AudioRoutingCoordinator,
) : ViewModel() {

    private val setupSheetVisible = MutableStateFlow(false)
    private val activePicker = MutableStateFlow<DevicePickerKind?>(null)

    val uiState: StateFlow<MicLockUiState> = combine(
        coordinator.state,
        setupSheetVisible,
        activePicker,
    ) { routing, sheetVisible, picker ->
        MicLockUiState(
            routing = routing,
            isSetupSheetVisible = sheetVisible,
            activePicker = picker,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MicLockUiState(routing = coordinator.state.value),
    )

    private val _uiEvents = MutableSharedFlow<MicLockUiEvent>(extraBufferCapacity = 8)
    val uiEvents: SharedFlow<MicLockUiEvent> = _uiEvents.asSharedFlow()

    init {
        viewModelScope.launch {
            coordinator.events.collect { event ->
                when (event) {
                    RoutingEvent.FallbackToStandard ->
                        _uiEvents.tryEmit(MicLockUiEvent.ShowFallbackSnackbar)
                    RoutingEvent.ShizukuReconnected ->
                        _uiEvents.tryEmit(MicLockUiEvent.ShowShizukuReconnectedSnackbar)
                    RoutingEvent.PermissionsRequired -> {
                        activePicker.value = null
                        setupSheetVisible.value = true
                        _uiEvents.tryEmit(MicLockUiEvent.ShowPermissionsPrompt)
                    }
                    RoutingEvent.RoutingRestored ->
                        _uiEvents.tryEmit(MicLockUiEvent.ShowRestoredWithUndo)
                    is RoutingEvent.Error ->
                        _uiEvents.tryEmit(MicLockUiEvent.ShowError(event.message))
                }
            }
        }
    }

    fun onHeroToggleClick() {
        coordinator.toggle()
    }

    fun onUndoDisable() {
        coordinator.setEnabled(true)
    }

    fun onOpenSetupSheet() {
        coordinator.refreshPermissions()
        activePicker.value = null
        setupSheetVisible.value = true
    }

    fun onDismissSetupSheet() {
        setupSheetVisible.value = false
    }

    fun onOpenMicPicker() {
        setupSheetVisible.value = false
        activePicker.value = DevicePickerKind.MIC
    }

    fun onOpenSpeakerPicker() {
        setupSheetVisible.value = false
        activePicker.value = DevicePickerKind.SPEAKER
    }

    fun onDismissDevicePicker() {
        activePicker.value = null
    }

    fun onSelectInput(input: AudioInputDevice) {
        activePicker.value = null
        coordinator.selectInput(input)
    }

    fun onSelectOutput(output: AudioOutputDevice) {
        activePicker.value = null
        coordinator.selectOutput(output)
    }

    fun onPermissionsResult() {
        coordinator.refreshPermissions()
    }

    fun onRequestShizukuPermission() {
        coordinator.requestShizukuPermission()
    }

    fun onRetryShizukuBind() {
        coordinator.retryShizukuBind()
    }

    fun onResume() {
        coordinator.refreshPermissions()
    }

    class Factory(
        private val coordinator: AudioRoutingCoordinator,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(coordinator) as T
        }
    }
}

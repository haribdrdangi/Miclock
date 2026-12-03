package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MainViewModel
import com.example.ui.MicLockScreen
import com.example.ui.MicLockUiEvent
import com.example.ui.theme.MicLockTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val container = (application as MicLockApplication).container
        MainViewModel.Factory(container.coordinator)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (intent?.getBooleanExtra(EXTRA_OPEN_SETUP_SHEET, false) == true) {
            viewModel.onOpenSetupSheet()
        }

        setContent {
            MicLockTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) {
                    viewModel.onPermissionsResult()
                }

                LaunchedEffect(Unit) {
                    viewModel.uiEvents.collect { event ->
                        when (event) {
                            MicLockUiEvent.ShowFallbackSnackbar -> {
                                snackbarHostState.showSnackbar(
                                    message = getString(R.string.msg_fallback_standard),
                                    duration = SnackbarDuration.Short,
                                )
                            }
                            MicLockUiEvent.ShowShizukuReconnectedSnackbar -> {
                                snackbarHostState.showSnackbar(
                                    message = getString(R.string.msg_shizuku_reconnected),
                                    duration = SnackbarDuration.Short,
                                )
                            }
                            MicLockUiEvent.ShowPermissionsPrompt -> {
                                snackbarHostState.showSnackbar(
                                    message = getString(R.string.msg_permission_needed),
                                    duration = SnackbarDuration.Short,
                                )
                            }
                            MicLockUiEvent.ShowRestoredWithUndo -> {
                                val result = snackbarHostState.showSnackbar(
                                    message = getString(R.string.msg_routing_restored),
                                    actionLabel = getString(R.string.action_undo),
                                    duration = SnackbarDuration.Short,
                                )
                                if (result == SnackbarResult.ActionPerformed) {
                                    viewModel.onUndoDisable()
                                }
                            }
                            is MicLockUiEvent.ShowError -> {
                                snackbarHostState.showSnackbar(
                                    message = event.message,
                                    duration = SnackbarDuration.Short,
                                )
                            }
                        }
                    }
                }

                MicLockScreen(
                    uiState = uiState,
                    snackbarHostState = snackbarHostState,
                    onHeroToggleClick = viewModel::onHeroToggleClick,
                    onEngineChipClick = viewModel::onOpenSetupSheet,
                    onOpenMicPicker = viewModel::onOpenMicPicker,
                    onOpenSpeakerPicker = viewModel::onOpenSpeakerPicker,
                    onDismissDevicePicker = viewModel::onDismissDevicePicker,
                    onSelectInput = viewModel::onSelectInput,
                    onSelectOutput = viewModel::onSelectOutput,
                    onDismissSetupSheet = viewModel::onDismissSetupSheet,
                    onAuthorizeShizuku = viewModel::onRequestShizukuPermission,
                    onReconnectShizuku = viewModel::onRetryShizukuBind,
                    onRequestMicPermission = {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onRequestBluetoothPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                    },
                    onRequestNotificationsPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_SETUP_SHEET, false)) {
            viewModel.onOpenSetupSheet()
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResume()
    }

    companion object {
        const val EXTRA_OPEN_SETUP_SHEET = "extra_open_setup_sheet"
    }
}

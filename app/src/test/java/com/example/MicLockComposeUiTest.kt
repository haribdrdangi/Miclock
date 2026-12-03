package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.example.domain.AudioDeviceSnapshot
import com.example.domain.AudioInputDevice
import com.example.domain.AudioInputType
import com.example.domain.AudioOutputDevice
import com.example.domain.AudioOutputType
import com.example.domain.PermissionSnapshot
import com.example.domain.RoutingEngineMode
import com.example.domain.RoutingSnapshot
import com.example.domain.ShizukuStatus
import com.example.ui.DevicePickerKind
import com.example.ui.DevicePickerSheetContent
import com.example.ui.MicLockScreen
import com.example.ui.MicLockUiState
import com.example.ui.SetupSheetContent
import com.example.ui.theme.MicLockTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MicLockComposeUiTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private fun settleAndCapture(filename: String) {
        composeTestRule.mainClock.advanceTimeBy(800L)
        ShadowLooper.idleMainLooper()
        composeTestRule.runOnIdle {
            val rootView = composeTestRule.activity.window.decorView.rootView
            val width = rootView.width.coerceAtLeast(1)
            val height = rootView.height.coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            rootView.draw(canvas)
            val outDir = File("build/audit_screenshots").apply { mkdirs() }
            val file = File(outDir, filename)
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            assertTrue("Screenshot $filename should be non-empty", file.length() > 1024L)
        }
    }

    @Test
    fun `hero latch switches between IDLE and LOCKED via tap and renders separated pickers without lock icon`() {
        composeTestRule.mainClock.autoAdvance = false

        val wiredIem = AudioOutputDevice(
            id = 1,
            name = "Wired IEM",
            type = AudioOutputType.WIRED_IEM,
            isMisdetectedHeadset = true,
        )

        var toggleCalls = 0
        composeTestRule.setContent {
            var enabled by remember { mutableStateOf(false) }
            val uiState = MicLockUiState(
                routing = RoutingSnapshot(
                    isLoading = false,
                    isEnabled = enabled,
                    activeEngine = if (enabled) RoutingEngineMode.SHIZUKU else RoutingEngineMode.IDLE,
                    shizukuStatus = ShizukuStatus.READY,
                    deviceSnapshot = AudioDeviceSnapshot(
                        activeOutput = wiredIem,
                        availableOutputs = listOf(
                            wiredIem,
                            AudioOutputDevice(id = -1, name = "Speaker", type = AudioOutputType.SPEAKER),
                            AudioOutputDevice(id = -2, name = "Earpiece", type = AudioOutputType.EARPIECE),
                        ),
                        availableInputs = listOf(
                            AudioInputDevice(id = -1, name = "Phone", type = AudioInputType.BUILTIN_MIC),
                            AudioInputDevice(id = 10, name = "Headset", type = AudioInputType.WIRED_HEADSET_MIC),
                        ),
                        hasExternalMicPresent = true,
                        activeInputLabel = "Headset Mic",
                    ),
                    permissions = PermissionSnapshot(
                        hasRecordAudio = true,
                        hasBluetoothConnect = true,
                        hasPostNotifications = true,
                    ),
                    iemOverrideApplied = enabled,
                ),
            )
            MicLockTheme(darkTheme = true, dynamicColor = false) {
                MicLockScreen(
                    uiState = uiState,
                    snackbarHostState = remember { SnackbarHostState() },
                    onHeroToggleClick = {
                        toggleCalls++
                        enabled = !enabled
                    },
                    onEngineChipClick = {},
                    onOpenMicPicker = {},
                    onOpenSpeakerPicker = {},
                    onDismissDevicePicker = {},
                    onSelectInput = {},
                    onSelectOutput = {},
                    onDismissSetupSheet = {},
                    onAuthorizeShizuku = {},
                    onReconnectShizuku = {},
                    onRequestMicPermission = {},
                    onRequestBluetoothPermission = {},
                    onRequestNotificationsPermission = {},
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.onNodeWithTag("hero_status_title", useUnmergedTree = true).assertTextEquals("IDLE")
        composeTestRule.onNodeWithTag("mic_picker_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("speaker_picker_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("routing_bridge_indicator").assertDoesNotExist()
        composeTestRule.onNodeWithTag("routing_input_value", useUnmergedTree = true).assertTextEquals("EXT")
        composeTestRule.onNodeWithTag("routing_output_value", useUnmergedTree = true).assertTextEquals("IEM")
        composeTestRule.onNodeWithTag("routing_detail_badge").assertDoesNotExist()

        // Tap hero latch -> LOCKED
        composeTestRule.onNodeWithTag("force_phone_mic_toggle").performClick()
        ShadowLooper.idleMainLooper()
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(800L)
        ShadowLooper.idleMainLooper()
        assertEquals("Expected 1 toggle call after performClick", 1, toggleCalls)

        composeTestRule.onNodeWithTag("hero_status_title", useUnmergedTree = true).assertTextEquals("LOCKED")
        composeTestRule.onNodeWithTag("routing_input_value", useUnmergedTree = true).assertTextEquals("PHONE")
        composeTestRule.onNodeWithTag("routing_detail_badge").assertIsDisplayed()
        composeTestRule.onNodeWithText("IEM FIX").assertIsDisplayed()

        settleAndCapture("02_on_wired_iem_shizuku_dark.png")

        // Tap again -> IDLE
        composeTestRule.onNodeWithTag("force_phone_mic_toggle").performClick()
        ShadowLooper.idleMainLooper()
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.mainClock.advanceTimeBy(800L)
        ShadowLooper.idleMainLooper()
        composeTestRule.onNodeWithTag("hero_status_title", useUnmergedTree = true).assertTextEquals("IDLE")
    }

    @Test
    fun `vertical swipe up locks phone mic and swipe down unlocks cleanly`() {
        composeTestRule.mainClock.autoAdvance = false

        composeTestRule.setContent {
            var enabled by remember { mutableStateOf(false) }
            val uiState = MicLockUiState(
                routing = RoutingSnapshot(
                    isLoading = false,
                    isEnabled = enabled,
                    activeEngine = if (enabled) RoutingEngineMode.SHIZUKU else RoutingEngineMode.IDLE,
                    shizukuStatus = ShizukuStatus.READY,
                    deviceSnapshot = AudioDeviceSnapshot(
                        activeOutput = AudioOutputDevice(
                            id = 2,
                            name = "Wired IEM",
                            type = AudioOutputType.WIRED_IEM,
                        ),
                    ),
                    permissions = PermissionSnapshot(
                        hasRecordAudio = true,
                        hasBluetoothConnect = true,
                        hasPostNotifications = true,
                    ),
                ),
            )
            MicLockTheme(darkTheme = true, dynamicColor = false) {
                MicLockScreen(
                    uiState = uiState,
                    snackbarHostState = remember { SnackbarHostState() },
                    onHeroToggleClick = { enabled = !enabled },
                    onEngineChipClick = {},
                    onOpenMicPicker = {},
                    onOpenSpeakerPicker = {},
                    onDismissDevicePicker = {},
                    onSelectInput = {},
                    onSelectOutput = {},
                    onDismissSetupSheet = {},
                    onAuthorizeShizuku = {},
                    onReconnectShizuku = {},
                    onRequestMicPermission = {},
                    onRequestBluetoothPermission = {},
                    onRequestNotificationsPermission = {},
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.onNodeWithTag("hero_status_title", useUnmergedTree = true).assertTextEquals("IDLE")

        composeTestRule.onNodeWithTag("force_phone_mic_toggle").performTouchInput {
            swipeUp()
        }
        composeTestRule.mainClock.advanceTimeBy(800L)
        composeTestRule.onNodeWithTag("hero_status_title", useUnmergedTree = true).assertTextEquals("LOCKED")

        composeTestRule.onNodeWithTag("force_phone_mic_toggle").performTouchInput {
            swipeDown()
        }
        composeTestRule.mainClock.advanceTimeBy(800L)
        composeTestRule.onNodeWithTag("hero_status_title", useUnmergedTree = true).assertTextEquals("IDLE")
    }

    @Test
    fun `renders OFF Speaker state in Light theme cleanly`() {
        composeTestRule.mainClock.autoAdvance = false

        val uiState = MicLockUiState(
            routing = RoutingSnapshot(
                isLoading = false,
                isEnabled = false,
                activeEngine = RoutingEngineMode.IDLE,
                shizukuStatus = ShizukuStatus.NOT_INSTALLED,
                deviceSnapshot = AudioDeviceSnapshot(
                    activeOutput = AudioOutputDevice(
                        name = "Speaker",
                        type = AudioOutputType.SPEAKER,
                    ),
                ),
                permissions = PermissionSnapshot(
                    hasRecordAudio = true,
                    hasBluetoothConnect = true,
                    hasPostNotifications = true,
                ),
            ),
        )

        composeTestRule.setContent {
            MicLockTheme(darkTheme = false, dynamicColor = false) {
                MicLockScreen(
                    uiState = uiState,
                    snackbarHostState = remember { SnackbarHostState() },
                    onHeroToggleClick = {},
                    onEngineChipClick = {},
                    onOpenMicPicker = {},
                    onOpenSpeakerPicker = {},
                    onDismissDevicePicker = {},
                    onSelectInput = {},
                    onSelectOutput = {},
                    onDismissSetupSheet = {},
                    onAuthorizeShizuku = {},
                    onReconnectShizuku = {},
                    onRequestMicPermission = {},
                    onRequestBluetoothPermission = {},
                    onRequestNotificationsPermission = {},
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.onNodeWithTag("hero_status_title", useUnmergedTree = true).assertTextEquals("IDLE")
        composeTestRule.onNodeWithTag("routing_input_value", useUnmergedTree = true).assertTextEquals("AUTO")
        composeTestRule.onNodeWithTag("routing_output_value", useUnmergedTree = true).assertTextEquals("SPK")
        composeTestRule.onNodeWithTag("engine_status_chip").assertIsDisplayed()
        settleAndCapture("01_off_speaker_light.png")
    }

    @Test
    fun `renders Bluetooth Shizuku HFP suppression state in Dark theme`() {
        composeTestRule.mainClock.autoAdvance = false

        val uiState = MicLockUiState(
            routing = RoutingSnapshot(
                isLoading = false,
                isEnabled = true,
                activeEngine = RoutingEngineMode.SHIZUKU,
                shizukuStatus = ShizukuStatus.READY,
                deviceSnapshot = AudioDeviceSnapshot(
                    activeOutput = AudioOutputDevice(
                        id = 5,
                        name = "Sony WH-1000XM5",
                        type = AudioOutputType.BLUETOOTH_A2DP,
                        address = "AA:BB:CC:DD:EE:FF",
                    ),
                    hasExternalMicPresent = true,
                ),
                permissions = PermissionSnapshot(
                    hasRecordAudio = true,
                    hasBluetoothConnect = true,
                    hasPostNotifications = true,
                ),
                hfpSuppressed = true,
            ),
        )

        composeTestRule.setContent {
            MicLockTheme(darkTheme = true, dynamicColor = false) {
                MicLockScreen(
                    uiState = uiState,
                    snackbarHostState = remember { SnackbarHostState() },
                    onHeroToggleClick = {},
                    onEngineChipClick = {},
                    onOpenMicPicker = {},
                    onOpenSpeakerPicker = {},
                    onDismissDevicePicker = {},
                    onSelectInput = {},
                    onSelectOutput = {},
                    onDismissSetupSheet = {},
                    onAuthorizeShizuku = {},
                    onReconnectShizuku = {},
                    onRequestMicPermission = {},
                    onRequestBluetoothPermission = {},
                    onRequestNotificationsPermission = {},
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(800L)
        composeTestRule.onNodeWithTag("routing_output_value", useUnmergedTree = true).assertTextEquals("SONY WH-1000XM5")
        composeTestRule.onNodeWithText("HFP OFF").assertIsDisplayed()
        composeTestRule.onNodeWithText("SHIZUKU").assertIsDisplayed()
        settleAndCapture("03_on_bluetooth_shizuku_dark.png")
    }

    @Test
    fun `renders Standard fallback mode with Bluetooth in Light theme`() {
        composeTestRule.mainClock.autoAdvance = false

        val uiState = MicLockUiState(
            routing = RoutingSnapshot(
                isLoading = false,
                isEnabled = true,
                activeEngine = RoutingEngineMode.STANDARD,
                shizukuStatus = ShizukuStatus.NOT_RUNNING,
                deviceSnapshot = AudioDeviceSnapshot(
                    activeOutput = AudioOutputDevice(
                        id = 6,
                        name = "Pixel Buds Pro 2",
                        type = AudioOutputType.BLUETOOTH_A2DP,
                    ),
                ),
                permissions = PermissionSnapshot(
                    hasRecordAudio = true,
                    hasBluetoothConnect = true,
                    hasPostNotifications = true,
                ),
                hfpSuppressed = true,
            ),
        )

        composeTestRule.setContent {
            MicLockTheme(darkTheme = false, dynamicColor = false) {
                MicLockScreen(
                    uiState = uiState,
                    snackbarHostState = remember { SnackbarHostState() },
                    onHeroToggleClick = {},
                    onEngineChipClick = {},
                    onOpenMicPicker = {},
                    onOpenSpeakerPicker = {},
                    onDismissDevicePicker = {},
                    onSelectInput = {},
                    onSelectOutput = {},
                    onDismissSetupSheet = {},
                    onAuthorizeShizuku = {},
                    onReconnectShizuku = {},
                    onRequestMicPermission = {},
                    onRequestBluetoothPermission = {},
                    onRequestNotificationsPermission = {},
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(800L)
        composeTestRule.onNodeWithText("STD").assertIsDisplayed()
        composeTestRule.onNodeWithTag("routing_output_value", useUnmergedTree = true).assertTextEquals("PIXEL BUDS PRO 2")
        settleAndCapture("04_on_bluetooth_standard_light.png")
    }

    @Test
    fun `setup sheet triggers Shizuku authorization and runtime permission actions cleanly`() {
        composeTestRule.mainClock.autoAdvance = false

        var authorizeCount = 0
        var micGrantCount = 0
        var btGrantCount = 0
        var notifGrantCount = 0
        var closeCount = 0

        composeTestRule.setContent {
            MicLockTheme(darkTheme = true, dynamicColor = false) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    SetupSheetContent(
                        shizukuStatus = ShizukuStatus.PERMISSION_REQUIRED,
                        permissions = PermissionSnapshot(
                            hasRecordAudio = false,
                            hasBluetoothConnect = false,
                            hasPostNotifications = true,
                        ),
                        onAuthorizeShizuku = { authorizeCount++ },
                        onReconnectShizuku = {},
                        onRequestMicPermission = { micGrantCount++ },
                        onRequestBluetoothPermission = { btGrantCount++ },
                        onRequestNotificationsPermission = { notifGrantCount++ },
                        onDismiss = { closeCount++ },
                    )
                }
            }
        }

        composeTestRule.mainClock.advanceTimeBy(300L)
        settleAndCapture("05_setup_sheet_dark.png")

        composeTestRule.onNodeWithTag("shizuku_authorize_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("grant_mic_permission_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("grant_bt_permission_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("setup_close_button").assertIsDisplayed().performClick()

        assertEquals(1, authorizeCount)
        assertEquals(1, micGrantCount)
        assertEquals(1, btGrantCount)
        assertEquals(0, notifGrantCount)
        assertEquals(1, closeCount)
    }

    @Test
    fun `individual speaker picker switches active output device cleanly and captures dark picker sheet`() {
        composeTestRule.mainClock.autoAdvance = false

        val wiredIem = AudioOutputDevice(id = 4, name = "Wired IEM", type = AudioOutputType.WIRED_IEM)
        val speaker = AudioOutputDevice(id = -1, name = "Speaker", type = AudioOutputType.SPEAKER)
        val earpiece = AudioOutputDevice(id = -2, name = "Earpiece", type = AudioOutputType.EARPIECE)

        var selectedOutput: AudioOutputDevice? = null

        composeTestRule.setContent {
            MicLockTheme(darkTheme = true, dynamicColor = false) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    DevicePickerSheetContent(
                        kind = DevicePickerKind.SPEAKER,
                        routing = RoutingSnapshot(
                            isLoading = false,
                            isEnabled = true,
                            activeEngine = RoutingEngineMode.SHIZUKU,
                            deviceSnapshot = AudioDeviceSnapshot(
                                activeOutput = wiredIem,
                                availableOutputs = listOf(wiredIem, speaker, earpiece),
                            ),
                        ),
                        onSelectInput = {},
                        onSelectOutput = { selectedOutput = it },
                        onDismiss = {},
                    )
                }
            }
        }

        composeTestRule.mainClock.advanceTimeBy(300L)
        settleAndCapture("06_speaker_picker_dark.png")

        composeTestRule.onNodeWithTag("picker_out_earpiece").assertIsDisplayed().performClick()
        assertEquals(earpiece, selectedOutput)
    }

    @Test
    fun `tapping speaker picker capsule opens inline device picker and updates output`() {
        composeTestRule.mainClock.autoAdvance = false

        val speaker = AudioOutputDevice(id = -1, name = "Speaker", type = AudioOutputType.SPEAKER)
        val earpiece = AudioOutputDevice(id = -2, name = "Earpiece", type = AudioOutputType.EARPIECE)

        composeTestRule.setContent {
            var picker by remember { mutableStateOf<DevicePickerKind?>(null) }
            var outputOverride by remember { mutableStateOf<AudioOutputDevice?>(null) }

            MicLockTheme(darkTheme = true, dynamicColor = false) {
                MicLockScreen(
                    uiState = MicLockUiState(
                        routing = RoutingSnapshot(
                            isLoading = false,
                            isEnabled = false,
                            shizukuStatus = ShizukuStatus.NOT_INSTALLED,
                            deviceSnapshot = AudioDeviceSnapshot(
                                activeOutput = speaker,
                                availableOutputs = listOf(speaker, earpiece),
                            ),
                            selectedOutputOverride = outputOverride,
                            permissions = PermissionSnapshot(
                                hasRecordAudio = true,
                                hasBluetoothConnect = true,
                                hasPostNotifications = true,
                            ),
                        ),
                        activePicker = picker,
                    ),
                    snackbarHostState = remember { SnackbarHostState() },
                    onHeroToggleClick = {},
                    onEngineChipClick = {},
                    onOpenMicPicker = { picker = DevicePickerKind.MIC },
                    onOpenSpeakerPicker = { picker = DevicePickerKind.SPEAKER },
                    onDismissDevicePicker = { picker = null },
                    onSelectInput = { picker = null },
                    onSelectOutput = {
                        outputOverride = it
                        picker = null
                    },
                    onDismissSetupSheet = {},
                    onAuthorizeShizuku = {},
                    onReconnectShizuku = {},
                    onRequestMicPermission = {},
                    onRequestBluetoothPermission = {},
                    onRequestNotificationsPermission = {},
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.onNodeWithTag("routing_output_value", useUnmergedTree = true).assertTextEquals("SPK")

        composeTestRule.onNodeWithTag("speaker_picker_button").performClick()
        composeTestRule.mainClock.advanceTimeByFrame()
        ShadowLooper.idleMainLooper()
        composeTestRule.mainClock.advanceTimeBy(800L)
        ShadowLooper.idleMainLooper()

        composeTestRule.onNodeWithTag("device_picker_sheet").assertExists()
        composeTestRule.onNodeWithTag("picker_out_earpiece").performClick()
        composeTestRule.mainClock.advanceTimeByFrame()
        ShadowLooper.idleMainLooper()
        composeTestRule.mainClock.advanceTimeBy(800L)
        ShadowLooper.idleMainLooper()

        composeTestRule.onNodeWithTag("routing_output_value", useUnmergedTree = true).assertTextEquals("EAR")
    }

    @Test
    fun `tapping engine chip opens inline setup bottom sheet`() {
        composeTestRule.mainClock.autoAdvance = false
        var chipClicked = false

        composeTestRule.setContent {
            var sheetOpen by remember { mutableStateOf(false) }
            MicLockTheme(darkTheme = false, dynamicColor = false) {
                MicLockScreen(
                    uiState = MicLockUiState(
                        routing = RoutingSnapshot(
                            isLoading = false,
                            isEnabled = false,
                            shizukuStatus = ShizukuStatus.PERMISSION_REQUIRED,
                            permissions = PermissionSnapshot(
                                hasRecordAudio = false,
                                hasBluetoothConnect = true,
                                hasPostNotifications = true,
                            ),
                        ),
                        isSetupSheetVisible = sheetOpen,
                    ),
                    snackbarHostState = remember { SnackbarHostState() },
                    onHeroToggleClick = {},
                    onEngineChipClick = {
                        chipClicked = true
                        sheetOpen = true
                    },
                    onOpenMicPicker = {},
                    onOpenSpeakerPicker = {},
                    onDismissDevicePicker = {},
                    onSelectInput = {},
                    onSelectOutput = {},
                    onDismissSetupSheet = { sheetOpen = false },
                    onAuthorizeShizuku = {},
                    onReconnectShizuku = {},
                    onRequestMicPermission = {},
                    onRequestBluetoothPermission = {},
                    onRequestNotificationsPermission = {},
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.onNodeWithText("SETUP").assertIsDisplayed()
        composeTestRule.onNodeWithTag("engine_status_chip").performClick()
        composeTestRule.mainClock.advanceTimeByFrame()
        ShadowLooper.idleMainLooper()
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        ShadowLooper.idleMainLooper()
        assertTrue(chipClicked)
        composeTestRule.onNodeWithTag("setup_bottom_sheet").assertExists()
    }
}

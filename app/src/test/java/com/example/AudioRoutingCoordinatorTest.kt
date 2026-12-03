package com.example

import android.service.quicksettings.Tile
import com.example.domain.AudioDeviceMonitor
import com.example.domain.AudioDeviceSnapshot
import com.example.domain.AudioInputDevice
import com.example.domain.AudioInputType
import com.example.domain.AudioOutputDevice
import com.example.domain.AudioOutputType
import com.example.domain.AudioRoutingCoordinator
import com.example.domain.PermissionChecker
import com.example.domain.PermissionSnapshot
import com.example.domain.RoutingApplyResult
import com.example.domain.RoutingEngineMode
import com.example.domain.RoutingEvent
import com.example.domain.RoutingPreferencesRepository
import com.example.domain.RoutingSnapshot
import com.example.domain.ShizukuRoutingBackend
import com.example.domain.ShizukuStatus
import com.example.domain.StandardRoutingBackend
import com.example.domain.TileSyncNotifier
import com.example.service.TileStateFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AudioRoutingCoordinatorTest {

    private class FakePreferencesRepository(initialEnabled: Boolean = false) :
        RoutingPreferencesRepository {
        private val flow = MutableStateFlow(initialEnabled)
        override val isForcePhoneMicEnabled: Flow<Boolean> = flow
        val savedValues = mutableListOf<Boolean>()

        override suspend fun setForcePhoneMicEnabled(enabled: Boolean) {
            savedValues.add(enabled)
            flow.value = enabled
        }
    }

    private class FakeDeviceMonitor(initial: AudioDeviceSnapshot = AudioDeviceSnapshot()) :
        AudioDeviceMonitor {
        private val _snapshot = MutableStateFlow(initial)
        override val deviceSnapshot: StateFlow<AudioDeviceSnapshot> = _snapshot.asStateFlow()

        override fun startMonitoring() = Unit
        override fun stopMonitoring() = Unit
        override fun refreshNow() = Unit

        fun emitDevice(snapshot: AudioDeviceSnapshot) {
            _snapshot.value = snapshot
        }
    }

    private class FakeShizukuBackend(initialStatus: ShizukuStatus = ShizukuStatus.READY) :
        ShizukuRoutingBackend {
        private val _status = MutableStateFlow(initialStatus)
        override val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

        val enforcedOutputs = mutableListOf<AudioOutputDevice>()
        var restoreCount = 0
        var shouldFailEnforce = false

        override fun initialize() = Unit
        override fun requestPermission() = Unit
        override fun retryBind() = Unit

        override suspend fun enforceBuiltInMic(output: AudioOutputDevice): RoutingApplyResult {
            enforcedOutputs.add(output)
            if (shouldFailEnforce) {
                return RoutingApplyResult(success = false, errorMessage = "Shizuku IPC failed")
            }
            return RoutingApplyResult(
                success = true,
                hfpSuppressed = output.isBluetooth,
                iemOverrideApplied = output.isMisdetectedHeadset,
            )
        }

        override suspend fun restoreDefaults(): Boolean {
            restoreCount++
            return true
        }

        override fun release() = Unit

        fun setStatus(newStatus: ShizukuStatus) {
            _status.value = newStatus
        }
    }

    private class FakeStandardBackend : StandardRoutingBackend {
        val enforcedOutputs = mutableListOf<AudioOutputDevice>()
        val selectedOutputs = mutableListOf<AudioOutputDevice>()
        var restoreCount = 0
        var shouldFail = false

        override suspend fun enforceBuiltInMic(
            output: AudioOutputDevice,
            engineLabel: String,
        ): RoutingApplyResult {
            enforcedOutputs.add(output)
            if (shouldFail) {
                return RoutingApplyResult(success = false, errorMessage = "Standard failed")
            }
            return RoutingApplyResult(
                success = true,
                hfpSuppressed = output.isBluetooth,
                iemOverrideApplied = output.isMisdetectedHeadset,
            )
        }

        override suspend fun selectOutputDevice(output: AudioOutputDevice): Boolean {
            selectedOutputs.add(output)
            return true
        }

        override suspend fun restoreDefaults(): Boolean {
            restoreCount++
            return true
        }
    }

    private class FakePermissionChecker(
        var snapshot: PermissionSnapshot = PermissionSnapshot(
            hasRecordAudio = true,
            hasBluetoothConnect = true,
            hasPostNotifications = true,
        ),
    ) : PermissionChecker {
        override fun currentPermissions(): PermissionSnapshot = snapshot
    }

    private class FakeTileNotifier : TileSyncNotifier {
        var updateCount = 0
        override fun requestTileUpdate() {
            updateCount++
        }
    }

    private data class TestHarness(
        val coordinator: AudioRoutingCoordinator,
        val repo: FakePreferencesRepository,
        val monitor: FakeDeviceMonitor,
        val shizuku: FakeShizukuBackend,
        val standard: FakeStandardBackend,
        val permChecker: FakePermissionChecker,
        val tileNotifier: FakeTileNotifier,
        val coordinatorScope: CoroutineScope,
    )

    private fun TestScope.createHarness(
        initialEnabled: Boolean = false,
        shizukuStatus: ShizukuStatus = ShizukuStatus.READY,
        initialDevice: AudioDeviceSnapshot = AudioDeviceSnapshot(),
        permissions: PermissionSnapshot = PermissionSnapshot(
            hasRecordAudio = true,
            hasBluetoothConnect = true,
            hasPostNotifications = true,
        ),
        clockRef: () -> Long = { 10_000L },
    ): TestHarness {
        val repo = FakePreferencesRepository(initialEnabled)
        val monitor = FakeDeviceMonitor(initialDevice)
        val shizuku = FakeShizukuBackend(shizukuStatus)
        val standard = FakeStandardBackend()
        val permChecker = FakePermissionChecker(permissions)
        val tileNotifier = FakeTileNotifier()
        val coordScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))

        val coordinator = AudioRoutingCoordinator(
            repository = repo,
            deviceMonitor = monitor,
            shizukuBackend = shizuku,
            standardBackend = standard,
            permissionChecker = permChecker,
            tileSyncNotifier = tileNotifier,
            scope = coordScope,
            clockMs = clockRef,
            debounceWindowMs = 220L,
        )
        coordinator.start()
        advanceUntilIdle()
        return TestHarness(
            coordinator,
            repo,
            monitor,
            shizuku,
            standard,
            permChecker,
            tileNotifier,
            coordScope,
        )
    }

    @Test
    fun `toggling ON with wired misdetected IEM uses Shizuku primary and applies IEM override`() =
        runTest {
            val wiredIem = AudioOutputDevice(
                id = 7,
                name = "Moondrop Blessing 3",
                type = AudioOutputType.WIRED_IEM,
                isMisdetectedHeadset = true,
            )
            val harness = createHarness(
                shizukuStatus = ShizukuStatus.READY,
                initialDevice = AudioDeviceSnapshot(
                    activeOutput = wiredIem,
                    hasExternalMicPresent = true,
                    activeInputLabel = "Headset Mic",
                ),
            )
            try {
                assertFalse(harness.coordinator.state.value.isEnabled)
                assertTrue(harness.coordinator.toggle())
                advanceUntilIdle()

                val state = harness.coordinator.state.value
                assertTrue("Expected enabled, got $state", state.isEnabled)
                assertEquals(RoutingEngineMode.SHIZUKU, state.activeEngine)
                assertTrue(state.iemOverrideApplied)
                assertEquals(listOf(wiredIem), harness.shizuku.enforcedOutputs)
                assertTrue(harness.standard.enforcedOutputs.isEmpty())
                assertEquals(true, harness.repo.savedValues.last())
                assertTrue(harness.tileNotifier.updateCount >= 2)
            } finally {
                harness.coordinatorScope.cancel()
            }
        }

    @Test
    fun `toggling OFF cleanly restores both Shizuku HFP and standard communication defaults`() =
        runTest {
            var now = 1_000L
            val btHeadset = AudioOutputDevice(
                id = 12,
                name = "Sony WH-1000XM5",
                type = AudioOutputType.BLUETOOTH_A2DP,
                address = "AA:BB:CC:DD:EE:FF",
            )
            val harness = createHarness(
                shizukuStatus = ShizukuStatus.READY,
                initialDevice = AudioDeviceSnapshot(activeOutput = btHeadset),
                clockRef = { now },
            )
            try {
                assertTrue(harness.coordinator.toggle())
                advanceUntilIdle()
                assertTrue(harness.coordinator.state.value.hfpSuppressed)

                now += 500L
                assertTrue(harness.coordinator.toggle())
                advanceUntilIdle()

                val state = harness.coordinator.state.value
                assertFalse(state.isEnabled)
                assertFalse(state.hfpSuppressed)
                assertEquals(RoutingEngineMode.IDLE, state.activeEngine)
                assertEquals(1, harness.shizuku.restoreCount)
                assertEquals(1, harness.standard.restoreCount)
                assertEquals(false, harness.repo.savedValues.last())
            } finally {
                harness.coordinatorScope.cancel()
            }
        }

    @Test
    fun `falls back cleanly to Standard mode when Shizuku is unavailable`() = runTest {
        val harness = createHarness(shizukuStatus = ShizukuStatus.NOT_INSTALLED)
        try {
            assertTrue(harness.coordinator.toggle())
            advanceUntilIdle()

            val state = harness.coordinator.state.value
            assertTrue("Expected enabled, got $state", state.isEnabled)
            assertEquals(RoutingEngineMode.STANDARD, state.activeEngine)
            assertEquals(1, harness.standard.enforcedOutputs.size)
            assertTrue(harness.shizuku.enforcedOutputs.isEmpty())
        } finally {
            harness.coordinatorScope.cancel()
        }
    }

    @Test
    fun `recovers from Shizuku binder death by falling back to Standard and auto-upgrades on reconnect`() =
        runTest {
            val events = mutableListOf<RoutingEvent>()
            val harness = createHarness(shizukuStatus = ShizukuStatus.READY)
            val collectJob = harness.coordinatorScope.launch {
                harness.coordinator.events.collect { events.add(it) }
            }
            try {
                // Enable via Shizuku
                harness.coordinator.toggle()
                advanceUntilIdle()
                assertEquals(RoutingEngineMode.SHIZUKU, harness.coordinator.state.value.activeEngine)

                // Simulate Shizuku binder death mid-session
                harness.shizuku.setStatus(ShizukuStatus.BINDER_DEAD)
                advanceUntilIdle()

                assertTrue(harness.coordinator.state.value.isEnabled)
                assertEquals(RoutingEngineMode.STANDARD, harness.coordinator.state.value.activeEngine)
                assertTrue(events.contains(RoutingEvent.FallbackToStandard))

                // Simulate post-reboot / Shizuku restart reconnect
                harness.shizuku.setStatus(ShizukuStatus.READY)
                advanceUntilIdle()

                assertTrue(harness.coordinator.state.value.isEnabled)
                assertEquals(RoutingEngineMode.SHIZUKU, harness.coordinator.state.value.activeEngine)
                assertTrue(events.contains(RoutingEvent.ShizukuReconnected))
                assertEquals(1, harness.standard.restoreCount)
            } finally {
                collectJob.cancel()
                harness.coordinatorScope.cancel()
            }
        }

    @Test
    fun `rapid repeated toggles within debounce window are safely ignored`() = runTest {
        var now = 5_000L
        val harness = createHarness(clockRef = { now })
        try {
            assertTrue(harness.coordinator.toggle()) // t=5000 accepted -> ON
            now = 5_080L
            assertFalse(harness.coordinator.toggle()) // +80ms debounced
            now = 5_190L
            assertFalse(harness.coordinator.toggle()) // +190ms debounced
            advanceUntilIdle()

            assertTrue(harness.coordinator.state.value.isEnabled)

            now = 5_250L // +250ms past last accepted toggle -> accepted -> OFF
            assertTrue(harness.coordinator.toggle())
            advanceUntilIdle()

            assertFalse(harness.coordinator.state.value.isEnabled)
        } finally {
            harness.coordinatorScope.cancel()
        }
    }

    @Test
    fun `hot-plug device events re-apply routing while ON and stay idle while OFF`() = runTest {
        val harness = createHarness(shizukuStatus = ShizukuStatus.READY)
        try {
            // Hot-plug while OFF does NOT enforce routing
            val wiredIem = AudioOutputDevice(
                id = 2,
                name = "Wired IEM",
                type = AudioOutputType.WIRED_IEM,
                isMisdetectedHeadset = true,
            )
            harness.monitor.emitDevice(AudioDeviceSnapshot(activeOutput = wiredIem))
            advanceUntilIdle()
            assertTrue(harness.shizuku.enforcedOutputs.isEmpty())

            // Turn ON -> enforces Wired IEM
            harness.coordinator.toggle()
            advanceUntilIdle()
            assertEquals(1, harness.shizuku.enforcedOutputs.size)
            assertTrue(harness.coordinator.state.value.iemOverrideApplied)

            // Hot-plug Bluetooth headphones while ON -> automatically re-applies with HFP suppression
            val bt = AudioOutputDevice(
                id = 9,
                name = "Pixel Buds Pro 2",
                type = AudioOutputType.BLUETOOTH_A2DP,
                address = "11:22:33:44:55:66",
            )
            harness.monitor.emitDevice(AudioDeviceSnapshot(activeOutput = bt))
            advanceUntilIdle()

            assertEquals(2, harness.shizuku.enforcedOutputs.size)
            assertEquals(bt, harness.shizuku.enforcedOutputs.last())
            assertTrue(harness.coordinator.state.value.hfpSuppressed)
            assertFalse(harness.coordinator.state.value.iemOverrideApplied)
        } finally {
            harness.coordinatorScope.cancel()
        }
    }

    @Test
    fun `missing microphone permission in Standard mode prompts setup instead of crashing`() =
        runTest {
            val events = mutableListOf<RoutingEvent>()
            val harness = createHarness(
                shizukuStatus = ShizukuStatus.NOT_RUNNING,
                permissions = PermissionSnapshot(
                    hasRecordAudio = false,
                    hasBluetoothConnect = false,
                    hasPostNotifications = false,
                ),
            )
            val collectJob = harness.coordinatorScope.launch {
                harness.coordinator.events.collect { events.add(it) }
            }
            try {
                harness.coordinator.toggle()
                advanceUntilIdle()

                assertFalse(harness.coordinator.state.value.isEnabled)
                assertEquals(RoutingEngineMode.IDLE, harness.coordinator.state.value.activeEngine)
                assertTrue(events.contains(RoutingEvent.PermissionsRequired))
                assertTrue(harness.standard.enforcedOutputs.isEmpty())
            } finally {
                collectJob.cancel()
                harness.coordinatorScope.cancel()
            }
        }

    @Test
    fun `Quick Settings tile presentation stays strictly synced with routing snapshot`() {
        val offSnapshot = RoutingSnapshot(isLoading = false, isEnabled = false)
        val offTile = TileStateFormatter.format(offSnapshot)
        assertEquals(Tile.STATE_INACTIVE, offTile.tileState)
        assertEquals("Phone Mic", offTile.label)
        assertEquals("Off", offTile.subtitle)

        val wiredShizuku = RoutingSnapshot(
            isLoading = false,
            isEnabled = true,
            activeEngine = RoutingEngineMode.SHIZUKU,
            shizukuStatus = ShizukuStatus.READY,
            deviceSnapshot = AudioDeviceSnapshot(
                activeOutput = AudioOutputDevice(
                    name = "Wired IEM",
                    type = AudioOutputType.WIRED_IEM,
                ),
            ),
        )
        val wiredTile = TileStateFormatter.format(wiredShizuku)
        assertEquals(Tile.STATE_ACTIVE, wiredTile.tileState)
        assertEquals("Wired IEM · Shizuku", wiredTile.subtitle)

        val btStandard = RoutingSnapshot(
            isLoading = false,
            isEnabled = true,
            activeEngine = RoutingEngineMode.STANDARD,
            shizukuStatus = ShizukuStatus.NOT_INSTALLED,
            deviceSnapshot = AudioDeviceSnapshot(
                activeOutput = AudioOutputDevice(
                    name = "Sony WH-1000XM5",
                    type = AudioOutputType.BLUETOOTH_A2DP,
                ),
            ),
        )
        val btTile = TileStateFormatter.format(btStandard)
        assertEquals(Tile.STATE_ACTIVE, btTile.tileState)
        assertEquals("Sony WH-1000XM5 · Standard", btTile.subtitle)
    }

    @Test
    fun `individual speaker selection switches output directly when idle and re-applies locked routing when active`() =
        runTest {
            val speaker = AudioOutputDevice(id = -1, name = "Speaker", type = AudioOutputType.SPEAKER)
            val earpiece = AudioOutputDevice(id = -2, name = "Earpiece", type = AudioOutputType.EARPIECE)
            val wiredIem = AudioOutputDevice(id = 7, name = "Wired IEM", type = AudioOutputType.WIRED_IEM)

            val harness = createHarness(
                shizukuStatus = ShizukuStatus.READY,
                initialDevice = AudioDeviceSnapshot(
                    activeOutput = wiredIem,
                    availableOutputs = listOf(wiredIem, speaker, earpiece),
                ),
            )
            try {
                // While idle, switching speaker routes directly via standardBackend.selectOutputDevice
                harness.coordinator.selectOutput(earpiece)
                advanceUntilIdle()
                assertEquals(earpiece, harness.coordinator.state.value.effectiveOutput)
                assertEquals(listOf(earpiece), harness.standard.selectedOutputs)
                assertFalse(harness.coordinator.state.value.isEnabled)

                // Lock phone mic -> uses the selected earpiece output
                harness.coordinator.toggle()
                advanceUntilIdle()
                assertTrue(harness.coordinator.state.value.isEnabled)
                assertEquals(earpiece, harness.shizuku.enforcedOutputs.last())

                // Switch back to Wired IEM while locked -> re-applies Shizuku routing to Wired IEM
                harness.coordinator.selectOutput(wiredIem)
                advanceUntilIdle()
                assertEquals(wiredIem, harness.coordinator.state.value.effectiveOutput)
                assertEquals(wiredIem, harness.shizuku.enforcedOutputs.last())
            } finally {
                harness.coordinatorScope.cancel()
            }
        }

    @Test
    fun `individual mic selection locks built-in mic or releases to external mic cleanly`() =
        runTest {
            val phoneMic = AudioInputDevice(id = -1, name = "Phone", type = AudioInputType.BUILTIN_MIC)
            val headsetMic = AudioInputDevice(id = 12, name = "Headset", type = AudioInputType.WIRED_HEADSET_MIC)

            val harness = createHarness(
                shizukuStatus = ShizukuStatus.READY,
                initialDevice = AudioDeviceSnapshot(
                    activeOutput = AudioOutputDevice(id = 3, name = "Wired IEM", type = AudioOutputType.WIRED_IEM),
                    availableInputs = listOf(phoneMic, headsetMic),
                    hasExternalMicPresent = true,
                ),
            )
            try {
                // Selecting built-in Phone Mic locks routing ON
                harness.coordinator.selectInput(phoneMic)
                advanceUntilIdle()
                assertTrue(harness.coordinator.state.value.isEnabled)
                assertEquals(AudioInputType.BUILTIN_MIC, harness.coordinator.state.value.effectiveInput.type)

                // Selecting external headset mic unlocks Phone Mic lock and activates external input
                harness.coordinator.selectInput(headsetMic)
                advanceUntilIdle()
                assertFalse(harness.coordinator.state.value.isEnabled)
                assertEquals(headsetMic, harness.coordinator.state.value.effectiveInput)
            } finally {
                harness.coordinatorScope.cancel()
            }
        }
}

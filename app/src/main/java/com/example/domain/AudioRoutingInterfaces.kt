package com.example.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface RoutingPreferencesRepository {
    val isForcePhoneMicEnabled: Flow<Boolean>
    suspend fun setForcePhoneMicEnabled(enabled: Boolean)
}

interface AudioDeviceMonitor {
    val deviceSnapshot: StateFlow<AudioDeviceSnapshot>
    fun startMonitoring()
    fun stopMonitoring()
    fun refreshNow()
}

interface ShizukuRoutingBackend {
    val status: StateFlow<ShizukuStatus>
    fun initialize()
    fun requestPermission()
    fun retryBind()
    suspend fun enforceBuiltInMic(output: AudioOutputDevice): RoutingApplyResult
    suspend fun restoreDefaults(): Boolean
    fun release()
}

interface StandardRoutingBackend {
    suspend fun enforceBuiltInMic(output: AudioOutputDevice, engineLabel: String): RoutingApplyResult
    suspend fun selectOutputDevice(output: AudioOutputDevice): Boolean = true
    suspend fun restoreDefaults(): Boolean
}

interface PermissionChecker {
    fun currentPermissions(): PermissionSnapshot
}

interface TileSyncNotifier {
    fun requestTileUpdate()
}

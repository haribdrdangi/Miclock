package com.example.di

import android.content.Context
import com.example.audio.AndroidAudioDeviceMonitor
import com.example.audio.AndroidPermissionChecker
import com.example.audio.StandardAudioRoutingBackend
import com.example.data.DataStoreRoutingRepository
import com.example.domain.AudioRoutingCoordinator
import com.example.service.AndroidTileSyncNotifier
import com.example.shizuku.ShizukuRoutingManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val repository = DataStoreRoutingRepository(appContext)
    val deviceMonitor = AndroidAudioDeviceMonitor(appContext)
    val shizukuBackend = ShizukuRoutingManager(appContext)
    val standardBackend = StandardAudioRoutingBackend(appContext)
    val permissionChecker = AndroidPermissionChecker(appContext)
    val tileSyncNotifier = AndroidTileSyncNotifier(appContext)

    val coordinator = AudioRoutingCoordinator(
        repository = repository,
        deviceMonitor = deviceMonitor,
        shizukuBackend = shizukuBackend,
        standardBackend = standardBackend,
        permissionChecker = permissionChecker,
        tileSyncNotifier = tileSyncNotifier,
        scope = appScope,
    )
}

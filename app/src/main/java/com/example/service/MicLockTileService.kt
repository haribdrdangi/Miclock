package com.example.service

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MicLockApplication
import com.example.domain.RoutingEngineMode
import com.example.domain.RoutingSnapshot
import com.example.domain.TileSyncNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

data class TilePresentation(
    val tileState: Int,
    val label: String,
    val subtitle: String,
)

object TileStateFormatter {
    fun format(snapshot: RoutingSnapshot): TilePresentation {
        if (!snapshot.isEnabled) {
            return TilePresentation(
                tileState = Tile.STATE_INACTIVE,
                label = "Phone Mic",
                subtitle = "Off",
            )
        }
        val engineName = when (snapshot.activeEngine) {
            RoutingEngineMode.SHIZUKU -> "Shizuku"
            RoutingEngineMode.STANDARD -> "Standard"
            RoutingEngineMode.IDLE -> "Standard"
        }
        val outputName = snapshot.effectiveOutput.name.ifBlank { "Speaker" }
        return TilePresentation(
            tileState = Tile.STATE_ACTIVE,
            label = "Phone Mic",
            subtitle = "$outputName · $engineName",
        )
    }
}

class AndroidTileSyncNotifier(
    private val context: Context,
) : TileSyncNotifier {
    override fun requestTileUpdate() {
        runCatching {
            TileService.requestListeningState(
                context,
                ComponentName(context, MicLockTileService::class.java),
            )
        }
    }
}

class MicLockTileService : TileService() {

    private var scope: CoroutineScope? = null
    private var collectJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        val coordinator = (application as? MicLockApplication)?.container?.coordinator ?: return
        val localScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = localScope
        collectJob = localScope.launch {
            coordinator.state.collect { snapshot ->
                applyPresentation(TileStateFormatter.format(snapshot))
            }
        }
    }

    override fun onStopListening() {
        collectJob?.cancel()
        collectJob = null
        scope?.cancel()
        scope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val coordinator = (application as? MicLockApplication)?.container?.coordinator ?: return
        coordinator.toggle()
    }

    private fun applyPresentation(presentation: TilePresentation) {
        val tile = qsTile ?: return
        tile.state = presentation.tileState
        tile.label = presentation.label
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = presentation.subtitle
        }
        tile.updateTile()
    }
}

package com.christophe.insomnia

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

class WakeTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val settings = SettingsStore.get(this)

        if (settings.enabled) {
            WakeManager.disable(this)
            updateTile()
            return
        }

        if (WakeManager.setupIssues(this, settings).isEmpty() && WakeManager.enable(this)) {
            updateTile()
            return
        }

        Toast.makeText(this, R.string.tile_setup_toast, Toast.LENGTH_SHORT).show()
        openSetupApp()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val settings = SettingsStore.get(this)
        tile.state = if (settings.enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile)
        tile.subtitle = if (settings.enabled) {
            getString(R.string.tile_subtitle_on, settings.intervalMinutes)
        } else {
            getString(R.string.tile_subtitle_off)
        }
        tile.updateTile()
    }

    private fun openSetupApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (isLocked) {
            unlockAndRun { startActivityAndCollapseCompat(intent) }
        } else {
            startActivityAndCollapseCompat(intent)
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun startActivityAndCollapseCompat(intent: Intent) {
        runCatching { startActivityAndCollapse(intent) }
            .onFailure { runCatching { startActivity(intent) } }
    }

    companion object {
        fun requestUpdate(context: Context) {
            runCatching {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, WakeTileService::class.java)
                )
            }
        }
    }
}

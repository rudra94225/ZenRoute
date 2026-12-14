package com.zenroute.router.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.zenroute.router.ZenRouteApp

class RouterTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val app = application as ZenRouteApp
        val wasRunning = app.proxyServer.isRunning
        if (wasRunning) {
            ProxyForegroundService.stop(this)
            syncTile(overrideRunning = false)
        } else {
            ProxyForegroundService.start(this)
            syncTile(overrideRunning = true)
        }
    }

    private fun syncTile(overrideRunning: Boolean? = null) {
        val tile = qsTile ?: return
        val app = application as ZenRouteApp
        val running = overrideRunning ?: app.proxyServer.isRunning
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val port = app.appPrefs.settings.value.port
            tile.subtitle = if (running) "Port $port" else "Off"
        }
        tile.updateTile()
    }
}

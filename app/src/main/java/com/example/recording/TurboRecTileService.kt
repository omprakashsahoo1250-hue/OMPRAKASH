package com.example.recording

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.R

/**
 * Quick Settings Tile so players can pull down the Realme UI notification shade
 * and start/stop BGMI screen recording without leaving the match.
 */
class TurboRecTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val session = RecordingStateHolder.state.value
        if (session.isCapturing) {
            ScreenCaptureService.stopCapture(this)
        } else {
            val consentIntent = Intent(this, ProjectionConsentActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pending = PendingIntent.getActivity(
                    this,
                    42,
                    consentIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                startActivityAndCollapse(pending)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(consentIntent)
            }
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val session = RecordingStateHolder.state.value
        tile.label = getString(R.string.tile_label)
        tile.state = if (session.isCapturing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (session.isCapturing) "Recording • Tap to stop" else "Ready"
        }
        tile.updateTile()
    }
}

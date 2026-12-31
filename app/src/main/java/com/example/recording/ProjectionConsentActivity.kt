package com.example.recording

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.example.TurboRecApp
import kotlinx.coroutines.runBlocking

/**
 * Translucent Activity that lets users grant MediaProjection consent directly from the
 * Realme-style floating control pill or Quick Settings Tile without pulling them out of BGMI.
 */
class ProjectionConsentActivity : ComponentActivity() {

    private val captureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data: Intent? = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ScreenCaptureService.startCapture(this, result.resultCode, data)
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        if (projectionManager == null) {
            finish()
            return
        }

        val optOutSingleApp = runCatching {
            val app = application as TurboRecApp
            runBlocking { app.container.settingsRepository.currentSettings().optOutSingleAppShare }
        }.getOrDefault(true)

        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && optOutSingleApp) {
            projectionManager.createScreenCaptureIntent(
                MediaProjectionConfig.createConfigForDefaultDisplay(),
            )
        } else {
            projectionManager.createScreenCaptureIntent()
        }
        captureLauncher.launch(intent)
    }
}

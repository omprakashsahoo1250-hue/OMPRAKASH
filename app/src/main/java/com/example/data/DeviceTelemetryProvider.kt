package com.example.data

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecList
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.view.Display
import kotlin.math.roundToInt

class DeviceTelemetryProvider(private val context: Context) {

    private val supportsHevc: Boolean by lazy {
        runCatching {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            codecList.codecInfos.any { info ->
                info.isEncoder && info.supportedTypes.any {
                    it.equals("video/hevc", ignoreCase = true)
                }
            }
        }.getOrDefault(false)
    }

    fun snapshot(): DeviceTelemetry {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val totalGb = memInfo.totalMem / (1024f * 1024f * 1024f)
        val availGb = memInfo.availMem / (1024f * 1024f * 1024f)
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val model = Build.MODEL.orEmpty().ifBlank { "Android Device" }
        val lowerCombined = "$manufacturer $model".lowercase()
        val isRealme = lowerCombined.contains("realme") || lowerCombined.contains("rmx")
        val isNarzo70Turbo = lowerCombined.contains("narzo 70 turbo") || lowerCombined.contains("rmx5003")

        val refreshHz = runCatching {
            val dm = context.getSystemService(DisplayManager::class.java)
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            display?.refreshRate?.roundToInt() ?: 60
        }.getOrDefault(60)

        val freeStorageGb = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            (stat.availableBytes / (1024f * 1024f * 1024f)).coerceAtLeast(0f)
        }.getOrDefault(0f)

        return DeviceTelemetry(
            deviceModel = model,
            manufacturer = manufacturer.replaceFirstChar { it.uppercase() },
            isRealmeDevice = isRealme,
            isNarzo70Turbo = isNarzo70Turbo,
            totalRamGb = totalGb,
            availableRamGb = availGb,
            isLowRam6GbTier = totalGb in 0.5f..6.8f,
            displayRefreshHz = refreshHz,
            supportsHevcEncoder = supportsHevc,
            supportsInternalAudio = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
            freeStorageGb = freeStorageGb,
        )
    }
}

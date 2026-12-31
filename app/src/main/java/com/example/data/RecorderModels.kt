package com.example.data

import android.net.Uri
import android.os.Build

enum class ResolutionPreset(
    val shortLabel: String,
    val detailLabel: String,
    val shortSide: Int,
    val longSide: Int,
) {
    SD_480P("480p", "854×480 • Ultra-Safe", 480, 1064),
    HD_720P("720p", "1600×720 • 6GB RAM", 720, 1600),
    FHD_1080P("1080p", "2400×1080 • Narzo Turbo", 1080, 2400),
}

enum class VideoCodec(
    val label: String,
    val mimeType: String,
    val badge: String,
) {
    H264("H.264 (AVC)", "video/avc", "LOW CPU"),
    H265("H.265 (HEVC)", "video/hevc", "SMALL FILE"),
}

enum class AudioSourceMode(
    val label: String,
    val shortLabel: String,
    val description: String,
    val supportsInternal: Boolean,
    val supportsMic: Boolean,
) {
    INTERNAL_AND_MIC(
        label = "Internal + Mic",
        shortLabel = "Game+Mic",
        description = "Mix BGMI footsteps with your voice comms",
        supportsInternal = true,
        supportsMic = true,
    ),
    INTERNAL_ONLY(
        label = "Internal Audio",
        shortLabel = "Game Only",
        description = "Pure crisp game audio, zero room noise",
        supportsInternal = true,
        supportsMic = false,
    ),
    MIC_ONLY(
        label = "Microphone",
        shortLabel = "Mic Only",
        description = "Commentary and voice only",
        supportsInternal = false,
        supportsMic = true,
    ),
    NONE(
        label = "Silent",
        shortLabel = "Muted",
        description = "Minimum CPU & RAM draw for clutch lobbies",
        supportsInternal = false,
        supportsMic = false,
    ),
}

enum class CountdownOption(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    THREE(3, "3s"),
    FIVE(5, "5s"),
    TEN(10, "10s"),
}

enum class EsportsProfile(
    val title: String,
    val subtitle: String,
    val tag: String,
    val resolution: ResolutionPreset?,
    val fps: Int?,
    val bitrateMbps: Int?,
    val codec: VideoCodec?,
    val audioMode: AudioSourceMode?,
    val countdown: CountdownOption?,
    val lowRamMode: Boolean?,
    val stealthPillAlpha: Float?,
) {
    NARZO_TURBO_90(
        title = "Narzo 70 Turbo",
        subtitle = "1080p • 90 FPS • 20 Mbps HEVC",
        tag = "TURBO",
        resolution = ResolutionPreset.FHD_1080P,
        fps = 90,
        bitrateMbps = 20,
        codec = VideoCodec.H265,
        audioMode = AudioSourceMode.INTERNAL_AND_MIC,
        countdown = CountdownOption.THREE,
        lowRamMode = true,
        stealthPillAlpha = 0.25f,
    ),
    RAM_SAVER_6GB(
        title = "6GB RAM Zero-Lag",
        subtitle = "720p • 60 FPS • 10 Mbps H.264",
        tag = "ULTRA-LITE",
        resolution = ResolutionPreset.HD_720P,
        fps = 60,
        bitrateMbps = 10,
        codec = VideoCodec.H264,
        audioMode = AudioSourceMode.INTERNAL_ONLY,
        countdown = CountdownOption.THREE,
        lowRamMode = true,
        stealthPillAlpha = 0.20f,
    ),
    BGMI_SCRIMS(
        title = "BGMI Competitive",
        subtitle = "1080p • 60 FPS • 16 Mbps Game+Mic",
        tag = "ESPORTS",
        resolution = ResolutionPreset.FHD_1080P,
        fps = 60,
        bitrateMbps = 16,
        codec = VideoCodec.H264,
        audioMode = AudioSourceMode.INTERNAL_AND_MIC,
        countdown = CountdownOption.THREE,
        lowRamMode = true,
        stealthPillAlpha = 0.28f,
    ),
    CUSTOM(
        title = "Custom Tuning",
        subtitle = "Your manual encoder settings",
        tag = "PRO",
        resolution = null,
        fps = null,
        bitrateMbps = null,
        codec = null,
        audioMode = null,
        countdown = null,
        lowRamMode = null,
        stealthPillAlpha = null,
    ),
}

enum class PillDoubleTapAction(val label: String) {
    PAUSE_RESUME("Pause / Resume"),
    BOOKMARK("Bookmark Highlight"),
    MUTE_MIC("Mute / Unmute Mic"),
    TOGGLE_GHOST("Toggle Stealth Fade"),
}

data class RecorderSettings(
    val profile: EsportsProfile = EsportsProfile.NARZO_TURBO_90,
    val resolution: ResolutionPreset = ResolutionPreset.FHD_1080P,
    val fps: Int = 90,
    val bitrateMbps: Int = 20,
    val codec: VideoCodec = VideoCodec.H265,
    val audioMode: AudioSourceMode = AudioSourceMode.INTERNAL_AND_MIC,
    val internalGain: Float = 1.0f,
    val micGain: Float = 1.15f,
    val countdown: CountdownOption = CountdownOption.THREE,
    val lowRamMode: Boolean = true,
    val stealthOnRecord: Boolean = true,
    val stealthAlpha: Float = 0.25f,
    val hidePillDuringRecord: Boolean = false,
    val floatingPillSizeDp: Int = 46,
    val shakeToRecord: Boolean = false,
    val shakeSensitivity: Float = 1.0f, // 0.6 (hard) .. 1.6 (light)
    val pillDoubleTapAction: PillDoubleTapAction = PillDoubleTapAction.PAUSE_RESUME,
    val swipeUpRecordLaunchesPill: Boolean = true,
    val vibrateFeedback: Boolean = true,
    val optOutSingleAppShare: Boolean = true,
) {
    /** Approximate megabytes per minute including ~128 kbps audio when enabled. */
    val estimatedMbPerMinute: Double
        get() {
            val audioMbps = if (audioMode == AudioSourceMode.NONE) 0.0 else 0.16
            val codecFactor = if (codec == VideoCodec.H265) 0.85 else 1.0
            return ((bitrateMbps * codecFactor) + audioMbps) * 60.0 / 8.0
        }

    val isInternalAudioSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
}

sealed interface RecordingPhase {
    data object Idle : RecordingPhase
    data class Countdown(val secondsRemaining: Int) : RecordingPhase
    data class Recording(
        val elapsedMs: Long = 0L,
        val bytesWritten: Long = 0L,
        val isMicMuted: Boolean = false,
        val audioLevel: Float = 0f,
        val bookmarksMs: List<Long> = emptyList(),
    ) : RecordingPhase
    data class Paused(
        val elapsedMs: Long = 0L,
        val bytesWritten: Long = 0L,
        val isMicMuted: Boolean = false,
        val bookmarksMs: List<Long> = emptyList(),
    ) : RecordingPhase
    data object Finalizing : RecordingPhase
    data class Error(val message: String) : RecordingPhase
}

data class RecordingSessionState(
    val phase: RecordingPhase = RecordingPhase.Idle,
    val isFloatingPillActive: Boolean = false,
    val isPillGhostMode: Boolean = false,
    val lastSavedUri: Uri? = null,
    val lastSavedName: String? = null,
    val lastSavedBookmarksMs: List<Long> = emptyList(),
    val statusBanner: String? = null,
) {
    val isCapturing: Boolean
        get() = phase is RecordingPhase.Recording || phase is RecordingPhase.Paused
}

data class RecordedClip(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateAddedSec: Long,
    val mimeType: String,
    val bookmarksMs: List<Long> = emptyList(),
    val isExternalImport: Boolean = false,
) {
    val isTrimmed: Boolean
        get() = displayName.contains("_trim", ignoreCase = true)

    val resolutionLabel: String
        get() = when {
            width <= 0 || height <= 0 -> "HD"
            minOf(width, height) >= 1000 -> "1080p"
            minOf(width, height) >= 700 -> "720p"
            else -> "480p"
        }

    val isPortrait: Boolean
        get() = height > width && width > 0
}

data class DeviceTelemetry(
    val deviceModel: String,
    val manufacturer: String,
    val isRealmeDevice: Boolean,
    val isNarzo70Turbo: Boolean,
    val totalRamGb: Float,
    val availableRamGb: Float,
    val isLowRam6GbTier: Boolean,
    val displayRefreshHz: Int,
    val supportsHevcEncoder: Boolean,
    val supportsInternalAudio: Boolean,
    val freeStorageGb: Float,
) {
    val ramUsedFraction: Float
        get() = if (totalRamGb <= 0f) 0f else ((totalRamGb - availableRamGb) / totalRamGb).coerceIn(0f, 1f)

    val hardwareBadge: String
        get() = when {
            isNarzo70Turbo -> "Narzo 70 Turbo"
            isRealmeDevice -> "Realme • $deviceModel"
            else -> deviceModel
        }
}

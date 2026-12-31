package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.TurboRecApp
import com.example.data.AudioSourceMode
import com.example.data.CountdownOption
import com.example.data.DeviceTelemetry
import com.example.data.EsportsProfile
import com.example.data.PillDoubleTapAction
import com.example.data.RecordedClip
import com.example.data.RecorderSettings
import com.example.data.RecordingSessionState
import com.example.data.ResolutionPreset
import com.example.data.VideoCodec
import com.example.editor.LosslessVideoTrimmer
import com.example.recording.RecordingStateHolder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TurboTab {
    RECORD,
    CLIPS,
    TUNING,
}

enum class ClipFilter(val label: String) {
    ALL("All"),
    BOOKMARKED("Bookmarked"),
    TRIMMED("Trimmed"),
}

data class EditorUiState(
    val clip: RecordedClip,
    val startMs: Long = 0L,
    val endMs: Long = clip.durationMs,
    val isTrimming: Boolean = false,
    val trimProgress: Float = 0f,
    val filmstripFrames: List<Bitmap> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val lastTrimmedClipUri: Uri? = null,
) {
    val trimmedDurationMs: Long
        get() = (endMs - startMs).coerceAtLeast(0L)

    val estimatedTrimmedBytes: Long
        get() {
            if (clip.durationMs <= 0L || clip.sizeBytes <= 0L) return 0L
            return (clip.sizeBytes.toDouble() * (trimmedDurationMs.toDouble() / clip.durationMs.toDouble())).toLong()
        }
}

data class TurboRecUiState(
    val activeTab: TurboTab = TurboTab.RECORD,
    val settings: RecorderSettings = RecorderSettings(),
    val session: RecordingSessionState = RecordingSessionState(),
    val telemetry: DeviceTelemetry? = null,
    val clips: List<RecordedClip> = emptyList(),
    val clipFilter: ClipFilter = ClipFilter.ALL,
    val isLoadingClips: Boolean = false,
    val editor: EditorUiState? = null,
    val snackMessage: String? = null,
) {
    val filteredClips: List<RecordedClip>
        get() = when (clipFilter) {
            ClipFilter.ALL -> clips
            ClipFilter.BOOKMARKED -> clips.filter { it.bookmarksMs.isNotEmpty() }
            ClipFilter.TRIMMED -> clips.filter { it.isTrimmed }
        }

    val totalClipsSizeBytes: Long
        get() = clips.sumOf { it.sizeBytes }
}

class TurboRecViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as TurboRecApp).container
    private val settingsRepo = container.settingsRepository
    private val clipRepo = container.clipRepository
    private val telemetryProvider = container.telemetryProvider

    private val _uiState = MutableStateFlow(TurboRecUiState())
    val uiState: StateFlow<TurboRecUiState> = _uiState.asStateFlow()

    private var bookmarksCache: Map<String, List<Long>> = emptyMap()

    init {
        viewModelScope.launch {
            combine(
                settingsRepo.settingsFlow,
                settingsRepo.bookmarksMapFlow,
                RecordingStateHolder.state,
            ) { settings, bookmarks, session ->
                Triple(settings, bookmarks, session)
            }.collectLatest { (settings, bookmarks, session) ->
                val prevSavedUri = _uiState.value.session.lastSavedUri
                bookmarksCache = bookmarks
                _uiState.update { state ->
                    state.copy(
                        settings = settings,
                        session = session,
                        snackMessage = session.statusBanner ?: state.snackMessage,
                    )
                }
                if (session.statusBanner != null) {
                    RecordingStateHolder.setStatusBanner(null)
                }
                if (session.lastSavedUri != null && session.lastSavedUri != prevSavedUri) {
                    refreshClips()
                }
            }
        }

        refreshTelemetryLoop()
        refreshClips()
    }

    private fun refreshTelemetryLoop() {
        viewModelScope.launch {
            while (true) {
                val snapshot = telemetryProvider.snapshot()
                _uiState.update { it.copy(telemetry = snapshot) }
                // Refresh gently to protect CPU & battery during gaming
                delay(5000L)
            }
        }
    }

    fun refreshTelemetryNow() {
        _uiState.update { it.copy(telemetry = telemetryProvider.snapshot()) }
    }

    fun selectTab(tab: TurboTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == TurboTab.CLIPS) {
            refreshClips()
        } else if (tab == TurboTab.RECORD || tab == TurboTab.TUNING) {
            refreshTelemetryNow()
        }
    }

    fun setClipFilter(filter: ClipFilter) {
        _uiState.update { it.copy(clipFilter = filter) }
    }

    fun refreshClips() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingClips = true) }
            val loaded = clipRepo.loadClips(bookmarksCache)
            _uiState.update { it.copy(clips = loaded, isLoadingClips = false) }
        }
    }

    fun loadThumbnail(uri: Uri, onReady: (Bitmap?) -> Unit) {
        viewModelScope.launch {
            onReady(clipRepo.loadCardThumbnail(uri))
        }
    }

    fun applyProfile(profile: EsportsProfile) {
        viewModelScope.launch {
            settingsRepo.applyProfile(profile)
            showMessage("${profile.title} profile active")
        }
    }

    fun setResolution(preset: ResolutionPreset) = updateCustom { it.copy(resolution = preset) }
    fun setFps(fps: Int) = updateCustom { it.copy(fps = fps) }
    fun setBitrate(mbps: Int) = updateCustom { it.copy(bitrateMbps = mbps.coerceIn(4, 40)) }
    fun setCodec(codec: VideoCodec) = updateCustom { it.copy(codec = codec) }
    fun setAudioMode(mode: AudioSourceMode) = updateCustom { it.copy(audioMode = mode) }
    fun setInternalGain(gain: Float) = updateCustom { it.copy(internalGain = gain) }
    fun setMicGain(gain: Float) = updateCustom { it.copy(micGain = gain) }
    fun setCountdown(option: CountdownOption) = updateSetting { it.copy(countdown = option) }
    fun setLowRamMode(enabled: Boolean) = updateSetting { it.copy(lowRamMode = enabled) }
    fun setStealthOnRecord(enabled: Boolean) = updateSetting { it.copy(stealthOnRecord = enabled) }
    fun setStealthAlpha(alpha: Float) = updateSetting { it.copy(stealthAlpha = alpha) }
    fun setHidePillDuringRecord(enabled: Boolean) = updateSetting { it.copy(hidePillDuringRecord = enabled) }
    fun setPillSizeDp(sizeDp: Int) = updateSetting { it.copy(floatingPillSizeDp = sizeDp) }
    fun setShakeToRecord(enabled: Boolean) = updateSetting { it.copy(shakeToRecord = enabled) }
    fun setShakeSensitivity(value: Float) = updateSetting { it.copy(shakeSensitivity = value) }
    fun setPillDoubleTapAction(action: PillDoubleTapAction) = updateSetting { it.copy(pillDoubleTapAction = action) }
    fun setSwipeUpLaunchesPill(enabled: Boolean) = updateSetting { it.copy(swipeUpRecordLaunchesPill = enabled) }
    fun setVibrateFeedback(enabled: Boolean) = updateSetting { it.copy(vibrateFeedback = enabled) }
    fun setOptOutSingleApp(enabled: Boolean) = updateSetting { it.copy(optOutSingleAppShare = enabled) }

    private fun updateCustom(transform: (RecorderSettings) -> RecorderSettings) {
        viewModelScope.launch {
            settingsRepo.updateSettings { current ->
                transform(current).copy(profile = EsportsProfile.CUSTOM)
            }
        }
    }

    private fun updateSetting(transform: (RecorderSettings) -> RecorderSettings) {
        viewModelScope.launch {
            settingsRepo.updateSettings(transform)
        }
    }

    fun openEditor(clip: RecordedClip) {
        _uiState.update {
            it.copy(
                editor = EditorUiState(
                    clip = clip,
                    startMs = 0L,
                    endMs = clip.durationMs,
                )
            )
        }
        viewModelScope.launch {
            val frames = clipRepo.loadFilmstripFrames(
                uri = clip.uri,
                durationMs = clip.durationMs,
                count = if (_uiState.value.settings.lowRamMode) 8 else 12,
                targetHeightPx = 96,
            )
            _uiState.update { state ->
                val ed = state.editor ?: return@update state
                if (ed.clip.uri != clip.uri) return@update state
                state.copy(editor = ed.copy(filmstripFrames = frames))
            }
        }
    }

    fun importAndEditVideo(uri: Uri) {
        viewModelScope.launch {
            val clip = clipRepo.inspectPickedVideo(uri)
            if (clip != null) {
                openEditor(clip)
            } else {
                showMessage("Could not read selected video")
            }
        }
    }

    fun closeEditor() {
        val currentFrames = _uiState.value.editor?.filmstripFrames.orEmpty()
        currentFrames.forEach { if (!it.isRecycled) it.recycle() }
        _uiState.update { it.copy(editor = null) }
    }

    fun updateTrimRange(startMs: Long, endMs: Long) {
        _uiState.update { state ->
            val ed = state.editor ?: return@update state
            val maxDur = ed.clip.durationMs.coerceAtLeast(300L)
            val s = startMs.coerceIn(0L, (maxDur - 300L).coerceAtLeast(0L))
            val e = endMs.coerceIn((s + 300L).coerceAtMost(maxDur), maxDur)
            state.copy(editor = ed.copy(startMs = s, endMs = e))
        }
    }

    fun applyQuickTrimTail(seconds: Int) {
        val ed = _uiState.value.editor ?: return
        val end = ed.clip.durationMs
        val start = (end - seconds * 1000L).coerceAtLeast(0L)
        updateTrimRange(start, end)
    }

    fun exportTrimmedClip() {
        val ed = _uiState.value.editor ?: return
        if (ed.isTrimming) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(editor = ed.copy(isTrimming = true, trimProgress = 0.05f, errorMessage = null, statusMessage = null))
            }
            val result = LosslessVideoTrimmer.trim(
                context = getApplication(),
                sourceUri = ed.clip.uri,
                sourceDisplayName = ed.clip.displayName,
                startMs = ed.startMs,
                endMs = ed.endMs,
                onProgress = { progress ->
                    _uiState.update { state ->
                        val curr = state.editor ?: return@update state
                        state.copy(editor = curr.copy(trimProgress = progress))
                    }
                },
            )
            result.onSuccess { trimmed ->
                // Shift any bookmarks that fell inside the trimmed range
                val shiftedBookmarks = ed.clip.bookmarksMs
                    .filter { it in ed.startMs..ed.endMs }
                    .map { (it - ed.startMs).coerceAtLeast(0L) }
                if (shiftedBookmarks.isNotEmpty()) {
                    settingsRepo.saveBookmarksForClip(trimmed.displayName, shiftedBookmarks)
                }
                _uiState.update { state ->
                    val curr = state.editor ?: return@update state
                    state.copy(
                        editor = curr.copy(
                            isTrimming = false,
                            trimProgress = 1f,
                            statusMessage = "Saved ${trimmed.displayName}",
                            lastTrimmedClipUri = trimmed.uri,
                        ),
                        snackMessage = "Trimmed copy saved to Movies/TurboRec",
                    )
                }
                refreshClips()
            }.onFailure { err ->
                _uiState.update { state ->
                    val curr = state.editor ?: return@update state
                    state.copy(
                        editor = curr.copy(
                            isTrimming = false,
                            trimProgress = 0f,
                            errorMessage = err.message ?: "Trim failed",
                        )
                    )
                }
            }
        }
    }

    fun renameClip(clip: RecordedClip, newName: String) {
        viewModelScope.launch {
            val ok = clipRepo.renameClip(clip, newName)
            if (ok) {
                showMessage("Clip renamed")
                refreshClips()
                if (_uiState.value.editor?.clip?.id == clip.id) {
                    val sanitized = newName.trim().removeSuffix(".mp4") + ".mp4"
                    _uiState.update { state ->
                        val ed = state.editor ?: return@update state
                        state.copy(editor = ed.copy(clip = ed.clip.copy(displayName = sanitized)))
                    }
                }
            } else {
                showMessage("Could not rename clip")
            }
        }
    }

    fun deleteClip(clip: RecordedClip) {
        viewModelScope.launch {
            val ok = clipRepo.deleteClip(clip)
            if (ok) {
                settingsRepo.removeBookmarksForClip(clip.displayName)
                if (_uiState.value.editor?.clip?.id == clip.id) closeEditor()
                showMessage("Clip deleted")
                refreshClips()
            } else {
                showMessage("Unable to delete this clip")
            }
        }
    }

    fun buildShareIntent(clip: RecordedClip) = clipRepo.buildShareIntent(clip)

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackMessage = message) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(snackMessage = null) }
    }

    fun clearError() {
        RecordingStateHolder.clearError()
    }
}

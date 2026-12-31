package com.example.recording

import android.net.Uri
import com.example.data.RecordingPhase
import com.example.data.RecordingSessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-wide reactive bridge shared across ScreenCaptureService, FloatingControlController,
 * Quick Settings Tile, and MainActivity UI with minimal memory overhead.
 */
object RecordingStateHolder {
    private val _state = MutableStateFlow(RecordingSessionState())
    val state: StateFlow<RecordingSessionState> = _state.asStateFlow()

    fun updatePhase(phase: RecordingPhase) {
        _state.update { it.copy(phase = phase) }
    }

    fun setFloatingPillActive(active: Boolean) {
        _state.update {
            it.copy(
                isFloatingPillActive = active,
                isPillGhostMode = if (!active) false else it.isPillGhostMode,
            )
        }
    }

    fun toggleGhostMode() {
        _state.update { it.copy(isPillGhostMode = !it.isPillGhostMode) }
    }

    fun setGhostMode(enabled: Boolean) {
        _state.update { it.copy(isPillGhostMode = enabled) }
    }

    fun onClipSaved(uri: Uri, displayName: String, bookmarksMs: List<Long>) {
        _state.update {
            it.copy(
                phase = RecordingPhase.Idle,
                lastSavedUri = uri,
                lastSavedName = displayName,
                lastSavedBookmarksMs = bookmarksMs,
                statusBanner = "Saved $displayName",
            )
        }
    }

    fun setStatusBanner(message: String?) {
        _state.update { it.copy(statusBanner = message) }
    }

    fun clearError() {
        _state.update {
            if (it.phase is RecordingPhase.Error) it.copy(phase = RecordingPhase.Idle) else it
        }
    }
}

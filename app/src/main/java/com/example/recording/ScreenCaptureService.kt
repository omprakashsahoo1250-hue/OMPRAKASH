package com.example.recording

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.TurboRecApp
import com.example.data.PillDoubleTapAction
import com.example.data.RecorderSettings
import com.example.data.RecordingPhase
import com.example.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ScreenCaptureService : Service() {

    companion object {
        const val CHANNEL_ID = "turborec_capture_channel"
        const val NOTIF_ID = 7070

        const val ACTION_SHOW_PILL = "com.example.turborec.SHOW_PILL"
        const val ACTION_HIDE_PILL = "com.example.turborec.HIDE_PILL"
        const val ACTION_START_CAPTURE = "com.example.turborec.START_CAPTURE"
        const val ACTION_STOP_CAPTURE = "com.example.turborec.STOP_CAPTURE"
        const val ACTION_TOGGLE_PAUSE = "com.example.turborec.TOGGLE_PAUSE"
        const val ACTION_TOGGLE_MIC = "com.example.turborec.TOGGLE_MIC"
        const val ACTION_BOOKMARK = "com.example.turborec.BOOKMARK"

        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"

        fun showFloatingPill(context: Context) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_SHOW_PILL
            }
            runCatching { context.startService(intent) }
        }

        fun hideFloatingPill(context: Context) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_HIDE_PILL
            }
            runCatching { context.startService(intent) }
        }

        fun startCapture(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_START_CAPTURE
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopCapture(context: Context) {
            context.startService(Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_STOP_CAPTURE
            })
        }

        fun togglePause(context: Context) {
            context.startService(Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            })
        }

        fun toggleMic(context: Context) {
            context.startService(Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_TOGGLE_MIC
            })
        }

        fun addBookmark(context: Context) {
            context.startService(Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_BOOKMARK
            })
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var captureEngine: ScreenCaptureEngine? = null
    private var floatingController: FloatingControlController? = null
    private var shakeDetector: ShakeGestureDetector? = null
    private var countdownJob: Job? = null
    private var isForegroundActive = false
    private var isMicMuted = false
    private var isPaused = false
    private var currentSettings = RecorderSettings()
    private var lastNotificationSec = -1L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        val app = application as TurboRecApp
        floatingController = FloatingControlController(
            context = this,
            onStartOrStop = { handlePillRecordOrStop() },
            onPauseOrResume = { handleTogglePause() },
            onToggleMic = { handleToggleMic() },
            onBookmark = { handleBookmark() },
            onOpenApp = { openMainApp() },
            onDoubleTap = { handleDoubleTapShortcut() },
            onDismiss = { handleHidePill() },
        )

        shakeDetector = ShakeGestureDetector(this) {
            if (currentSettings.shakeToRecord) {
                hapticTick()
                handlePillRecordOrStop()
            }
        }

        scope.launch {
            app.container.settingsRepository.settingsFlow.collectLatest { settings ->
                currentSettings = settings
                shakeDetector?.setSensitivity(settings.shakeSensitivity)
                if (settings.shakeToRecord && (RecordingStateHolder.state.value.isFloatingPillActive || captureEngine != null)) {
                    shakeDetector?.start()
                } else {
                    shakeDetector?.stop()
                }
                floatingController?.render(RecordingStateHolder.state.value, settings)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SHOW_PILL -> {
                if (floatingController?.canDrawOverlays() == true) {
                    floatingController?.show(currentSettings, RecordingStateHolder.state.value)
                    RecordingStateHolder.setFloatingPillActive(true)
                    if (currentSettings.shakeToRecord) shakeDetector?.start()
                }
            }
            ACTION_HIDE_PILL -> {
                handleHidePill()
            }
            ACTION_START_CAPTURE -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode == Activity.RESULT_OK && data != null) {
                    beginForegroundCapture(resultCode, data)
                }
            }
            ACTION_STOP_CAPTURE -> {
                handleStopCapture()
            }
            ACTION_TOGGLE_PAUSE -> {
                handleTogglePause()
            }
            ACTION_TOGGLE_MIC -> {
                handleToggleMic()
            }
            ACTION_BOOKMARK -> {
                handleBookmark()
            }
        }
        return START_NOT_STICKY
    }

    private fun beginForegroundCapture(resultCode: Int, data: Intent) {
        if (captureEngine != null) return

        // Android 14+ mandates starting the mediaProjection foreground service BEFORE getMediaProjection()
        val initialNotif = buildNotification(isPaused = false, elapsedMs = 0L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIF_ID, initialNotif)
        }
        isForegroundActive = true

        if (floatingController?.canDrawOverlays() == true && !RecordingStateHolder.state.value.isFloatingPillActive) {
            floatingController?.show(currentSettings, RecordingStateHolder.state.value)
            RecordingStateHolder.setFloatingPillActive(true)
        }

        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        val projection = runCatching {
            projectionManager?.getMediaProjection(resultCode, data)
        }.getOrNull()

        if (projection == null) {
            RecordingStateHolder.updatePhase(RecordingPhase.Error("Screen capture permission expired. Please retry."))
            stopForegroundCompat()
            return
        }

        countdownJob?.cancel()
        countdownJob = scope.launch {
            val countdownSec = currentSettings.countdown.seconds
            if (countdownSec > 0) {
                for (sec in countdownSec downTo 1) {
                    val phase = RecordingPhase.Countdown(sec)
                    RecordingStateHolder.updatePhase(phase)
                    floatingController?.showCountdownNumber(sec)
                    floatingController?.render(RecordingStateHolder.state.value, currentSettings)
                    delay(1000L)
                }
                floatingController?.hideCountdown()
            }

            isPaused = false
            isMicMuted = false
            lastNotificationSec = -1L
            hapticTick()

            val engine = ScreenCaptureEngine(
                context = this@ScreenCaptureService,
                mediaProjection = projection,
                settings = currentSettings,
                onProgress = { elapsedMs, bytesWritten, audioLevel ->
                    val phase = if (isPaused) {
                        RecordingPhase.Paused(
                            elapsedMs = elapsedMs,
                            bytesWritten = bytesWritten,
                            isMicMuted = isMicMuted,
                            bookmarksMs = captureEngine?.currentBookmarks().orEmpty(),
                        )
                    } else {
                        RecordingPhase.Recording(
                            elapsedMs = elapsedMs,
                            bytesWritten = bytesWritten,
                            isMicMuted = isMicMuted,
                            audioLevel = audioLevel,
                            bookmarksMs = captureEngine?.currentBookmarks().orEmpty(),
                        )
                    }
                    RecordingStateHolder.updatePhase(phase)
                    floatingController?.render(RecordingStateHolder.state.value, currentSettings)
                    val sec = elapsedMs / 1000L
                    if (sec != lastNotificationSec) {
                        lastNotificationSec = sec
                        updateNotification(isPaused, elapsedMs)
                    }
                },
                onFinished = { completed ->
                    captureEngine = null
                    isPaused = false
                    hapticTick()
                    if (completed != null) {
                        scope.launch {
                            val app = application as TurboRecApp
                            app.container.settingsRepository.saveBookmarksForClip(
                                completed.displayName,
                                completed.bookmarksMs,
                            )
                        }
                        RecordingStateHolder.onClipSaved(
                            uri = completed.uri,
                            displayName = completed.displayName,
                            bookmarksMs = completed.bookmarksMs,
                        )
                    } else {
                        RecordingStateHolder.updatePhase(RecordingPhase.Idle)
                    }
                    floatingController?.render(RecordingStateHolder.state.value, currentSettings)
                    stopForegroundCompat()
                    if (!RecordingStateHolder.state.value.isFloatingPillActive) {
                        stopSelf()
                    }
                },
                onError = { message ->
                    captureEngine = null
                    floatingController?.hideCountdown()
                    RecordingStateHolder.updatePhase(RecordingPhase.Error(message))
                    floatingController?.render(RecordingStateHolder.state.value, currentSettings)
                    stopForegroundCompat()
                },
            )
            captureEngine = engine
            RecordingStateHolder.updatePhase(RecordingPhase.Recording())
            floatingController?.render(RecordingStateHolder.state.value, currentSettings)
            if (currentSettings.shakeToRecord) shakeDetector?.start()
            engine.start()
        }
    }

    private fun handleStopCapture() {
        countdownJob?.cancel()
        floatingController?.hideCountdown()
        val engine = captureEngine
        if (engine != null) {
            RecordingStateHolder.updatePhase(RecordingPhase.Finalizing)
            floatingController?.render(RecordingStateHolder.state.value, currentSettings)
            engine.stopAsync()
        } else {
            RecordingStateHolder.updatePhase(RecordingPhase.Idle)
            stopForegroundCompat()
        }
    }

    private fun handleTogglePause() {
        val engine = captureEngine ?: return
        isPaused = !isPaused
        engine.setPaused(isPaused)
        hapticTick()
        val elapsed = engine.currentElapsedMs()
        updateNotification(isPaused, elapsed)
        RecordingStateHolder.updatePhase(
            if (isPaused) {
                RecordingPhase.Paused(
                    elapsedMs = elapsed,
                    isMicMuted = isMicMuted,
                    bookmarksMs = engine.currentBookmarks(),
                )
            } else {
                RecordingPhase.Recording(
                    elapsedMs = elapsed,
                    isMicMuted = isMicMuted,
                    bookmarksMs = engine.currentBookmarks(),
                )
            }
        )
        floatingController?.render(RecordingStateHolder.state.value, currentSettings)
    }

    private fun handleToggleMic() {
        val engine = captureEngine ?: return
        isMicMuted = !isMicMuted
        engine.setMicMuted(isMicMuted)
        hapticTick()
        floatingController?.render(RecordingStateHolder.state.value, currentSettings)
    }

    private fun handleBookmark() {
        val engine = captureEngine ?: return
        val markMs = engine.addBookmark()
        hapticTick()
        RecordingStateHolder.setStatusBanner("Highlight marked at ${Formatters.duration(markMs)}")
        floatingController?.render(RecordingStateHolder.state.value, currentSettings)
    }

    private fun handleDoubleTapShortcut() {
        when (currentSettings.pillDoubleTapAction) {
            PillDoubleTapAction.PAUSE_RESUME -> if (captureEngine != null) handleTogglePause() else handlePillRecordOrStop()
            PillDoubleTapAction.BOOKMARK -> if (captureEngine != null) handleBookmark()
            PillDoubleTapAction.MUTE_MIC -> if (captureEngine != null) handleToggleMic()
            PillDoubleTapAction.TOGGLE_GHOST -> {
                RecordingStateHolder.toggleGhostMode()
                floatingController?.render(RecordingStateHolder.state.value, currentSettings)
            }
        }
    }

    private fun handlePillRecordOrStop() {
        if (captureEngine != null || countdownJob?.isActive == true) {
            handleStopCapture()
        } else {
            val intent = Intent(this, ProjectionConsentActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(intent)
        }
    }

    private fun handleHidePill() {
        floatingController?.hide()
        RecordingStateHolder.setFloatingPillActive(false)
        if (captureEngine == null) {
            shakeDetector?.stop()
            stopSelf()
        }
    }

    private fun openMainApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    private fun updateNotification(paused: Boolean, elapsedMs: Long) {
        if (!isForegroundActive) return
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIF_ID, buildNotification(paused, elapsedMs))
    }

    private fun buildNotification(isPaused: Boolean, elapsedMs: Long): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val pauseIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_TOGGLE_PAUSE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val markIntent = PendingIntent.getService(
            this,
            12,
            Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_BOOKMARK },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val stopIntent = PendingIntent.getService(
            this,
            13,
            Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_STOP_CAPTURE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val title = if (isPaused) {
            getString(R.string.notif_paused_title)
        } else {
            getString(R.string.notif_recording_title)
        }
        val text = "${Formatters.duration(elapsedMs)} • ${currentSettings.resolution.shortLabel} • ${currentSettings.audioMode.shortLabel}"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_record)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(
                if (isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                getString(if (isPaused) R.string.action_resume else R.string.action_pause),
                pauseIntent,
            )
            .addAction(android.R.drawable.btn_star_big_on, getString(R.string.action_bookmark), markIntent)
            .addAction(android.R.drawable.ic_delete, getString(R.string.action_stop), stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun stopForegroundCompat() {
        if (!isForegroundActive) return
        isForegroundActive = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun hapticTick() {
        if (!currentSettings.vibrateFeedback) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(28L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(28L)
            }
        }
    }

    override fun onDestroy() {
        countdownJob?.cancel()
        shakeDetector?.stop()
        floatingController?.hide()
        RecordingStateHolder.setFloatingPillActive(false)
        captureEngine?.stopAsync()
        scope.cancel()
        super.onDestroy()
    }
}

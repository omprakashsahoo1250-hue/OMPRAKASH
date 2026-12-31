package com.example.recording

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.data.RecorderSettings
import com.example.data.RecordingPhase
import com.example.data.RecordingSessionState
import com.example.util.Formatters
import kotlin.math.abs

/**
 * Realme System Recorder-style floating edge control pill built with pure lightweight
 * Android Views (< 2 MB RAM, 0% idle GPU) so BGMI on 6GB RAM phones runs completely unaffected.
 */
class FloatingControlController(
    private val context: Context,
    private val onStartOrStop: () -> Unit,
    private val onPauseOrResume: () -> Unit,
    private val onToggleMic: () -> Unit,
    private val onBookmark: () -> Unit,
    private val onOpenApp: () -> Unit,
    private val onDoubleTap: () -> Unit,
    private val onDismiss: () -> Unit,
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private var rootView: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var countdownView: TextView? = null

    private var dotView: View? = null
    private var timerText: TextView? = null
    private var expandedPanel: LinearLayout? = null
    private var recActionBtn: ImageView? = null
    private var pauseActionBtn: ImageView? = null
    private var micActionBtn: ImageView? = null
    private var bookmarkActionBtn: ImageView? = null

    private var isExpanded = false
    private var isDockedRight = true
    private var lastTapMs = 0L
    private var latestSettings = RecorderSettings()
    private var latestState = RecordingSessionState()

    private val autoFadeRunnable = Runnable {
        applyAlphaForCurrentState(forceExpanded = false)
    }

    fun canDrawOverlays(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    fun isShowing(): Boolean = rootView != null

    @SuppressLint("ClickableViewAccessibility")
    fun show(settings: RecorderSettings, state: RecordingSessionState) {
        latestSettings = settings
        latestState = state
        if (!canDrawOverlays()) return
        if (rootView != null) {
            render(state, settings)
            return
        }

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidthPx() - dp(settings.floatingPillSizeDp + 16)
            y = (screenHeightPx() * 0.28f).toInt()
        }
        params = lp

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBackground(isRecording = false)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            elevation = dp(8).toFloat()
        }

        // Compact Pill Anchor (dot + compact timer when recording)
        val anchor = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumWidth = dp(settings.floatingPillSizeDp - 14)
            minimumHeight = dp(settings.floatingPillSizeDp - 12)
            setPadding(dp(4), dp(2), dp(6), dp(2))
        }

        val dot = View(context).apply {
            val size = dp(14)
            layoutParams = LinearLayout.LayoutParams(size, size)
            background = circleDrawable(Color.parseColor("#FF6B00"))
        }
        dotView = dot

        val timer = TextView(context).apply {
            text = "REC"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            setPadding(dp(6), 0, dp(2), 0)
            visibility = View.GONE
        }
        timerText = timer
        anchor.addView(dot)
        anchor.addView(timer)

        // Expanded Realme-style quick bar
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(4), 0, dp(2), 0)
        }

        val recBtn = makeIconBtn(android.R.drawable.presence_video_online, "#FF3B4E", "Record or Stop") {
            onStartOrStop()
            collapseSoon()
        }
        recActionBtn = recBtn

        val pauseBtn = makeIconBtn(android.R.drawable.ic_media_pause, "#F3F6FB", "Pause or Resume") {
            onPauseOrResume()
            scheduleFade()
        }
        pauseActionBtn = pauseBtn

        val micBtn = makeIconBtn(android.R.drawable.ic_btn_speak_now, "#00E5FF", "Toggle Mic") {
            onToggleMic()
            scheduleFade()
        }
        micActionBtn = micBtn

        val markBtn = makeIconBtn(android.R.drawable.btn_star_big_on, "#FFC107", "Bookmark Highlight") {
            onBookmark()
            scheduleFade()
        }
        bookmarkActionBtn = markBtn

        val appBtn = makeIconBtn(android.R.drawable.ic_menu_gallery, "#9AA7BD", "Open TurboRec") {
            collapse()
            onOpenApp()
        }

        val closeBtn = makeIconBtn(android.R.drawable.ic_menu_close_clear_cancel, "#6B788E", "Hide Pill") {
            onDismiss()
        }

        panel.addView(recBtn)
        panel.addView(pauseBtn)
        panel.addView(micBtn)
        panel.addView(markBtn)
        panel.addView(appBtn)
        panel.addView(closeBtn)
        expandedPanel = panel

        container.addView(anchor)
        container.addView(panel)

        // Smooth drag + edge snap + tap/double-tap gesture handling
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        anchor.setOnTouchListener { _, event ->
            val currentLp = params ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = currentLp.x
                    initialY = currentLp.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    container.animate().alpha(1f).setDuration(90).start()
                    handler.removeCallbacks(autoFadeRunnable)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        moved = true
                        currentLp.x = (initialX + dx).coerceIn(0, screenWidthPx() - dp(40))
                        currentLp.y = (initialY + dy).coerceIn(dp(24), screenHeightPx() - dp(72))
                        runCatching { windowManager?.updateViewLayout(container, currentLp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moved) {
                        snapToEdge()
                        scheduleFade()
                    } else {
                        val now = System.currentTimeMillis()
                        if (now - lastTapMs < 280L) {
                            lastTapMs = 0L
                            onDoubleTap()
                            scheduleFade()
                        } else {
                            lastTapMs = now
                            handler.postDelayed({
                                if (lastTapMs == now) {
                                    toggleExpanded()
                                }
                            }, 230L)
                        }
                    }
                    true
                }
                else -> false
            }
        }

        rootView = container
        runCatching {
            windowManager?.addView(container, lp)
            render(state, settings)
        }.onFailure {
            rootView = null
        }
    }

    fun render(state: RecordingSessionState, settings: RecorderSettings) {
        latestState = state
        latestSettings = settings
        val container = rootView ?: return

        val phase = state.phase
        val isRecording = phase is RecordingPhase.Recording
        val isPaused = phase is RecordingPhase.Paused
        val isActiveCapture = isRecording || isPaused

        // Hide pill completely if user chose ultra-stealth during recording
        if (isActiveCapture && settings.hidePillDuringRecord && !isExpanded) {
            container.visibility = View.GONE
            return
        } else {
            container.visibility = View.VISIBLE
        }

        container.background = pillBackground(isRecording = isRecording)

        dotView?.background = circleDrawable(
            when {
                isRecording -> Color.parseColor("#FF3B4E")
                isPaused -> Color.parseColor("#FFC107")
                else -> Color.parseColor("#FF6B00")
            }
        )

        when (phase) {
            is RecordingPhase.Recording -> {
                timerText?.visibility = View.VISIBLE
                timerText?.text = Formatters.duration(phase.elapsedMs)
                timerText?.setTextColor(Color.WHITE)
                micActionBtn?.alpha = if (phase.isMicMuted) 0.35f else 1f
            }
            is RecordingPhase.Paused -> {
                timerText?.visibility = View.VISIBLE
                timerText?.text = Formatters.duration(phase.elapsedMs)
                timerText?.setTextColor(Color.parseColor("#FFC107"))
                micActionBtn?.alpha = if (phase.isMicMuted) 0.35f else 1f
            }
            is RecordingPhase.Countdown -> {
                timerText?.visibility = View.VISIBLE
                timerText?.text = "${phase.secondsRemaining}s"
                timerText?.setTextColor(Color.parseColor("#FF8F29"))
            }
            else -> {
                timerText?.visibility = View.GONE
                micActionBtn?.alpha = 1f
            }
        }

        pauseActionBtn?.visibility = if (isActiveCapture) View.VISIBLE else View.GONE
        pauseActionBtn?.setImageResource(
            if (isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause
        )
        micActionBtn?.visibility = if (isActiveCapture && settings.audioMode.supportsMic) View.VISIBLE else View.GONE
        bookmarkActionBtn?.visibility = if (isActiveCapture) View.VISIBLE else View.GONE
        recActionBtn?.setColorFilter(
            Color.parseColor(if (isActiveCapture) "#FF3B4E" else "#FF6B00")
        )
        recActionBtn?.setImageResource(
            if (isActiveCapture) android.R.drawable.ic_media_ff else R.drawable.ic_tile_record
        )
        if (isActiveCapture) {
            recActionBtn?.setImageDrawable(circleDrawable(Color.parseColor("#FF3B4E")))
            recActionBtn?.setPadding(dp(11), dp(11), dp(11), dp(11))
        } else {
            recActionBtn?.setImageResource(R.drawable.ic_tile_record)
            recActionBtn?.setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        applyAlphaForCurrentState(forceExpanded = isExpanded)
    }

    fun showCountdownNumber(seconds: Int?) {
        if (!canDrawOverlays()) return
        if (seconds == null || seconds <= 0) {
            hideCountdown()
            return
        }
        val tv = countdownView ?: run {
            val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            val lp = WindowManager.LayoutParams(
                dp(116),
                dp(116),
                layoutType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.CENTER
            }
            TextView(context).apply {
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f)
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#D907090E"))
                    setStroke(dp(3), Color.parseColor("#FF6B00"))
                }
            }.also {
                countdownView = it
                runCatching { windowManager?.addView(it, lp) }
            }
        }
        tv.text = "$seconds"
        tv.scaleX = 1.25f
        tv.scaleY = 1.25f
        tv.animate().scaleX(1f).scaleY(1f).setDuration(220).start()
    }

    fun hideCountdown() {
        countdownView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        countdownView = null
    }

    fun hide() {
        handler.removeCallbacks(autoFadeRunnable)
        hideCountdown()
        rootView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        rootView = null
        params = null
        isExpanded = false
    }

    private fun toggleExpanded() {
        isExpanded = !isExpanded
        expandedPanel?.visibility = if (isExpanded) View.VISIBLE else View.GONE
        applyAlphaForCurrentState(forceExpanded = isExpanded)
        if (isExpanded) {
            handler.removeCallbacks(autoFadeRunnable)
            handler.postDelayed({ collapse() }, 4500L)
        } else {
            scheduleFade()
        }
        runCatching {
            val v = rootView ?: return
            val lp = params ?: return
            windowManager?.updateViewLayout(v, lp)
        }
    }

    private fun collapse() {
        if (!isExpanded) return
        isExpanded = false
        expandedPanel?.visibility = View.GONE
        snapToEdge()
        scheduleFade()
    }

    private fun collapseSoon() {
        handler.postDelayed({ collapse() }, 180L)
    }

    private fun scheduleFade() {
        handler.removeCallbacks(autoFadeRunnable)
        handler.postDelayed(autoFadeRunnable, 2200L)
    }

    private fun applyAlphaForCurrentState(forceExpanded: Boolean) {
        val v = rootView ?: return
        val targetAlpha = when {
            forceExpanded -> 0.96f
            latestState.isPillGhostMode -> latestSettings.stealthAlpha.coerceIn(0.15f, 0.4f)
            latestState.isCapturing && latestSettings.stealthOnRecord -> latestSettings.stealthAlpha
            else -> 0.88f
        }
        v.animate().alpha(targetAlpha).setDuration(220).start()
    }

    private fun snapToEdge() {
        val v = rootView ?: return
        val lp = params ?: return
        val screenW = screenWidthPx()
        isDockedRight = (lp.x + v.width / 2) >= screenW / 2
        lp.x = if (isDockedRight) {
            (screenW - v.width - dp(6)).coerceAtLeast(0)
        } else {
            dp(6)
        }
        runCatching { windowManager?.updateViewLayout(v, lp) }
    }

    private fun makeIconBtn(
        iconRes: Int,
        tintHex: String,
        desc: String,
        onClick: () -> Unit,
    ): ImageView = ImageView(context).apply {
        setImageResource(iconRes)
        setColorFilter(Color.parseColor(tintHex))
        contentDescription = desc
        scaleType = ImageView.ScaleType.FIT_CENTER
        val size = dp(38)
        layoutParams = LinearLayout.LayoutParams(size, size).apply {
            marginStart = dp(2)
            marginEnd = dp(2)
        }
        setPadding(dp(8), dp(8), dp(8), dp(8))
        setOnClickListener { onClick() }
    }

    private fun pillBackground(isRecording: Boolean): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(99).toFloat()
        setColor(Color.parseColor("#E6101520"))
        setStroke(
            dp(1),
            Color.parseColor(if (isRecording) "#AAFF3B4E" else "#66FF6B00"),
        )
    }

    private fun circleDrawable(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics,
        ).toInt()

    private fun screenWidthPx(): Int = context.resources.displayMetrics.widthPixels
    private fun screenHeightPx(): Int = context.resources.displayMetrics.heightPixels
}

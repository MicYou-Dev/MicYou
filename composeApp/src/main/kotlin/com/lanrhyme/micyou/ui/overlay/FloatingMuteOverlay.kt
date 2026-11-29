/*
 * MicYou — Turns your Android device into a high-quality PC microphone.
 * Copyright (C) 2026 LanRhyme <https://github.com/MicYou-Dev/MicYou>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version, with the MicYou Plugin Exception.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 */

package com.lanrhyme.micyou.ui.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings as AndroidSettings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Toast
import com.lanrhyme.micyou.R
import com.lanrhyme.micyou.audio.AudioEngine
import com.lanrhyme.micyou.util.ContextHelper
import com.lanrhyme.micyou.util.Logger
import com.lanrhyme.micyou.viewmodel.StreamState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Draggable mute button that lives in an overlay window, so the phone can be
 * muted while another app is in the foreground.
 *
 * The window is only shown while streaming, when the setting is on, when the
 * overlay permission is granted, and when the app itself is in the background.
 * The service owns no lifecycle of its own: [sync] is called from the service,
 * the activity lifecycle and the settings switch, and everything is re-checked
 * from scratch, so a denied or revoked permission just hides the button.
 */
object FloatingMuteOverlay {

    private const val PREFS_NAME = "android_mic_prefs"
    private const val KEY_ENABLED = "floating_mute_button"
    private const val KEY_X = "floating_mute_x"
    private const val KEY_Y = "floating_mute_y"

    private const val BUTTON_SIZE_DP = 56
    private const val EDGE_MARGIN_DP = 8

    /** Width of the sliver that stays on screen while the button is tucked in. */
    private const val COLLAPSED_SLIVER_DP = 16

    /** How close to the left/right edge a drop must be to dock and retract. */
    private const val EDGE_DOCK_THRESHOLD_DP = 16

    /** Time the button spends sliding into or out of the screen edge. */
    private const val SLIDE_DURATION_MS = 220L

    /** How long the button stays fully visible after it first appears. */
    private const val SHOW_TUCK_DELAY_MS = 1500L

    /** How long a tapped sliver stays out before it retracts again. */
    private const val PEEK_HOLD_MS = 5000L

    /** Let the configuration settle before re-reading display metrics. */
    private const val DISPLAY_CHANGE_SETTLE_MS = 120L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** False until the activity reports that it is visible again. */
    private var appVisible = false
    private var anchorView: FloatingMuteView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var windowManager: WindowManager? = null
    private var stateJob: Job? = null

    /** Logical (fully visible) x position, persisted across sessions. */
    private var expandedX = 0

    /** -1 when docked to the left edge, 1 to the right edge, 0 when free. */
    private var dockSide = 0
    private var tucked = false
    private var slideAnimator: ValueAnimator? = null
    private var tuckRunnable: Runnable? = null

    /** True after a tap pulled the sliver out; the next tap may mute. */
    private var peekHold = false

    private var displayManager: DisplayManager? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private var lastWidthPx = 0
    private var lastHeightPx = 0

    private val remapRunnable = Runnable { remapForDisplayChange() }

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun canDrawOverlays(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || AndroidSettings.canDrawOverlays(context)

    /**
     * Intent for the system page where the user grants "display over other
     * apps", or null where the permission is granted at install time. The
     * settings UI must launch it through an activity-result launcher so it
     * learns whether the switch was flipped.
     */
    fun overlayPermissionIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
        return Intent(
            AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun requestPermission(context: Context) {
        val intent = overlayPermissionIntent(context) ?: return
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Logger.e("FloatingMuteOverlay", "Failed to open overlay permission page", e)
            Toast.makeText(context, R.string.floatingMutePermissionDenied, Toast.LENGTH_LONG).show()
        }
    }

    fun onAppVisibilityChanged(context: Context, visible: Boolean) {
        appVisible = visible
        Logger.i("FloatingMuteOverlay", "App visible=$visible")
        sync(context)
    }

    /** Re-evaluates every condition and shows or hides the button. */
    fun sync(context: Context? = ContextHelper.getContext()) {
        val ctx = context?.applicationContext ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            syncInternal(ctx)
        } else {
            mainHandler.post { syncInternal(ctx) }
        }
    }

    /** Removes the window unconditionally (streaming stopped, app swiped away). */
    fun dismiss() {
        mainHandler.post { hide() }
    }

    fun isShowing(): Boolean = anchorView != null

    private fun syncInternal(context: Context) {
        val shouldShow = !appVisible &&
            AudioEngine.isStreaming() &&
            isEnabled(context) &&
            canDrawOverlays(context)
        Logger.d("FloatingMuteOverlay", "sync: show=$shouldShow streaming=${AudioEngine.isStreaming()} appVisible=$appVisible")
        if (shouldShow) show(context) else hide()
    }

    private fun show(context: Context) {
        if (anchorView != null) return
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val size = dp(context, BUTTON_SIZE_DP)
        val margin = dp(context, EDGE_MARGIN_DP)
        val metrics = context.resources.displayMetrics
        val maxX = (metrics.widthPixels - size - margin).coerceAtLeast(margin)
        val maxY = (metrics.heightPixels - size).coerceAtLeast(0)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedX = prefs.getInt(KEY_X, maxX)
        val savedY = prefs.getInt(KEY_Y, metrics.heightPixels / 2 - size / 2)
        val x = savedX.coerceIn(margin, maxX)
        val y = savedY.coerceIn(0, maxY)

        val params = WindowManager.LayoutParams(
            size,
            size,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                // Allows the window to sit partly outside the display when it
                // retracts into the edge.
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }

        val view = FloatingMuteView(context).apply {
            isMuted = AudioEngine.currentMuted()
            contentDescription = context.getString(R.string.floatingMuteContentDescription)
            onToggle = {
                if (tucked) {
                    // First tap on the sliver only pulls the button out; a
                    // second tap is needed before it can mute.
                    peekHold = true
                    expandFromEdge()
                } else {
                    val muted = AudioEngine.toggleMuteFromExternal()
                    Logger.i("FloatingMuteOverlay", "Overlay toggle -> muted=$muted")
                    if (muted == null) {
                        // No active session: the button has nothing to mute any more.
                        hide()
                    } else {
                        anchorView?.isMuted = muted
                    }
                }
            }
            onDrag = { dx, dy -> moveBy(dx, dy) }
            onDragFinished = { settleAfterDrag() }
            onPressStarted = {
                cancelScheduledTuck()
                cancelSlide()
            }
            onSettleAtEdge = { delayMs ->
                val hold = if (peekHold) PEEK_HOLD_MS else delayMs
                peekHold = false
                scheduleTuck(hold)
            }
        }

        try {
            wm.addView(view, params)
        } catch (e: Exception) {
            Logger.e("FloatingMuteOverlay", "Failed to add overlay window", e)
            return
        }

        windowManager = wm
        layoutParams = params
        anchorView = view
        expandedX = x
        val dockThreshold = dp(context, EDGE_DOCK_THRESHOLD_DP)
        dockSide = when {
            x <= dockThreshold -> -1
            x >= (metrics.widthPixels - size - dockThreshold).coerceAtLeast(dockThreshold) -> 1
            else -> 0
        }
        tucked = false
        peekHold = false
        lastWidthPx = metrics.widthPixels
        lastHeightPx = metrics.heightPixels
        Logger.i("FloatingMuteOverlay", "Overlay shown at x=$x y=$y")
        observeSession()
        registerDisplayListener(context)
        // Let the user notice the button before it retracts into the edge.
        scheduleTuck(SHOW_TUCK_DELAY_MS)
    }

    @Suppress("DEPRECATION")
    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }

    /**
     * Keeps the icon in sync with the desktop-side mute command and removes the
     * window as soon as the session leaves the streaming states.
     */
    private fun observeSession() {
        stateJob?.cancel()
        stateJob = scope.launch {
            val muteFlow = AudioEngine.observeMute()
            val streamFlow = AudioEngine.observeStreamState()
            if (muteFlow == null && streamFlow == null) {
                hide()
                return@launch
            }
            if (muteFlow != null) {
                launch {
                    muteFlow.collect { muted -> anchorView?.isMuted = muted }
                }
            }
            if (streamFlow != null) {
                launch {
                    streamFlow.collect { state ->
                        if (state != StreamState.Streaming && state != StreamState.Connecting) {
                            mainHandler.post { hide() }
                        }
                    }
                }
            }
        }
    }

    private fun registerDisplayListener(context: Context) {
        unregisterDisplayListener()
        val dm = context.getSystemService(DisplayManager::class.java) ?: return
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                mainHandler.removeCallbacks(remapRunnable)
                mainHandler.postDelayed(remapRunnable, DISPLAY_CHANGE_SETTLE_MS)
            }
        }
        dm.registerDisplayListener(listener, mainHandler)
        displayManager = dm
        displayListener = listener
        Logger.d("FloatingMuteOverlay", "Display listener registered")
    }

    private fun unregisterDisplayListener() {
        displayListener?.let { listener ->
            try {
                displayManager?.unregisterDisplayListener(listener)
            } catch (_: Exception) {
                // The display service may already be gone while shutting down.
            }
        }
        displayListener = null
        displayManager = null
    }

    /**
     * Re-maps the saved position after a rotation or a display-size change so
     * the button can never end up outside the new screen bounds.
     */
    private fun remapForDisplayChange() {
        val view = anchorView ?: return
        val params = layoutParams ?: return
        val metrics = view.context.resources.displayMetrics
        val newWidth = metrics.widthPixels
        val newHeight = metrics.heightPixels
        if (newWidth == lastWidthPx && newHeight == lastHeightPx) return
        val oldWidth = lastWidthPx.takeIf { it > 0 } ?: newWidth
        val oldHeight = lastHeightPx.takeIf { it > 0 } ?: newHeight
        val size = view.width.takeIf { it > 0 } ?: dp(view.context, BUTTON_SIZE_DP)
        val margin = dp(view.context, EDGE_MARGIN_DP)
        val sliver = dp(view.context, COLLAPSED_SLIVER_DP)
        val maxX = (newWidth - size).coerceAtLeast(0)
        val maxY = (newHeight - size).coerceAtLeast(0)

        cancelSlide()
        if (dockSide != 0) {
            expandedX = if (dockSide < 0) {
                margin
            } else {
                (newWidth - size - margin).coerceAtLeast(0)
            }
            params.x = if (tucked) {
                if (dockSide < 0) -(size - sliver) else (newWidth - sliver).coerceAtLeast(0)
            } else {
                expandedX
            }
        } else {
            expandedX = ((params.x.toFloat() / oldWidth) * newWidth)
                .roundToInt()
                .coerceIn(0, maxX)
            params.x = expandedX
        }
        params.y = ((params.y.toFloat() / oldHeight) * newHeight)
            .roundToInt()
            .coerceIn(0, maxY)

        try {
            windowManager?.updateViewLayout(view, params)
        } catch (e: Exception) {
            Logger.w("FloatingMuteOverlay", "Failed to remap overlay: ${e.message}")
        }
        lastWidthPx = newWidth
        lastHeightPx = newHeight
        persistPosition()
        Logger.i(
            "FloatingMuteOverlay",
            "Display changed: ${oldWidth}x${oldHeight} -> ${newWidth}x${newHeight}, x=${params.x} y=${params.y}"
        )
    }

    private fun moveBy(dx: Float, dy: Float) {
        val view = anchorView ?: return
        val params = layoutParams ?: return
        cancelSlide()
        val metrics = view.context.resources.displayMetrics
        val size = view.width.takeIf { it > 0 } ?: dp(view.context, BUTTON_SIZE_DP)
        val sliver = dp(view.context, COLLAPSED_SLIVER_DP)
        // While dragging the window may stay partly off screen, so it can be
        // pulled out of its resting spot at the edge.
        params.x = (params.x + dx.roundToInt())
            .coerceIn(-(size - sliver), (metrics.widthPixels - sliver).coerceAtLeast(0))
        params.y = (params.y + dy.roundToInt()).coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))
        expandedX = params.x
        dockSide = 0
        tucked = false
        try {
            windowManager?.updateViewLayout(view, params)
        } catch (e: Exception) {
            Logger.w("FloatingMuteOverlay", "Failed to move overlay: ${e.message}")
        }
    }

    /**
     * After a drag: keep the button wherever it was dropped unless it is close
     * to the left or right edge. Only edge drops dock and, later, retract.
     */
    private fun settleAfterDrag() {
        val view = anchorView ?: return
        val params = layoutParams ?: return
        val metrics = view.context.resources.displayMetrics
        val size = view.width.takeIf { it > 0 } ?: dp(view.context, BUTTON_SIZE_DP)
        val margin = dp(view.context, EDGE_MARGIN_DP)
        val threshold = dp(view.context, EDGE_DOCK_THRESHOLD_DP)
        val maxX = (metrics.widthPixels - size).coerceAtLeast(0)
        val dockThresholdRight = (maxX - threshold).coerceAtLeast(threshold)
        dockSide = when {
            params.x <= threshold -> -1
            params.x >= dockThresholdRight -> 1
            else -> 0
        }

        if (dockSide == 0) {
            // Free position: stay exactly where the finger left it.
            params.x = params.x.coerceIn(0, maxX)
            expandedX = params.x
            tucked = false
            try {
                windowManager?.updateViewLayout(view, params)
            } catch (e: Exception) {
                Logger.w("FloatingMuteOverlay", "Failed to settle overlay: ${e.message}")
            }
            Logger.d("FloatingMuteOverlay", "Drag released free at x=${params.x}")
            persistPosition()
            return
        }

        expandedX = if (dockSide < 0) {
            margin
        } else {
            (metrics.widthPixels - size - margin).coerceAtLeast(margin)
        }
        params.x = expandedX
        tucked = false
        try {
            windowManager?.updateViewLayout(view, params)
        } catch (e: Exception) {
            Logger.w("FloatingMuteOverlay", "Failed to snap overlay: ${e.message}")
        }
        persistPosition()
    }

    /** Pulls a tucked button back on screen without changing the mute state. */
    private fun expandFromEdge() {
        val view = anchorView ?: return
        val params = layoutParams ?: return
        cancelScheduledTuck()
        if (!tucked) return
        tucked = false
        Logger.i("FloatingMuteOverlay", "Peek out from edge")
        slideTo(view, params, expandedX)
    }

    /**
     * Slides the button out of the screen until only [COLLAPSED_SLIVER_DP]
     * remains visible, like a handle at the edge. A tap or a drag brings it
     * back out.
     */
    private fun tuckIn() {
        val view = anchorView ?: return
        val params = layoutParams ?: return
        if (dockSide == 0) return
        if (view.isTouching) {
            scheduleTuck(400L)
            return
        }
        val metrics = view.context.resources.displayMetrics
        val size = view.width.takeIf { it > 0 } ?: dp(view.context, BUTTON_SIZE_DP)
        val sliver = dp(view.context, COLLAPSED_SLIVER_DP)
        val targetX = if (dockSide < 0) {
            -(size - sliver)
        } else {
            (metrics.widthPixels - sliver).coerceAtLeast(0)
        }
        tucked = true
        Logger.d("FloatingMuteOverlay", "tuck: side=$dockSide x=${params.x} -> $targetX")
        slideTo(view, params, targetX)
    }

    private fun slideTo(view: View, params: WindowManager.LayoutParams, targetX: Int) {
        cancelSlide()
        if (params.x == targetX) return
        val animator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = SLIDE_DURATION_MS
            addUpdateListener { animation ->
                params.x = animation.animatedValue as Int
                try {
                    windowManager?.updateViewLayout(view, params)
                } catch (e: Exception) {
                    Logger.w("FloatingMuteOverlay", "Failed to slide overlay: ${e.message}")
                }
            }
        }
        animator.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                if (slideAnimator === animation) slideAnimator = null
                if (tucked) params.x = targetX
            }
        })
        slideAnimator = animator
        animator.start()
    }

    private fun cancelSlide() {
        slideAnimator?.cancel()
        slideAnimator = null
    }

    private fun scheduleTuck(delayMs: Long) {
        cancelScheduledTuck()
        if (dockSide == 0) return
        val runnable = Runnable {
            tuckRunnable = null
            tuckIn()
        }
        tuckRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs.coerceAtLeast(0L))
    }

    private fun cancelScheduledTuck() {
        tuckRunnable?.let { mainHandler.removeCallbacks(it) }
        tuckRunnable = null
    }

    private fun persistPosition() {
        val params = layoutParams ?: return
        val context = anchorView?.context ?: windowManager?.let { ContextHelper.getContext() } ?: return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putInt(KEY_X, expandedX)
            .putInt(KEY_Y, params.y)
            .apply()
    }

    private fun hide() {
        cancelScheduledTuck()
        cancelSlide()
        unregisterDisplayListener()
        mainHandler.removeCallbacks(remapRunnable)
        stateJob?.cancel()
        stateJob = null
        val view = anchorView ?: return
        persistPosition()
        try {
            windowManager?.removeView(view)
        } catch (e: Exception) {
            Logger.w("FloatingMuteOverlay", "Failed to remove overlay: ${e.message}")
        }
        Logger.i("FloatingMuteOverlay", "Overlay hidden")
        anchorView = null
        layoutParams = null
        windowManager = null
        dockSide = 0
        tucked = false
        peekHold = false
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).roundToInt()
}

/**
 * Round button drawn with plain Canvas calls: a microphone glyph, plus a slash
 * while muted. Touch handling separates a tap (toggle) from a drag (move).
 */
@SuppressLint("ViewConstructor")
internal class FloatingMuteView(context: Context) : View(context) {

    var isMuted: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
                // While docked the button sits translucent; refresh the tint
                // right away, but never while a finger is on it.
                if (!isPressed && !dragging) applyRestAlpha()
            }
        }

    var onToggle: (() -> Unit)? = null
    var onDrag: ((dx: Float, dy: Float) -> Unit)? = null
    var onDragFinished: (() -> Unit)? = null
    var onPressStarted: (() -> Unit)? = null

    /** Called when the finger leaves, so the overlay can retract to the edge. */
    var onSettleAtEdge: ((delayMs: Long) -> Unit)? = null

    val isTouching: Boolean
        get() = isPressed || dragging

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x33FFFFFF
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val slashOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val slashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
    }

    private val micPath = Path()
    private val arcRect = RectF()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var lastRawX = 0f
    private var lastRawY = 0f
    private var dragging = false

    /** Target opacity while the button rests against a screen edge. */
    private val restAlpha: Float
        get() = if (isMuted) REST_ALPHA_MUTED else REST_ALPHA_LIVE

    private val settleRunnable = Runnable { applyRestAlpha() }

    init {
        isClickable = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // Appear translucent right away when the window is created.
        alpha = restAlpha
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(settleRunnable)
        animate().cancel()
        super.onDetachedFromWindow()
    }

    /** Light the button up for a touch. */
    private fun undim() {
        removeCallbacks(settleRunnable)
        animate().cancel()
        alpha = 1f
    }

    /** Fade back to the translucent rest state, optionally after [delayMs]. */
    fun settleAtEdge(delayMs: Long = 0L) {
        removeCallbacks(settleRunnable)
        if (delayMs <= 0L) {
            applyRestAlpha()
        } else {
            postDelayed(settleRunnable, delayMs)
        }
        onSettleAtEdge?.invoke(delayMs)
    }

    private fun applyRestAlpha() {
        if (isPressed || dragging) return
        animate().cancel()
        animate()
            .alpha(restAlpha)
            .setDuration(REST_FADE_DURATION_MS)
            .start()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastRawX = event.rawX
                lastRawY = event.rawY
                dragging = false
                isPressed = true
                onPressStarted?.invoke()
                undim()
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - lastRawX
                val dy = event.rawY - lastRawY
                if (!dragging && kotlin.math.hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                    dragging = true
                    isPressed = false
                    invalidate()
                }
                if (dragging) {
                    onDrag?.invoke(dx, dy)
                    // The window moved with the finger, so the next delta is
                    // measured from the current raw position.
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val wasDragging = dragging
                if (wasDragging) {
                    onDragFinished?.invoke()
                } else {
                    performClick()
                }
                dragging = false
                isPressed = false
                invalidate()
                // A tap keeps the button readable for a moment so the new
                // mute colour registers, then it fades back to the edge.
                settleAtEdge(if (wasDragging) 250L else 900L)
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                isPressed = false
                invalidate()
                settleAtEdge(250L)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        onToggle?.invoke()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        if (size <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        val radius = size / 2f - size * 0.04f

        backgroundPaint.style = Paint.Style.FILL
        backgroundPaint.color = if (isMuted) COLOR_MUTED else COLOR_LIVE
        canvas.drawCircle(cx, cy, radius, backgroundPaint)

        ringPaint.strokeWidth = size * 0.02f
        canvas.drawCircle(cx, cy, radius - size * 0.01f, ringPaint)

        val stroke = size * 0.07f
        iconPaint.strokeWidth = stroke

        // Capsule
        val bodyWidth = size * 0.24f
        val bodyHeight = size * 0.32f
        val bodyTop = cy - size * 0.30f
        micPath.reset()
        micPath.addRoundRect(
            cx - bodyWidth / 2f,
            bodyTop,
            cx + bodyWidth / 2f,
            bodyTop + bodyHeight,
            bodyWidth / 2f,
            bodyWidth / 2f,
            Path.Direction.CW
        )
        canvas.drawPath(micPath, iconPaint)

        // Cradle arc
        val arcRadius = size * 0.185f
        arcRect.set(cx - arcRadius, cy - arcRadius - size * 0.02f, cx + arcRadius, cy + arcRadius - size * 0.02f)
        canvas.drawArc(arcRect, 0f, 180f, false, iconPaint)

        // Stem and base
        val stemTop = cy + arcRadius - size * 0.02f
        canvas.drawLine(cx, stemTop, cx, stemTop + size * 0.09f, iconPaint)
        val baseY = stemTop + size * 0.10f
        canvas.drawLine(cx - size * 0.09f, baseY, cx + size * 0.09f, baseY, iconPaint)

        if (isMuted) {
            val x1 = cx - size * 0.27f
            val y1 = cy - size * 0.26f
            val x2 = cx + size * 0.27f
            val y2 = cy + size * 0.26f
            slashOutlinePaint.strokeWidth = size * 0.13f
            slashOutlinePaint.color = COLOR_MUTED
            canvas.drawLine(x1, y1, x2, y2, slashOutlinePaint)
            slashPaint.strokeWidth = size * 0.055f
            canvas.drawLine(x1, y1, x2, y2, slashPaint)
        }
    }

    private companion object {
        const val COLOR_LIVE = 0xF22F7D4F.toInt()
        const val COLOR_MUTED = 0xF2C63B3B.toInt()

        /** Resting opacity while docked: quieter live, clearer when muted. */
        const val REST_ALPHA_LIVE = 0.34f
        const val REST_ALPHA_MUTED = 0.58f
        const val REST_FADE_DURATION_MS = 180L
    }
}

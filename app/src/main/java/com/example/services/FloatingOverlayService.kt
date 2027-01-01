package com.example.services

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.example.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Lightweight, draggable Floating Bubble Overlay drawn via WindowManager.
 * - Background microphone listening is ONLY allowed while this overlay is active.
 * - Tap bubble: toggle live listening ON/OFF.
 * - Long-press bubble: open Tasfiya Ai app.
 * - Drag bubble anywhere: a bottom-center circular × target slides up; drop inside to close overlay.
 * - Release anywhere else: snaps smoothly to the left or right screen edge.
 */
class FloatingOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var rootContainer: FrameLayout? = null
    private var bubbleView: FrameLayout? = null
    private var outerGlowRing: View? = null
    private var statusDot: View? = null
    private var dismissTargetContainer: FrameLayout? = null
    private var dismissTargetCircle: FrameLayout? = null
    private var dismissTargetIcon: TextView? = null
    private var dismissTargetParams: WindowManager.LayoutParams? = null
    private var dismissVisible = false
    private var insideDismissZone = false
    private var pulseAnimator: ObjectAnimator? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentListening = false
    private var currentSpeaking = false

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Overlay permission missing; stopping FloatingOverlayService.")
            stopSelf()
            return
        }
        windowManager = getSystemService(WindowManager::class.java)
        createBubbleOverlay()
        activeInstance = this
        _isOverlayRunning.value = true
        applyVisualState(currentListening, currentSpeaking)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            removeOverlay()
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent != null && (intent.hasExtra(EXTRA_LISTENING) || intent.hasExtra(EXTRA_SPEAKING))) {
            currentListening = intent.getBooleanExtra(EXTRA_LISTENING, currentListening)
            currentSpeaking = intent.getBooleanExtra(EXTRA_SPEAKING, currentSpeaking)
            applyVisualState(currentListening, currentSpeaking)
        }
        if (!Settings.canDrawOverlays(this)) {
            removeOverlay()
            stopSelf()
            return START_NOT_STICKY
        }
        if (rootContainer == null) {
            createBubbleOverlay()
        }
        activeInstance = this
        _isOverlayRunning.value = true
        return START_STICKY
    }

    override fun onDestroy() {
        removeOverlay()
        if (activeInstance === this) activeInstance = null
        _isOverlayRunning.value = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    @SuppressLint("ClickableViewAccessibility")
    private fun createBubbleOverlay() {
        val wm = windowManager ?: return
        val containerSize = dp(76)
        val bubbleSize = dp(58)

        val container = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }

        // Animated outer glow halo behind the main bubble
        val glowRing = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#3310B981"))
            }
            alpha = 0f
        }
        container.addView(
            glowRing,
            FrameLayout.LayoutParams(dp(70), dp(70)).apply {
                gravity = Gravity.CENTER
            }
        )
        outerGlowRing = glowRing

        // Main circular TASFIA bubble
        val bubble = FrameLayout(this).apply {
            background = buildBubbleBackground(listening = false, speaking = false)
            elevation = dp(8).toFloat()
            contentDescription = "Tasfiya Ai Floating Bubble"
        }

        val iconView = ImageView(this).apply {
            setImageResource(R.drawable.tasfiya_icon_fullbleed)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        val innerFrame = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2B0763"))
            }
            clipToOutline = true
        }
        innerFrame.addView(
            iconView,
            FrameLayout.LayoutParams(dp(50), dp(50)).apply {
                gravity = Gravity.CENTER
            }
        )
        bubble.addView(
            innerFrame,
            FrameLayout.LayoutParams(dp(50), dp(50)).apply {
                gravity = Gravity.CENTER
            }
        )

        // Small status dot on bottom-end of bubble
        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#38BDF8"))
                setStroke(dp(2), Color.parseColor("#0F172A"))
            }
        }
        bubble.addView(
            dot,
            FrameLayout.LayoutParams(dp(12), dp(12)).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                marginEnd = dp(3)
                bottomMargin = dp(3)
            }
        )
        statusDot = dot

        container.addView(
            bubble,
            FrameLayout.LayoutParams(bubbleSize, bubbleSize).apply {
                gravity = Gravity.CENTER
            }
        )
        bubbleView = bubble

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val screenWidth = resources.displayMetrics.widthPixels
        val screenHeight = resources.displayMetrics.heightPixels

        val params = WindowManager.LayoutParams(
            containerSize,
            containerSize,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenWidth - containerSize - dp(6)).coerceAtLeast(0)
            y = (screenHeight * 0.36f).toInt()
        }
        layoutParams = params

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var startX = 0
        var startY = 0
        var downRawX = 0f
        var downRawY = 0f
        var dragging = false
        var longPressed = false

        val longPressRunnable = Runnable {
            if (!dragging) {
                longPressed = true
                bubble.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                _openAppRequested.tryEmit(Unit)
            }
        }

        bubble.setOnTouchListener { v, event ->
            val lp = layoutParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    dragging = false
                    longPressed = false
                    mainHandler.postDelayed(longPressRunnable, 480L)
                    v.animate().scaleX(0.93f).scaleY(0.93f).setDuration(90L).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragging = true
                        mainHandler.removeCallbacks(longPressRunnable)
                        showDismissTarget(wm, windowType)
                    }
                    if (dragging) {
                        val maxX = (resources.displayMetrics.widthPixels - containerSize).coerceAtLeast(0)
                        val maxY = (resources.displayMetrics.heightPixels - containerSize - dp(12)).coerceAtLeast(0)
                        lp.x = (startX + dx).coerceIn(0, maxX)
                        lp.y = (startY + dy).coerceIn(dp(24), maxY)
                        runCatching { wm.updateViewLayout(container, lp) }
                        val hovering = isInsideDismissZone(lp, containerSize)
                        if (hovering != insideDismissZone) {
                            insideDismissZone = hovering
                            updateDismissTargetHighlight(hovering)
                            if (hovering) {
                                bubble.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    v.animate().scaleX(1f).scaleY(1f).setDuration(110L).start()
                    if (dragging) {
                        val shouldDismiss = event.actionMasked == MotionEvent.ACTION_UP && insideDismissZone
                        insideDismissZone = false
                        hideDismissTarget()
                        if (shouldDismiss) {
                            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            _closeRequested.tryEmit(Unit)
                            removeOverlay()
                            stopSelf()
                        } else {
                            snapToNearestEdge(wm, container, lp, containerSize)
                        }
                    } else if (!longPressed && event.actionMasked == MotionEvent.ACTION_UP) {
                        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        _toggleListenRequested.tryEmit(Unit)
                    }
                    true
                }
                else -> false
            }
        }

        val added = runCatching {
            wm.addView(container, params)
            rootContainer = container
        }.onFailure { err ->
            Log.w(TAG, "Failed adding floating bubble overlay: ${err.message}")
            stopSelf()
        }.isSuccess

        if (!added) {
            rootContainer = null
        } else {
            createDismissTargetOverlay(wm, windowType)
        }
    }

    private fun createDismissTargetOverlay(wm: WindowManager, windowType: Int) {
        val targetWrapSize = dp(96)
        val circleSize = dp(64)

        val wrap = FrameLayout(this).apply {
            alpha = 0f
            translationY = dp(48).toFloat()
            visibility = View.GONE
            clipChildren = false
            clipToPadding = false
        }

        val circle = FrameLayout(this).apply {
            background = buildDismissCircleBackground(active = false)
            elevation = dp(10).toFloat()
            contentDescription = "Drop here to close floating bubble"
        }

        val xIcon = TextView(this).apply {
            text = "×"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        circle.addView(
            xIcon,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        wrap.addView(
            circle,
            FrameLayout.LayoutParams(circleSize, circleSize).apply {
                gravity = Gravity.CENTER
            }
        )

        val lp = WindowManager.LayoutParams(
            targetWrapSize,
            targetWrapSize,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(40)
        }

        runCatching {
            wm.addView(wrap, lp)
            dismissTargetContainer = wrap
            dismissTargetCircle = circle
            dismissTargetIcon = xIcon
            dismissTargetParams = lp
        }.onFailure { err ->
            Log.w(TAG, "Failed adding dismiss target overlay: ${err.message}")
        }
    }

    private fun buildDismissCircleBackground(active: Boolean): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (active) {
                setColor(Color.parseColor("#DDE11D48"))
                setStroke(dp(2), Color.parseColor("#FFFFFFFF"))
            } else {
                setColor(Color.parseColor("#CC1F2937"))
                setStroke(dp(2), Color.parseColor("#99EF4444"))
            }
        }

    private fun showDismissTarget(wm: WindowManager, windowType: Int) {
        if (dismissTargetContainer == null) {
            createDismissTargetOverlay(wm, windowType)
        }
        val wrap = dismissTargetContainer ?: return
        if (dismissVisible) return
        dismissVisible = true
        wrap.visibility = View.VISIBLE
        wrap.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(180L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun hideDismissTarget() {
        val wrap = dismissTargetContainer ?: return
        dismissVisible = false
        updateDismissTargetHighlight(false)
        wrap.animate()
            .alpha(0f)
            .translationY(dp(48).toFloat())
            .setDuration(150L)
            .withEndAction {
                if (!dismissVisible) {
                    wrap.visibility = View.GONE
                }
            }
            .start()
    }

    private fun updateDismissTargetHighlight(active: Boolean) {
        dismissTargetCircle?.background = buildDismissCircleBackground(active)
        val scale = if (active) 1.22f else 1.0f
        dismissTargetCircle?.animate()
            ?.scaleX(scale)
            ?.scaleY(scale)
            ?.setDuration(110L)
            ?.start()
    }

    private fun isInsideDismissZone(bubbleLp: WindowManager.LayoutParams, containerSize: Int): Boolean {
        val dm = resources.displayMetrics
        val bubbleCenterX = bubbleLp.x + containerSize / 2f
        val bubbleCenterY = bubbleLp.y + containerSize / 2f
        val targetBottomMargin = (dismissTargetParams?.y ?: dp(40)) + dp(48)
        val targetCenterX = dm.widthPixels / 2f
        val targetCenterY = dm.heightPixels - targetBottomMargin.toFloat()
        return hypot(bubbleCenterX - targetCenterX, bubbleCenterY - targetCenterY) <= dp(94).toFloat()
    }

    private fun snapToNearestEdge(
        wm: WindowManager,
        view: View,
        lp: WindowManager.LayoutParams,
        containerSize: Int
    ) {
        val screenWidth = resources.displayMetrics.widthPixels
        val margin = dp(4)
        val targetX = if (lp.x + containerSize / 2 < screenWidth / 2) {
            margin
        } else {
            (screenWidth - containerSize - margin).coerceAtLeast(margin)
        }
        ValueAnimator.ofInt(lp.x, targetX).apply {
            duration = 190L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                if (rootContainer === view) {
                    lp.x = anim.animatedValue as Int
                    runCatching { wm.updateViewLayout(view, lp) }
                }
            }
            start()
        }
    }

    private fun buildBubbleBackground(listening: Boolean, speaking: Boolean): GradientDrawable {
        val strokeColor = when {
            speaking -> Color.parseColor("#A855F7")
            listening -> Color.parseColor("#10B981")
            else -> Color.parseColor("#60A5FA")
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#F0111827"))
            setStroke(dp(3), strokeColor)
        }
    }

    private fun applyVisualState(listening: Boolean, speaking: Boolean) {
        mainHandler.post {
            bubbleView?.background = buildBubbleBackground(listening, speaking)
            val dotColor = when {
                speaking -> Color.parseColor("#C084FC")
                listening -> Color.parseColor("#34D399")
                else -> Color.parseColor("#60A5FA")
            }
            (statusDot?.background as? GradientDrawable)?.setColor(dotColor)

            val ring = outerGlowRing
            if (ring != null) {
                val glowColor = when {
                    speaking -> Color.parseColor("#66A855F7")
                    listening -> Color.parseColor("#5510B981")
                    else -> Color.TRANSPARENT
                }
                (ring.background as? GradientDrawable)?.setColor(glowColor)
                pulseAnimator?.cancel()
                pulseAnimator = null
                if (listening || speaking) {
                    ring.alpha = 0.85f
                    val scale = if (speaking) 1.18f else 1.10f
                    pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
                        ring,
                        PropertyValuesHolder.ofFloat(View.SCALE_X, 0.94f, scale),
                        PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.94f, scale),
                        PropertyValuesHolder.ofFloat(View.ALPHA, 0.85f, 0.18f)
                    ).apply {
                        duration = if (speaking) 520L else 1050L
                        repeatCount = ValueAnimator.INFINITE
                        repeatMode = ValueAnimator.RESTART
                        interpolator = AccelerateDecelerateInterpolator()
                        start()
                    }
                } else {
                    ring.alpha = 0f
                    ring.scaleX = 1f
                    ring.scaleY = 1f
                }
            }
        }
    }

    private fun removeOverlay() {
        mainHandler.removeCallbacksAndMessages(null)
        pulseAnimator?.cancel()
        pulseAnimator = null
        val view = rootContainer
        val dismissView = dismissTargetContainer
        rootContainer = null
        bubbleView = null
        outerGlowRing = null
        statusDot = null
        dismissTargetContainer = null
        dismissTargetCircle = null
        dismissTargetIcon = null
        dismissTargetParams = null
        dismissVisible = false
        insideDismissZone = false
        if (view != null) {
            runCatching { windowManager?.removeViewImmediate(view) }
        }
        if (dismissView != null) {
            runCatching { windowManager?.removeViewImmediate(dismissView) }
        }
    }

    companion object {
        private const val TAG = "FloatingOverlayService"
        private const val ACTION_STOP = "com.example.action.STOP_OVERLAY_BUBBLE"
        private const val EXTRA_LISTENING = "extra_listening"
        private const val EXTRA_SPEAKING = "extra_speaking"

        @Volatile
        private var activeInstance: FloatingOverlayService? = null

        private val _isOverlayRunning = MutableStateFlow(false)
        val isOverlayRunning: StateFlow<Boolean> = _isOverlayRunning.asStateFlow()

        private val _toggleListenRequested = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
        val toggleListenRequested: SharedFlow<Unit> = _toggleListenRequested.asSharedFlow()

        private val _openAppRequested = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
        val openAppRequested: SharedFlow<Unit> = _openAppRequested.asSharedFlow()

        private val _closeRequested = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
        val closeRequested: SharedFlow<Unit> = _closeRequested.asSharedFlow()

        fun start(context: Context, isListening: Boolean = true, isSpeaking: Boolean = false) {
            val intent = Intent(context, FloatingOverlayService::class.java).apply {
                putExtra(EXTRA_LISTENING, isListening)
                putExtra(EXTRA_SPEAKING, isSpeaking)
            }
            runCatching {
                context.startService(intent)
            }.onFailure { err ->
                Log.w(TAG, "Could not start FloatingOverlayService: ${err.message}")
            }
        }

        fun updateState(isListening: Boolean, isSpeaking: Boolean) {
            val svc = activeInstance ?: return
            svc.currentListening = isListening
            svc.currentSpeaking = isSpeaking
            svc.applyVisualState(isListening, isSpeaking)
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FloatingOverlayService::class.java))
            }
            activeInstance = null
            _isOverlayRunning.value = false
        }
    }
}

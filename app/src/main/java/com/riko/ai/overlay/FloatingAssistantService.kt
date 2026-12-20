package com.riko.ai.overlay

import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import com.riko.ai.MainActivity
import com.riko.ai.R
import com.riko.ai.model.RikoAssistantState
import com.riko.ai.ui.components.RikoOrbGeometry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Optional system-wide Android overlay service (`SYSTEM_ALERT_WINDOW`) that renders the
 * exact `R.drawable.riko_logo` JPEG bitmap inside a circular shader with outer-ring
 * Listening, Thinking, and Speaking animations around it — and pops to bottom-center
 * when triggered by the "Riko" wake word.
 */
class FloatingAssistantService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: OverlayRikoOrbView? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val stateName = intent?.getStringExtra(EXTRA_ASSISTANT_STATE)
        val requestedState = stateName?.let {
            runCatching { RikoAssistantState.valueOf(it) }.getOrNull()
        } ?: RikoAssistantState.IDLE
        val popBottomCenter = intent?.getBooleanExtra(EXTRA_POP_BOTTOM_CENTER, false) == true

        if (overlayView == null) {
            setupOverlayWindow(requestedState, popBottomCenter)
        } else {
            overlayView?.assistantState = requestedState
            if (popBottomCenter) {
                animateToBottomCenter()
            }
        }
        return START_STICKY
    }

    private fun setupOverlayWindow(
        initialState: RikoAssistantState,
        popBottomCenter: Boolean
    ) {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val density = resources.displayMetrics.density
        val sizePx = (104f * density).toInt()
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val targetX = if (popBottomCenter) {
            ((screenW - sizePx) / 2).coerceAtLeast(0)
        } else {
            (screenW - sizePx - (16 * density).toInt()).coerceAtLeast(0)
        }
        val targetY = if (popBottomCenter) {
            (screenH - sizePx - (72 * density).toInt()).coerceAtLeast(0)
        } else {
            (screenH * 0.45f).toInt()
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = targetX
            y = targetY
        }
        overlayParams = params

        val view = OverlayRikoOrbView(this).apply {
            assistantState = initialState
        }

        view.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var moved = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        moved = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchX).toInt()
                        val dy = (event.rawY - touchY).toInt()
                        if (abs(dx) > 8 || abs(dy) > 8) moved = true
                        params.x = startX + dx
                        params.y = startY + dy
                        wm.updateViewLayout(v, params)
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            val launchIntent = Intent(this@FloatingAssistantService, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                putExtra(MainActivity.EXTRA_TRIGGER_VOICE_ON_OPEN, true)
                            }
                            startActivity(launchIntent)
                        }
                        return true
                    }
                }
                return false
            }
        })

        wm.addView(view, params)
        overlayView = view
        if (popBottomCenter) {
            view.scaleX = 0.35f
            view.scaleY = 0.35f
            view.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(360L)
                .setInterpolator(OvershootInterpolator(1.4f))
                .start()
        }
    }

    private fun animateToBottomCenter() {
        val wm = windowManager ?: return
        val view = overlayView ?: return
        val params = overlayParams ?: return

        val density = resources.displayMetrics.density
        val sizePx = params.width
        val targetX = ((resources.displayMetrics.widthPixels - sizePx) / 2).coerceAtLeast(0)
        val targetY = (resources.displayMetrics.heightPixels - sizePx - (72 * density).toInt())
            .coerceAtLeast(0)

        val pvhX = PropertyValuesHolder.ofInt("x", params.x, targetX)
        val pvhY = PropertyValuesHolder.ofInt("y", params.y, targetY)
        ValueAnimator.ofPropertyValuesHolder(pvhX, pvhY).apply {
            duration = 340L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.getAnimatedValue("x") as Int
                params.y = anim.getAnimatedValue("y") as Int
                runCatching { wm.updateViewLayout(view, params) }
            }
            start()
        }
    }

    override fun onDestroy() {
        overlayView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        overlayView = null
        overlayParams = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ASSISTANT_STATE = "extra_assistant_state"
        const val EXTRA_POP_BOTTOM_CENTER = "extra_pop_bottom_center"
    }
}

/**
 * Custom Canvas view for system overlay window that preserves `R.drawable.riko_logo`
 * untouched inside the inner circle while animating outer rings around it.
 */
private class OverlayRikoOrbView(context: Context) : View(context) {

    var assistantState: RikoAssistantState = RikoAssistantState.LISTENING
        set(value) {
            field = value
            invalidate()
        }

    private val logoBitmap: Bitmap =
        BitmapFactory.decodeResource(resources, R.drawable.riko_logo)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val shaderMatrix = Matrix()
    private val bitmapShader =
        BitmapShader(logoBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    private val arcRect = RectF()
    private var phase = 0f

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        bitmapPaint.shader = bitmapShader
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width * 0.5f
        val cy = height * 0.5f
        val orbDiameter = (width.coerceAtMost(height)) / RikoOrbGeometry.HALO_MULTIPLIER
        val orbRadius = orbDiameter * 0.5f
        val minRingR = RikoOrbGeometry.minimumEffectRadiusPx(orbRadius)

        // 1. Draw outer animation strictly outside orbRadius
        when (assistantState) {
            RikoAssistantState.IDLE -> {
                ringPaint.color = Color.argb(150, 71, 232, 255)
                ringPaint.strokeWidth = orbRadius * 0.05f
                canvas.drawCircle(cx, cy, minRingR * 1.04f, ringPaint)
            }
            RikoAssistantState.LISTENING -> {
                for (i in 0 until 3) {
                    val p = (phase + i / 3f) % 1f
                    val r = minRingR + orbRadius * 0.42f * p
                    val alpha = ((1f - p) * 210).toInt().coerceIn(0, 255)
                    ringPaint.color = if (i % 2 == 0) {
                        Color.argb(alpha, 71, 232, 255)
                    } else {
                        Color.argb(alpha, 158, 107, 255)
                    }
                    ringPaint.strokeWidth = orbRadius * 0.05f
                    canvas.drawCircle(cx, cy, r, ringPaint)
                }
            }
            RikoAssistantState.THINKING -> {
                val orbitR = minRingR * 1.12f
                arcRect.set(cx - orbitR, cy - orbitR, cx + orbitR, cy + orbitR)
                ringPaint.strokeWidth = orbRadius * 0.06f
                ringPaint.color = Color.argb(230, 71, 232, 255)
                canvas.drawArc(arcRect, phase * 360f, 110f, false, ringPaint)
                ringPaint.color = Color.argb(230, 255, 92, 225)
                canvas.drawArc(arcRect, phase * 360f + 180f, 110f, false, ringPaint)
            }
            RikoAssistantState.SPEAKING -> {
                val barCount = 24
                ringPaint.strokeWidth = orbRadius * 0.055f
                for (i in 0 until barCount) {
                    val angle = (i.toFloat() / barCount) * 2f * PI.toFloat()
                    val wave = ((sin(angle * 4f + phase * 2f * PI.toFloat()) + 1f) * 0.5f)
                    val len = orbRadius * (0.08f + 0.32f * wave)
                    ringPaint.color = if (wave > 0.5f) {
                        Color.argb(225, 255, 92, 225)
                    } else {
                        Color.argb(225, 71, 232, 255)
                    }
                    canvas.drawLine(
                        cx + minRingR * cos(angle),
                        cy + minRingR * sin(angle),
                        cx + (minRingR + len) * cos(angle),
                        cy + (minRingR + len) * sin(angle),
                        ringPaint
                    )
                }
            }
        }

        // 2. Draw exact riko_logo.jpg bitmap untouched inside the central circle
        val scale = (orbRadius * 2f) / logoBitmap.width.coerceAtLeast(1).toFloat()
        shaderMatrix.reset()
        shaderMatrix.setScale(scale, scale)
        shaderMatrix.postTranslate(cx - orbRadius, cy - orbRadius)
        bitmapShader.setLocalMatrix(shaderMatrix)
        canvas.drawCircle(cx, cy, orbRadius, bitmapPaint)
    }
}

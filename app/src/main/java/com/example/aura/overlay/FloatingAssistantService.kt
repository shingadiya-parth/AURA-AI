package com.example.aura.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.aura.core.AuraContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val TAG = "FloatingAssistant"
private const val CHANNEL_ID = "aura_floating_overlay"
private const val NOTIFICATION_ID = 2041

enum class OrbMode {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    WORKING,
    RESULT
}

/**
 * Full-screen animated glowing screen-border overlay (like Siri / Apple Intelligence / live AI agents).
 * Strictly non-touchable so the user can interact with the underlying app freely.
 */
private class EdgeGlowOverlayView(context: Context) : View(context) {

    private var rotationAngle = 0f
    private var glowAlpha = 0f
    private var targetAlpha = 0f
    private var smoothedRms = 0f
    private var targetRms = 0f
    private var animator: ValueAnimator? = null
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val rect = RectF()
    private val gradientMatrix = android.graphics.Matrix()
    private var sweepShader: SweepGradient? = null
    private var lastW = 0
    private var lastH = 0
    private var glowBlurFilter: BlurMaskFilter? = null
    private var lastBlurRadius = -1f

    private val colors = intArrayOf(
        Color.parseColor("#7C5CFF"),
        Color.parseColor("#22D3EE"),
        Color.parseColor("#FF5CA8"),
        Color.parseColor("#7C5CFF"),
        Color.parseColor("#22D3EE")
    )

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun setState(mode: OrbMode, rms: Float) {
        targetAlpha = when (mode) {
            OrbMode.IDLE -> 0f
            OrbMode.LISTENING -> 0.96f
            OrbMode.THINKING -> 0.88f
            OrbMode.SPEAKING -> 0.92f
            OrbMode.WORKING -> 0.85f
            OrbMode.RESULT -> 0.45f
        }
        targetRms = rms.coerceIn(0f, 1f)
        if (targetAlpha > 0.01f) {
            animator?.let { if (it.isPaused) it.resume() else if (!it.isStarted) it.start() }
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2600L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                rotationAngle = (rotationAngle + 2.6f) % 360f
                glowAlpha += (targetAlpha - glowAlpha) * 0.14f
                smoothedRms += (targetRms - smoothedRms) * 0.25f
                if (glowAlpha > 0.01f || targetAlpha > 0.01f) {
                    invalidate()
                } else {
                    glowAlpha = 0f
                    pause()
                }
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (glowAlpha <= 0.01f || width <= 0 || height <= 0) return

        val cx = width / 2f
        val cy = height / 2f
        if (width != lastW || height != lastH || sweepShader == null) {
            lastW = width
            lastH = height
            sweepShader = SweepGradient(cx, cy, colors, null)
        }

        val shader = sweepShader ?: return
        gradientMatrix.setRotate(rotationAngle, cx, cy)
        shader.setLocalMatrix(gradientMatrix)

        val outerStroke = dpF(11f + smoothedRms * 10f)
        val innerStroke = dpF(3.5f + smoothedRms * 2.5f)
        val inset = outerStroke * 0.35f
        val corner = dpF(34f)
        rect.set(inset, inset, width - inset, height - inset)

        val quantizedBlur = (14f + (smoothedRms * 6f).toInt())
        if (glowBlurFilter == null || quantizedBlur != lastBlurRadius) {
            lastBlurRadius = quantizedBlur
            glowBlurFilter = BlurMaskFilter(dpF(quantizedBlur), BlurMaskFilter.Blur.NORMAL)
        }
        borderPaint.shader = shader
        borderPaint.strokeWidth = outerStroke
        borderPaint.alpha = (glowAlpha * 165).toInt().coerceIn(0, 255)
        borderPaint.maskFilter = glowBlurFilter
        canvas.drawRoundRect(rect, corner, corner, borderPaint)

        innerPaint.shader = shader
        innerPaint.strokeWidth = innerStroke
        innerPaint.alpha = (glowAlpha * 240).toInt().coerceIn(0, 255)
        innerPaint.maskFilter = null
        canvas.drawRoundRect(rect, corner, corner, innerPaint)
    }

    private fun dpF(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
}

/**
 * Brief glowing cyan/gold tap pulse drawn at the exact (x, y) coordinates AURA taps.
 */
private class TapPulseView(context: Context) : View(context) {
    private var progress = 0f
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    fun play(onDone: () -> Unit) {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 460L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) = onDone()
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxR = min(width, height) / 2f
        val alpha = ((1f - progress) * 230).toInt().coerceIn(0, 255)

        ringPaint.color = Color.argb(alpha, 0, 229, 255)
        ringPaint.strokeWidth = maxR * 0.14f * (1f - progress * 0.5f)
        canvas.drawCircle(cx, cy, maxR * (0.28f + 0.65f * progress), ringPaint)

        dotPaint.color = Color.argb(alpha, 255, 255, 255)
        canvas.drawCircle(cx, cy, maxR * 0.24f * (1f - progress * 0.35f), dotPaint)
    }
}

/**
 * Compact 5-bar audio-reactive waveform indicator placed inside the live speech bubble.
 */
private class MiniWaveformView(context: Context) : View(context) {
    private var rms = 0f
    private var phase = 0f
    private var active = false
    private var animator: ValueAnimator? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF5C5C")
        strokeCap = Paint.Cap.ROUND
    }
    private val barRect = RectF()

    fun setState(isActive: Boolean, level: Float, colorHex: String) {
        active = isActive
        rms = level.coerceIn(0f, 1f)
        paint.color = Color.parseColor(colorHex)
        if (active) {
            animator?.let { if (it.isPaused) it.resume() else if (!it.isStarted) it.start() }
        } else {
            animator?.pause()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                if (active) {
                    phase += 0.22f
                    invalidate()
                } else {
                    pause()
                }
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bars = 5
        val gap = width / (bars * 2f)
        val barW = gap * 1.1f
        val cy = height / 2f
        for (i in 0 until bars) {
            val wave = 0.5f + 0.5f * sin(phase + i * 0.9f).toFloat()
            val amp = (0.24f + wave * (0.28f + rms * 0.48f)).coerceIn(0.2f, 0.96f)
            val halfH = (height * amp) / 2f
            val x = gap * 0.45f + i * (barW + gap * 0.72f)
            barRect.set(x, cy - halfH, x + barW, cy + halfH)
            canvas.drawRoundRect(barRect, barW / 2f, barW / 2f, paint)
        }
    }
}

/**
 * Custom Canvas View rendering a glowing, flickering, audio-reactive JARVIS orb.
 */
private class AuraFloatingOrbView(context: Context) : View(context) {

    private var phase = 0f
    private var targetRms = 0f
    private var smoothedRms = 0f
    private var mode = OrbMode.IDLE
    private var flickerSeed = 0
    private var animator: ValueAnimator? = null

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val arcRect = RectF()
    private val boltPath = Path()

    private val cyan = Color.parseColor("#00E5FF")
    private val deepCyan = Color.parseColor("#006D87")
    private val gold = Color.parseColor("#FFB300")
    private val whiteHot = Color.parseColor("#E6FBFF")
    private val obsidian = Color.parseColor("#040914")

    private val boltBlurFilter by lazy { BlurMaskFilter(dpF(2.8f), BlurMaskFilter.Blur.NORMAL) }
    private var idleFrameSkip = 0

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun setState(newMode: OrbMode, rms: Float) {
        mode = newMode
        targetRms = rms.coerceIn(0f, 1f)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1600L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                val isIdle = mode == OrbMode.IDLE && smoothedRms < 0.04f && targetRms < 0.04f
                if (isIdle) {
                    idleFrameSkip = (idleFrameSkip + 1) % 3
                    if (idleFrameSkip != 0) return@addUpdateListener
                }
                phase = (phase + if (isIdle) 0.08f else 0.05f) % (2f * PI.toFloat())
                val rate = if (targetRms > smoothedRms) 0.42f else 0.16f
                smoothedRms += (targetRms - smoothedRms) * rate
                flickerSeed++
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxR = min(width, height) / 2f

        val idlePulse = 0.5f + 0.5f * sin(phase * 2.0).toFloat()
        val modeBoost = when (mode) {
            OrbMode.IDLE -> 0.0f
            OrbMode.LISTENING -> 0.18f
            OrbMode.THINKING -> 0.16f
            OrbMode.SPEAKING -> 0.22f + 0.08f * idlePulse
            OrbMode.WORKING -> 0.15f + 0.05f * idlePulse
            OrbMode.RESULT -> 0.08f
        }
        val reactiveScale = (0.58f + modeBoost + smoothedRms * 0.26f).coerceIn(0.55f, 0.96f)
        val coreRadius = maxR * 0.42f * (0.85f + reactiveScale * 0.35f)
        val haloRadius = maxR * reactiveScale

        val primaryColor = when (mode) {
            OrbMode.SPEAKING -> gold
            OrbMode.RESULT -> Color.parseColor("#34D399")
            else -> cyan
        }
        val secondaryColor = when (mode) {
            OrbMode.SPEAKING -> cyan
            else -> gold
        }

        glowPaint.shader = RadialGradient(
            cx, cy, haloRadius.coerceAtLeast(1f),
            intArrayOf(
                withAlpha(primaryColor, (130 + smoothedRms * 110).toInt().coerceIn(85, 240)),
                withAlpha(deepCyan, (75 + smoothedRms * 80).toInt().coerceIn(45, 165)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, haloRadius, glowPaint)

        val showHeavyLightning = mode != OrbMode.IDLE || smoothedRms > 0.08f
        val boltCount = if (showHeavyLightning) 5 else 2
        val rng = Random(flickerSeed / 2)
        val arcBaseR = coreRadius * 1.18f + smoothedRms * maxR * 0.18f
        for (b in 0 until boltCount) {
            val startAngle = rng.nextFloat() * 360f
            val sweepDeg = 28f + rng.nextFloat() * 44f
            boltPath.reset()
            val segments = 6
            for (s in 0..segments) {
                val frac = s.toFloat() / segments
                val angRad = Math.toRadians((startAngle + sweepDeg * frac).toDouble())
                val jitter = if (s == 0 || s == segments) 0f else {
                    val amp = maxR * (if (showHeavyLightning) 0.11f + smoothedRms * 0.10f else 0.04f)
                    (rng.nextFloat() * 2f - 1f) * amp
                }
                val r = (arcBaseR + jitter).coerceIn(coreRadius * 0.9f, maxR * 0.94f)
                val px = cx + (cos(angRad) * r).toFloat()
                val py = cy + (sin(angRad) * r).toFloat()
                if (s == 0) boltPath.moveTo(px, py) else boltPath.lineTo(px, py)
            }
            val alpha = if (showHeavyLightning) (165 + rng.nextInt(85)) else (70 + rng.nextInt(45))
            boltPaint.color = withAlpha(if (b % 2 == 0) primaryColor else secondaryColor, alpha)
            boltPaint.strokeWidth = dpF(if (showHeavyLightning) 1.7f + smoothedRms * 1.3f else 1.0f)
            boltPaint.maskFilter = boltBlurFilter
            canvas.drawPath(boltPath, boltPaint)

            boltPaint.color = withAlpha(whiteHot, (alpha * 0.8f).toInt())
            boltPaint.strokeWidth = dpF(0.7f)
            boltPaint.maskFilter = null
            canvas.drawPath(boltPath, boltPaint)
        }

        val outerRingR = (coreRadius * 1.28f + smoothedRms * maxR * 0.08f).coerceAtMost(maxR * 0.9f)
        arcRect.set(cx - outerRingR, cy - outerRingR, cx + outerRingR, cy + outerRingR)
        val rotDeg = Math.toDegrees(phase.toDouble()).toFloat() * (if (mode == OrbMode.THINKING || mode == OrbMode.WORKING) 2.5f else 1.0f)
        ringPaint.maskFilter = null
        ringPaint.color = withAlpha(primaryColor, if (mode == OrbMode.IDLE) 140 else 230)
        ringPaint.strokeWidth = dpF(if (mode == OrbMode.IDLE) 1.7f else 2.4f)
        canvas.drawArc(arcRect, rotDeg, 78f, false, ringPaint)
        canvas.drawArc(arcRect, rotDeg + 120f, 64f, false, ringPaint)
        canvas.drawArc(arcRect, rotDeg + 235f, 82f, false, ringPaint)

        val midRingR = coreRadius * 1.08f
        arcRect.set(cx - midRingR, cy - midRingR, cx + midRingR, cy + midRingR)
        ringPaint.color = withAlpha(secondaryColor, if (mode == OrbMode.IDLE) 115 else 210)
        ringPaint.strokeWidth = dpF(1.5f)
        canvas.drawArc(arcRect, -rotDeg * 1.5f, 110f, false, ringPaint)
        canvas.drawArc(arcRect, -rotDeg * 1.5f + 185f, 95f, false, ringPaint)

        corePaint.shader = RadialGradient(
            cx, cy, coreRadius.coerceAtLeast(1f),
            intArrayOf(withAlpha(whiteHot, 240), withAlpha(primaryColor, 220), withAlpha(deepCyan, 235), obsidian),
            floatArrayOf(0f, 0.28f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreRadius, corePaint)

        ringPaint.color = withAlpha(whiteHot, (175 + smoothedRms * 80).toInt().coerceAtMost(255))
        ringPaint.strokeWidth = dpF(1.1f)
        canvas.drawCircle(cx, cy, coreRadius * 0.62f, ringPaint)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun dpF(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
}

class FloatingAssistantService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var edgeGlowView: EdgeGlowOverlayView? = null
    private var orbRootView: LinearLayout? = null
    private var orbView: AuraFloatingOrbView? = null
    private var bubbleCard: LinearLayout? = null
    private var waveformView: MiniWaveformView? = null
    private var bubbleTextView: TextView? = null
    private var bubbleActionBtn: TextView? = null
    private var bubbleHintView: TextView? = null
    private var panelView: View? = null
    private var orbParams: WindowManager.LayoutParams? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var panelStatusTextView: TextView? = null
    private var isExpanded = false
    private var observingState = false
    private val autoHideRunnable = Runnable {
        if (_orbMode.value == OrbMode.RESULT) {
            _orbMode.value = OrbMode.IDLE
            _orbStatusText.value = ""
            _showOpenChat.value = false
            _hintText.value = ""
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                removeViews()
                _isRunning.value = false
                _orbMode.value = OrbMode.IDLE
                _rmsLevel.value = 0f
                _orbStatusText.value = ""
                _showOpenChat.value = false
                _hintText.value = ""
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SUMMON_WAKE -> {
                if (!Settings.canDrawOverlays(this)) return START_NOT_STICKY
                startForegroundSafely()
                if (orbRootView == null) setupOverlay()
                _isRunning.value = true
                val msg = intent.getStringExtra(EXTRA_STATUS_TEXT).orEmpty()
                val modeName = intent.getStringExtra(EXTRA_ORB_MODE) ?: OrbMode.LISTENING.name
                val mode = runCatching { OrbMode.valueOf(modeName) }.getOrDefault(OrbMode.LISTENING)
                _orbMode.value = mode
                _orbStatusText.value = msg
                _showOpenChat.value = false
                _hintText.value = ""
                mainHandler.removeCallbacks(autoHideRunnable)
                observeReactiveState()
                return START_STICKY
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            _isRunning.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundSafely()
        if (orbRootView == null) setupOverlay()
        _isRunning.value = true
        observeReactiveState()
        return START_STICKY
    }

    private fun startForegroundSafely() {
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Overlay startForeground blocked by system", e)
            _isRunning.value = false
            stopSelf()
        }
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val closeOverlay = PendingIntent.getService(
            this, 1,
            Intent(this, FloatingAssistantService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("AURA AI Live Assistant")
            .setContentText("Edge glow & live orb ready for instant voice actions.")
            .setOngoing(true)
            .setContentIntent(openApp)
            .addAction(0, getString(R.string.action_close_bubble), closeOverlay)
            .build()
    }

    private fun overlayWindowType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupOverlay() {
        windowManager = getSystemService(WindowManager::class.java)
        val overlayType = overlayWindowType()

        // 1. Full-screen non-touchable animated edge glow overlay
        val glow = EdgeGlowOverlayView(this)
        val glowParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        edgeGlowView = glow
        runCatching { windowManager?.addView(glow, glowParams) }

        // 2. Floating bubble card (left of orb, mirrors the video layout cleanly) + orb on right
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EB060B15"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#9900E5FF"))
            }
            elevation = dp(10).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val wave = MiniWaveformView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(18)).apply {
                marginEnd = dp(8)
            }
            visibility = View.GONE
        }

        val bubbleTxt = TextView(this).apply {
            text = ""
            setTextColor(Color.parseColor("#F4FAFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxWidth = dp(215)
            maxLines = 4
        }

        topRow.addView(wave)
        topRow.addView(bubbleTxt)
        card.addView(topRow)

        val openChatBtn = TextView(this).apply {
            text = "Open chat"
            setTextColor(Color.parseColor("#FF7A59"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            visibility = View.GONE
            setPadding(0, dp(8), dp(8), dp(2))
            minimumHeight = dp(32)
            setOnClickListener {
                startActivity(Intent(this@FloatingAssistantService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(MainActivity.EXTRA_NAVIGATE_TO, "chat")
                })
            }
        }
        card.addView(openChatBtn)

        val hintTxt = TextView(this).apply {
            text = ""
            setTextColor(Color.parseColor("#8FA4BD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            visibility = View.GONE
            setPadding(0, dp(4), 0, 0)
        }
        card.addView(hintTxt)

        val orbSizePx = dp(76)
        val orb = AuraFloatingOrbView(this).apply {
            layoutParams = LinearLayout.LayoutParams(orbSizePx, orbSizePx)
            contentDescription = "AURA AI reactive floating orb"
        }

        root.addView(card)
        root.addView(orb)

        val screenW = resources.displayMetrics.widthPixels
        orbParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(10)
            y = (resources.displayMetrics.heightPixels * 0.14f).toInt()
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        orb.setOnTouchListener { _, event ->
            val lp = orbParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = lp.x
                    initialY = lp.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    // Since gravity is END, moving finger left increases x margin
                    val dx = (initialTouchX - event.rawX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (kotlin.math.abs(dx) > dp(6) || kotlin.math.abs(dy) > dp(6)) moved = true
                    lp.x = (initialX + dx).coerceIn(0, (screenW - orbSizePx).coerceAtLeast(0))
                    lp.y = (initialY + dy).coerceAtLeast(dp(20))
                    runCatching { windowManager?.updateViewLayout(root, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                    true
                }
                else -> false
            }
        }

        orbRootView = root
        orbView = orb
        bubbleCard = card
        waveformView = wave
        bubbleTextView = bubbleTxt
        bubbleActionBtn = openChatBtn
        bubbleHintView = hintTxt

        try {
            windowManager?.addView(root, orbParams)
        } catch (e: Exception) {
            Log.e(TAG, "Failed adding floating orb view", e)
            stopSelf()
        }
    }

    private fun spawnTapPulseOnUi(xPx: Int, yPx: Int) {
        val wm = windowManager ?: return
        val size = dp(52)
        val view = TapPulseView(this)
        val params = WindowManager.LayoutParams(
            size,
            size,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = xPx - size / 2
            y = yPx - size / 2
        }
        try {
            wm.addView(view, params)
            view.play {
                runCatching { wm.removeView(view) }
            }
        } catch (_: Exception) {
        }
    }

    private fun observeReactiveState() {
        if (observingState) return
        observingState = true

        serviceScope.launch {
            tapPulseFlow.collect { pair ->
                if (pair != null && orbRootView != null) {
                    spawnTapPulseOnUi(pair.first, pair.second)
                    _tapPulseFlow.value = null
                }
            }
        }
        serviceScope.launch {
            orbMode.collect { mode ->
                orbView?.setState(mode, _rmsLevel.value)
                edgeGlowView?.setState(mode, _rmsLevel.value)

                val showWave = mode == OrbMode.LISTENING
                waveformView?.visibility = if (showWave) View.VISIBLE else View.GONE
                waveformView?.setState(
                    isActive = showWave,
                    level = _rmsLevel.value,
                    colorHex = if (mode == OrbMode.LISTENING) "#FF5C70" else "#00E5FF"
                )

                bubbleCard?.background = GradientDrawable().apply {
                    setColor(Color.parseColor("#EB060B15"))
                    cornerRadius = dp(20).toFloat()
                    val stroke = when (mode) {
                        OrbMode.SPEAKING -> "#CCB38000"
                        OrbMode.LISTENING -> "#EEFF5C70"
                        OrbMode.WORKING -> "#CCFFB300"
                        OrbMode.RESULT -> "#CC34D399"
                        else -> "#9900E5FF"
                    }
                    setStroke(dp(1), Color.parseColor(stroke))
                }

                mainHandler.removeCallbacks(autoHideRunnable)
                if (mode == OrbMode.RESULT) {
                    mainHandler.postDelayed(autoHideRunnable, 6500L)
                }
            }
        }
        serviceScope.launch {
            rmsLevel.collect { rms ->
                orbView?.setState(_orbMode.value, rms)
                edgeGlowView?.setState(_orbMode.value, rms)
                waveformView?.setState(
                    isActive = _orbMode.value == OrbMode.LISTENING,
                    level = rms,
                    colorHex = "#FF5C70"
                )
            }
        }
        serviceScope.launch {
            orbStatusText.collect { text ->
                bubbleCard?.let { card ->
                    if (text.isBlank() && _orbMode.value == OrbMode.IDLE) {
                        card.visibility = View.GONE
                    } else if (text.isNotBlank()) {
                        bubbleTextView?.text = text
                        card.visibility = View.VISIBLE
                    }
                }
                if (text.isNotBlank()) panelStatusTextView?.text = text
            }
        }
        serviceScope.launch {
            showOpenChat.collect { show ->
                bubbleActionBtn?.visibility = if (show) View.VISIBLE else View.GONE
            }
        }
        serviceScope.launch {
            hintText.collect { hint ->
                bubbleHintView?.let {
                    if (hint.isBlank()) {
                        it.visibility = View.GONE
                    } else {
                        it.text = hint
                        it.visibility = View.VISIBLE
                    }
                }
            }
        }
    }

    private fun togglePanel() {
        if (isExpanded) hidePanel() else showPanel()
    }

    private fun showPanel() {
        if (panelView != null) return
        panelParams = WindowManager.LayoutParams(
            dp(304),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            y = dp(100)
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F503060C"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.parseColor("#00E5FF"))
            }
            elevation = dp(12).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "AURA AI CORE"
            setTextColor(Color.parseColor("#00E5FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val minBtn = makeSmallChip("Min") { hidePanel() }
        val closeBtn = makeSmallChip("Close") {
            removeViews()
            _isRunning.value = false
            stopSelf()
        }
        header.addView(title)
        header.addView(minBtn)
        header.addView(closeBtn)
        container.addView(header)

        panelStatusTextView = TextView(this).apply {
            text = _orbStatusText.value.ifBlank { "Ready — say \"Aura\" or enter a goal" }
            setTextColor(Color.parseColor("#B5C8DC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(6), 0, dp(10))
        }
        container.addView(panelStatusTextView)

        val input = EditText(this).apply {
            hint = "Tell AURA what to do..."
            setHintTextColor(Color.parseColor("#6D829E"))
            setTextColor(Color.parseColor("#F2F7FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            inputType = InputType.TYPE_CLASS_TEXT
            maxLines = 1
            isSingleLine = true
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0E1A2C"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#243E5C"))
            }
            setOnEditorActionListener { v, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND ||
                    actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                ) {
                    val cmd = v.text?.toString()?.trim().orEmpty()
                    if (cmd.isNotEmpty()) {
                        v.text = ""
                        _orbMode.value = OrbMode.WORKING
                        _orbStatusText.value = "\"$cmd\""
                        serviceScope.launch(Dispatchers.IO) {
                            AuraContainer.getOrInit(applicationContext).taskExecutor.startAutonomousTask(cmd)
                        }
                        hidePanel()
                    }
                    true
                } else {
                    false
                }
            }
        }
        container.addView(input)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        val micBtn = Button(this).apply {
            text = "Mic"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#7C5CFF"))
                cornerRadius = dp(24).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                val cb = onMicAction
                if (cb != null) {
                    cb()
                } else {
                    startActivity(Intent(this@FloatingAssistantService, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        putExtra(MainActivity.EXTRA_NAVIGATE_TO, "voice")
                    })
                }
                hidePanel()
            }
        }
        val stopBtn = Button(this).apply {
            text = "Stop"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF5CA8"))
                cornerRadius = dp(24).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6); marginEnd = dp(6) }
            setOnClickListener {
                onStopAction?.invoke() ?: AuraContainer.getOrNull()?.voiceEngine?.stopAllImmediately()
                _orbMode.value = OrbMode.IDLE
                _orbStatusText.value = "Stopped"
                hidePanel()
            }
        }
        val openAppBtn = Button(this).apply {
            text = "Open"
            setTextColor(Color.parseColor("#041028"))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#22D3EE"))
                cornerRadius = dp(24).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) }
            setOnClickListener {
                hidePanel()
                startActivity(Intent(this@FloatingAssistantService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(MainActivity.EXTRA_NAVIGATE_TO, "home")
                })
            }
        }
        actions.addView(micBtn)
        actions.addView(stopBtn)
        actions.addView(openAppBtn)
        container.addView(actions)

        panelView = container
        isExpanded = true
        runCatching { windowManager?.addView(container, panelParams) }
    }

    private fun makeSmallChip(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.parseColor("#AAB6DB"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        gravity = Gravity.CENTER
        minimumWidth = dp(48)
        minimumHeight = dp(48)
        setPadding(dp(8), dp(6), dp(8), dp(6))
        setOnClickListener { onClick() }
    }

    private fun hidePanel() {
        panelView?.let { runCatching { windowManager?.removeView(it) } }
        panelView = null
        panelStatusTextView = null
        isExpanded = false
    }

    private fun removeViews() {
        mainHandler.removeCallbacks(autoHideRunnable)
        hidePanel()
        edgeGlowView?.let { runCatching { windowManager?.removeView(it) } }
        edgeGlowView = null
        orbRootView?.let { runCatching { windowManager?.removeView(it) } }
        orbRootView = null
        orbView = null
        bubbleCard = null
        waveformView = null
        bubbleTextView = null
        bubbleActionBtn = null
        bubbleHintView = null
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_overlay),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_overlay_desc)
            }
            nm?.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        removeViews()
        _isRunning.value = false
        _orbMode.value = OrbMode.IDLE
        _rmsLevel.value = 0f
        _orbStatusText.value = ""
        _showOpenChat.value = false
        _hintText.value = ""
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.aura.overlay.START"
        const val ACTION_STOP = "com.example.aura.overlay.STOP"
        const val ACTION_SUMMON_WAKE = "com.example.aura.overlay.SUMMON_WAKE"
        private const val EXTRA_STATUS_TEXT = "extra_status_text"
        private const val EXTRA_ORB_MODE = "extra_orb_mode"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _rmsLevel = MutableStateFlow(0f)
        val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

        private val _orbMode = MutableStateFlow(OrbMode.IDLE)
        val orbMode: StateFlow<OrbMode> = _orbMode.asStateFlow()

        private val _orbStatusText = MutableStateFlow("")
        val orbStatusText: StateFlow<String> = _orbStatusText.asStateFlow()

        private val _showOpenChat = MutableStateFlow(false)
        val showOpenChat: StateFlow<Boolean> = _showOpenChat.asStateFlow()

        private val _hintText = MutableStateFlow("")
        val hintText: StateFlow<String> = _hintText.asStateFlow()

        private val _tapPulseFlow = MutableStateFlow<Pair<Int, Int>?>(null)
        val tapPulseFlow: StateFlow<Pair<Int, Int>?> = _tapPulseFlow.asStateFlow()

        @Volatile
        var onMicAction: (() -> Unit)? = null

        @Volatile
        var onStopAction: (() -> Unit)? = null

        fun updateRmsLevel(level: Float) {
            _rmsLevel.value = level.coerceIn(0f, 1f)
        }

        fun setOrbMode(mode: OrbMode) {
            _orbMode.value = mode
        }

        fun updateStatusText(text: String) {
            _orbStatusText.value = text
        }

        fun showLiveResult(text: String, hint: String = "Say \"Aura\" for the next thing...") {
            _orbMode.value = OrbMode.RESULT
            _orbStatusText.value = text
            _showOpenChat.value = true
            _hintText.value = hint
        }

        fun showLiveAction(text: String, mode: OrbMode = OrbMode.WORKING) {
            _orbMode.value = mode
            _orbStatusText.value = text
            _showOpenChat.value = false
            _hintText.value = ""
        }

        fun showTapPulse(xPx: Int, yPx: Int) {
            if (_isRunning.value) {
                _tapPulseFlow.value = xPx to yPx
            }
        }

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, FloatingAssistantService::class.java).apply {
                    action = ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure { Log.w(TAG, "Unable to start overlay service: ${it.message}") }
        }

        fun summonForWake(context: Context, statusText: String, mode: OrbMode = OrbMode.LISTENING) {
            if (!Settings.canDrawOverlays(context)) return
            runCatching {
                val intent = Intent(context, FloatingAssistantService::class.java).apply {
                    action = ACTION_SUMMON_WAKE
                    putExtra(EXTRA_STATUS_TEXT, statusText)
                    putExtra(EXTRA_ORB_MODE, mode.name)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure { Log.w(TAG, "Unable to summon wake overlay: ${it.message}") }
        }

        fun stop(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, FloatingAssistantService::class.java).apply {
                        action = ACTION_STOP
                    }
                )
            }.onFailure {
                runCatching { context.stopService(Intent(context, FloatingAssistantService::class.java)) }
            }
        }
    }
}

package com.nextqubit.nexiris.control

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.edit
import com.nextqubit.nexiris.control.FloatingCounter.Level
import kotlin.math.abs

/**
 * The floating counter: a small glass card with the Nexiris "iris" orb and the count.
 * - Drag it anywhere; it stays where you leave it (saved between sessions).
 * - Tap it to shrink to just the orb, tap again to open it.
 * - The orb is calm teal-green, turns amber as the session gets long, red and sleepy past your limit.
 *   It pops when a new item is counted and flashes red on an ad.
 * Only the card itself takes touches; everything around it goes to the app underneath.
 */
class CounterBubble(private val service: AccessibilityService) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private val prefs = service.getSharedPreferences("counter_bubble", Context.MODE_PRIVATE)

    private var root: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private lateinit var orb: OrbView
    private lateinit var count: TextView
    private lateinit var unit: TextView
    private lateinit var detail: TextView
    private lateinit var textColumn: LinearLayout
    private var lastCount = -1
    private var lastAd = false

    private var collapsed: Boolean
        get() = prefs.getBoolean(KEY_COLLAPSED, false)
        set(v) = prefs.edit { putBoolean(KEY_COLLAPSED, v) }

    val isShowing: Boolean get() = root != null

    fun show(d: FloatingCounter.Display) {
        if (root == null) create()
        orb.level = d.level
        orb.isAd = d.isAd
        count.text = d.reels.toString()
        unit.text = d.unitText()
        detail.text = listOfNotNull(d.time(), d.label).joinToString(" · ")
        root?.contentDescription = "Nexiris counter: ${d.text()}. Tap to shrink, drag to move."
        if (lastCount >= 0 && d.reels > lastCount) pop()
        if (d.isAd && !lastAd) flash()
        lastCount = d.reels
        lastAd = d.isAd
    }

    fun hide() {
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        lastCount = -1
        lastAd = false
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun create() {
        orb = OrbView(service)
        count = text(22f, Color.WHITE, bold = true)
        unit = text(12f, 0xCCFFFFFF.toInt()).apply { setPadding(dp(4), 0, 0, dp(3)) }
        detail = text(11f, 0xB3FFFFFF.toInt()).apply { maxLines = 1 }

        val countRow = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            addView(count)
            addView(unit)
        }
        textColumn = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(4), 0)
            addView(countRow)
            addView(detail)
        }
        val card = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(12), dp(8))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xE61B262B.toInt(), 0xE60C1316.toInt()),
            ).apply {
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), 0x33FFFFFF)
            }
            elevation = dp(6).toFloat()
            addView(orb, LinearLayout.LayoutParams(dp(40), dp(40)))
            addView(textColumn)
        }
        applyCollapsed(card)

        val metrics = service.resources.displayMetrics
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt(KEY_X, metrics.widthPixels / 2 - dp(70))
            y = prefs.getInt(KEY_Y, dp(44))
        }
        card.setOnTouchListener(DragListener(card, p))
        runCatching { wm.addView(card, p) }.onSuccess {
            root = card
            params = p
        }
    }

    private fun applyCollapsed(card: View) {
        textColumn.visibility = if (collapsed) View.GONE else View.VISIBLE
        card.setPadding(dp(8), dp(8), if (collapsed) dp(8) else dp(12), dp(8))
    }

    /** Moves the card with your finger; a touch that barely moves is a tap (shrink / open). */
    private inner class DragListener(private val card: View, private val p: WindowManager.LayoutParams) : View.OnTouchListener {
        private val slop = ViewConfiguration.get(service).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startX = p.x; startY = p.y
                    dragging = false
                    card.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).start()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        val m = service.resources.displayMetrics
                        p.x = (startX + dx.toInt()).coerceIn(0, (m.widthPixels - card.width).coerceAtLeast(0))
                        p.y = (startY + dy.toInt()).coerceIn(0, (m.heightPixels - card.height).coerceAtLeast(0))
                        runCatching { wm.updateViewLayout(card, p) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    card.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    if (dragging) {
                        prefs.edit { putInt(KEY_X, p.x); putInt(KEY_Y, p.y) }
                    } else if (e.actionMasked == MotionEvent.ACTION_UP) {
                        collapsed = !collapsed
                        applyCollapsed(card)
                        v.performClick()
                    }
                }
            }
            return true
        }
    }

    private fun pop() {
        orb.animate().cancel()
        orb.scaleX = 1.25f
        orb.scaleY = 1.25f
        orb.animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(OvershootInterpolator(3f)).start()
    }

    private fun flash() {
        val card = root ?: return
        val bg = card.background as? GradientDrawable ?: return
        bg.setStroke(dp(2), AD_RED)
        card.postDelayed({ if (root === card) bg.setStroke(dp(1), 0x33FFFFFF) }, 900)
    }

    private fun text(sizeSp: Float, color: Int, bold: Boolean = false) = TextView(service).apply {
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        includeFontPadding = false
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }

    private fun dp(v: Int) = (v * service.resources.displayMetrics.density).toInt()

    /** The iris: a glowing coloured ring with a pupil and a glint; eyelids droop when tired. */
    private class OrbView(context: Context) : View(context) {
        var level: Level = Level.CALM
            set(v) { if (field != v) { field = v; invalidate() } }
        var isAd: Boolean = false
            set(v) { if (field != v) { field = v; invalidate() } }

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val oval = RectF()

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(width, height) / 2f
            if (r <= 1f) return
            val color = when {
                isAd -> AD_RED
                level == Level.TIRED -> 0xFFFF6B5E.toInt()
                level == Level.WARM -> 0xFFFFB547.toInt()
                else -> 0xFF2FD6A3.toInt()
            }
            // Soft glow
            paint.shader = RadialGradient(cx, cy, r, intArrayOf(color and 0x66FFFFFF, Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, r, paint)
            // Iris
            paint.shader = RadialGradient(cx, cy, r * 0.78f, intArrayOf(Color.WHITE, color, darker(color)), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, r * 0.78f, paint)
            paint.shader = null
            // Pupil and glint
            paint.color = 0xFF0C1316.toInt()
            canvas.drawCircle(cx, cy, r * 0.3f, paint)
            paint.color = 0xE6FFFFFF.toInt()
            canvas.drawCircle(cx - r * 0.12f, cy - r * 0.14f, r * 0.09f, paint)
            // Sleepy lid when tired
            if (level == Level.TIRED && !isAd) {
                paint.color = 0xFF1B262B.toInt()
                oval.set(cx - r * 0.82f, cy - r * 0.82f, cx + r * 0.82f, cy + r * 0.82f)
                canvas.drawArc(oval, 180f, 180f, true, paint)
                paint.color = color
                paint.strokeWidth = r * 0.08f
                canvas.drawLine(cx - r * 0.82f, cy, cx + r * 0.82f, cy, paint)
            }
        }

        private fun darker(c: Int): Int =
            Color.rgb((Color.red(c) * 0.55f).toInt(), (Color.green(c) * 0.55f).toInt(), (Color.blue(c) * 0.55f).toInt())
    }

    private companion object {
        const val KEY_X = "x"
        const val KEY_Y = "y"
        const val KEY_COLLAPSED = "collapsed"
        const val AD_RED = 0xFFFF4D5E.toInt()
    }
}

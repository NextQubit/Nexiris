package com.nextqubit.nexiris.control

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Draws Nexiris's pause screen and one-tap prompts on top of Instagram/YouTube.
 * Uses the Accessibility service's own overlay window type, so no "display over other apps"
 * permission is needed. Plain Views (not Compose) keep this small and robust inside a service.
 */
class OverlayController(private val service: AccessibilityService) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private val audio = service.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var pause: View? = null
    private var prompt: View? = null
    private var counter: TextView? = null
    private var focus: AudioFocusRequest? = null

    val isPauseShowing: Boolean get() = pause != null

    /** Full-screen soft block: [onContinue] and [onClose] are both always offered. */
    fun showPause(title: String, message: String, onContinue: () -> Unit, onClose: () -> Unit) {
        if (pause != null) return
        val card = card().apply {
            addView(text("⏸", 40f, Color.WHITE, center = true))
            addView(text(title, 22f, Color.WHITE, bold = true, center = true).padded(top = 8))
            addView(text(message, 16f, 0xCCFFFFFF.toInt(), center = true).padded(top = 8, bottom = 20))
            addView(button("Close", filled = true) { dismissPause(); onClose() })
            addView(button("Continue 5 min", filled = false) { dismissPause(); onContinue() }.padded(top = 8))
        }
        val root = FrameLayout(service).apply {
            setBackgroundColor(0xE6101418.toInt())
            addView(card, FrameLayout.LayoutParams(dp(320), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }
        val params = layout(fullScreen = true)
        runCatching { wm.addView(root, params) }.onSuccess {
            pause = root
            pausePlayback()
        }
    }

    /** A small card at the bottom with one-tap answers; disappears by itself if ignored. */
    fun showChoices(question: String, options: List<String>, autoDismissMs: Long = 10_000, onPick: (Int) -> Unit) {
        dismissPrompt()
        val row = LinearLayout(service).apply { orientation = LinearLayout.VERTICAL }
        options.forEachIndexed { i, label ->
            row.addView(button(label, filled = i == 0) { dismissPrompt(); onPick(i) }.padded(top = if (i == 0) 0 else 6))
        }
        val card = card().apply {
            addView(text(question, 16f, Color.WHITE, bold = true).padded(bottom = 12))
            addView(row)
            addView(text("Not now", 13f, 0x99FFFFFF.toInt(), center = true).padded(top = 10).apply {
                setOnClickListener { dismissPrompt() }
            })
        }
        val root = FrameLayout(service).apply {
            addView(card, FrameLayout.LayoutParams(dp(300), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(96)
            })
        }
        runCatching { wm.addView(root, layout(fullScreen = false)) }.onSuccess {
            prompt = root
            handler.postDelayed({ if (prompt === root) dismissPrompt() }, autoDismissMs)
        }
    }

    /** A small see-through pill at the top. Taps go straight through to the app underneath. */
    fun showCounter(s: String) {
        counter?.let {
            it.text = s
            return
        }
        val pill = text(s, 13f, Color.WHITE, bold = true).apply {
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0x99000000.toInt())
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(44)
        }
        runCatching { wm.addView(pill, params) }.onSuccess { counter = pill }
    }

    fun hideCounter() {
        counter?.let { runCatching { wm.removeView(it) } }
        counter = null
    }

    fun dismissAll() {
        dismissPause()
        dismissPrompt()
        hideCounter()
    }

    private fun dismissPause() {
        pause?.let { runCatching { wm.removeView(it) } }
        pause = null
        resumeAudioFocus()
    }

    private fun dismissPrompt() {
        prompt?.let { runCatching { wm.removeView(it) } }
        prompt = null
    }

    /** Asking for audio focus makes Instagram/YouTube pause (or duck) the reel under the pause screen. */
    private fun pausePlayback() {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        focus = request
        audio.requestAudioFocus(request)
    }

    private fun resumeAudioFocus() {
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }

    private fun layout(fullScreen: Boolean) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        if (fullScreen) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        if (fullScreen) {
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        },
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = if (fullScreen) Gravity.CENTER else Gravity.BOTTOM }

    private fun card() = LinearLayout(service).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(24), dp(24), dp(24), dp(20))
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF6A1B9A.toInt(), 0xFF00838F.toInt()),
        ).apply { cornerRadius = dp(28).toFloat() }
        elevation = dp(8).toFloat()
    }

    private fun text(s: String, sizeSp: Float, color: Int, bold: Boolean = false, center: Boolean = false) =
        TextView(service).apply {
            text = s
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            if (center) gravity = Gravity.CENTER_HORIZONTAL
        }

    private fun button(label: String, filled: Boolean, onClick: () -> Unit) = Button(service).apply {
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        setTextColor(if (filled) 0xFF0C1316.toInt() else Color.WHITE)
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            if (filled) setColor(Color.WHITE) else {
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), Color.WHITE)
            }
        }
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48))
    }

    private fun <V : View> V.padded(top: Int = 0, bottom: Int = 0): V = apply {
        val lp = (layoutParams as? LinearLayout.LayoutParams)
            ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(top)
        lp.bottomMargin = dp(bottom)
        layoutParams = lp
    }

    private fun dp(v: Int) = (v * service.resources.displayMetrics.density).toInt()
}

package com.example.phonepad

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

/**
 * Tombol di layar: bulat (A/B/X/Y) atau pil (L1/R1/Start/dst).
 * Kalau [accent] diisi, tombol berwarna (seperti A hijau, B merah di controller sungguhan).
 */
class PadButtonView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var label: String = ""
        set(value) {
            field = value
            invalidate()
        }

    var round: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    /** Warna aksen tombol. 0 = netral (abu-abu). */
    var accent: Int = 0
        set(value) {
            field = value
            invalidate()
        }

    /** Dipanggil saat tombol ditekan (true) atau dilepas (false). */
    var onChange: ((Boolean) -> Unit)? = null

    /** Kalau true, tombol bertindak sebagai saklar: ketuk sekali = ON, ketuk lagi = OFF. */
    var toggle: Boolean = false

    private var down = false
    private val density = resources.displayMetrics.density

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(0x66, 0, 0, 0)
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val rect = RectF()
    private var idleShader: Shader? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        idleShader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            Palette.SURFACE_HI, Palette.SURFACE, Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val tint = if (accent != 0) accent else Palette.ACCENT
        val margin = 4f * density // ruang untuk bayangan dan cahaya

        canvas.save()
        if (down) canvas.scale(0.95f, 0.95f, width / 2f, height / 2f)

        rect.set(margin, margin, width - margin, height - margin)
        val radius = if (round) min(rect.width(), rect.height()) / 2f else rect.height() / 2f

        // Bayangan lembut di bawah tombol
        canvas.save()
        canvas.translate(0f, 2f * density)
        canvas.drawRoundRect(rect, radius, radius, shadow)
        canvas.restore()

        // Cahaya di sekeliling tombol saat ditekan
        if (down) {
            val g = 1.5f * density
            glow.color = Palette.withAlpha(tint, 0x77)
            rect.inset(-g, -g)
            canvas.drawRoundRect(rect, radius + g, radius + g, glow)
            rect.inset(g, g)
        }

        // Isi tombol
        when {
            down -> {
                fill.shader = null
                fill.color = tint
            }
            accent != 0 -> {
                fill.shader = null
                fill.color = Palette.mix(Palette.SURFACE, accent, 0.18f)
            }
            else -> fill.shader = idleShader
        }
        canvas.drawRoundRect(rect, radius, radius, fill)
        fill.shader = null

        // Garis tepi
        ring.color = when {
            down -> Palette.mix(tint, Color.WHITE, 0.35f)
            accent != 0 -> accent
            else -> Palette.OUTLINE
        }
        canvas.drawRoundRect(rect, radius, radius, ring)

        // Label
        text.color = when {
            down -> Palette.ON_ACCENT
            accent != 0 -> accent
            else -> Palette.TEXT
        }
        text.textSize = (if (round) 0.42f else 0.40f) * min(width, height)
        val baseline = height / 2f - (text.descent() + text.ascent()) / 2f
        canvas.drawText(label, width / 2f, baseline, text)

        canvas.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (toggle) {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) setDown(!down)
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> setDown(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> setDown(false)
        }
        return true
    }

    override fun onDetachedFromWindow() {
        setDown(false)
        super.onDetachedFromWindow()
    }

    private fun setDown(value: Boolean) {
        if (value == down) return
        down = value
        if (value) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        invalidate()
        onChange?.invoke(value)
    }
}

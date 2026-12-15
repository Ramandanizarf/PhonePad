package com.example.phonepad

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

/** Joystick analog. Mengirim posisi (x, y) dalam rentang -1..1; y positif = ke bawah. */
class JoystickView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onMove: ((Float, Float) -> Unit)? = null

    private var nx = 0f
    private var ny = 0f
    private var active = false

    private val density = resources.displayMetrics.density

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Palette.OUTLINE
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = Color.argb(0x28, 255, 255, 255)
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.withAlpha(Palette.TEXT_DIM, 0x99)
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(0x77, 0, 0, 0)
    }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knobRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }

    private var baseShader: Shader? = null
    private var knobShader: Shader? = null

    private val cx get() = width / 2f
    private val cy get() = height / 2f
    private val baseR get() = min(width, height) / 2f - ringPaint.strokeWidth
    private val knobR get() = baseR * 0.36f
    private val travel get() = baseR - knobR

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val r = min(w, h) / 2f - ringPaint.strokeWidth
        baseShader = RadialGradient(
            w / 2f, h / 2f, r,
            intArrayOf(Palette.SURFACE_HI, Palette.SURFACE, Palette.SURFACE_LO),
            floatArrayOf(0f, 0.7f, 1f),
            Shader.TileMode.CLAMP
        )
        // Pusatnya digeser ke kiri-atas supaya terlihat ada pantulan cahaya.
        // Titik (0, 0) = tengah knob, karena canvas digeser saat menggambar knob.
        val k = r * 0.36f
        knobShader = RadialGradient(
            -k * 0.3f, -k * 0.35f, k * 1.35f,
            intArrayOf(0xFFF3F6FC.toInt(), 0xFFB4BFD3.toInt(), 0xFF6F7C93.toInt()),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val r = baseR

        // Alas stik
        basePaint.shader = baseShader
        canvas.drawCircle(cx, cy, r, basePaint)
        basePaint.shader = null
        canvas.drawCircle(cx, cy, r, ringPaint)
        canvas.drawCircle(cx, cy, travel, guidePaint)

        // Penanda empat arah
        val tickR = 2f * density
        val tickAt = r * 0.88f
        canvas.drawCircle(cx, cy - tickAt, tickR, tickPaint)
        canvas.drawCircle(cx, cy + tickAt, tickR, tickPaint)
        canvas.drawCircle(cx - tickAt, cy, tickR, tickPaint)
        canvas.drawCircle(cx + tickAt, cy, tickR, tickPaint)

        // Knob
        val kx = cx + nx * travel
        val ky = cy + ny * travel
        val k = knobR

        canvas.save()
        canvas.translate(kx, ky)

        canvas.drawCircle(0f, 3f * density, k, shadowPaint)
        if (active) {
            glowPaint.color = Palette.withAlpha(Palette.ACCENT, 0x88)
            canvas.drawCircle(0f, 0f, k + 2f * density, glowPaint)
        }
        knobPaint.shader = knobShader
        canvas.drawCircle(0f, 0f, k, knobPaint)
        knobPaint.shader = null
        knobRing.color = if (active) Palette.ACCENT else Color.argb(0x66, 255, 255, 255)
        canvas.drawCircle(0f, 0f, k, knobRing)

        canvas.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                var dx = (e.x - cx) / travel
                var dy = (e.y - cy) / travel
                val len = hypot(dx, dy)
                if (len > 1f) {
                    dx /= len
                    dy /= len
                }
                update(dx, dy, true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> update(0f, 0f, false)
        }
        return true
    }

    override fun onDetachedFromWindow() {
        update(0f, 0f, false)
        super.onDetachedFromWindow()
    }

    private fun update(x: Float, y: Float, isActive: Boolean) {
        nx = x
        ny = y
        active = isActive
        invalidate()
        onMove?.invoke(x, y)
    }
}

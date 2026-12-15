package com.example.phonepad

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

/**
 * Trackpad layar penuh untuk mode kursor.
 *  - Geser jari          = gerakkan kursor
 *  - Ketuk satu jari     = klik kiri
 *  - Ketuk dua jari      = klik kanan
 *  - Tahan lalu geser    = seret (tombol kiri ditahan)
 */
class TrackpadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** Gerakan relatif dalam piksel layar HP. */
    var onMove: ((Float, Float) -> Unit)? = null

    /** true saat jari pertama menyentuh, false saat semua jari sudah terangkat. */
    var onTouching: ((Boolean) -> Unit)? = null

    /** Klik singkat: 0 = kiri, 1 = kanan. */
    var onMouseClick: ((Int) -> Unit)? = null

    /** Seret: true = tombol kiri mulai ditahan, false = dilepas. */
    var onHold: ((Boolean) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val slop = 12f * density
    private val handler = Handler(Looper.getMainLooper())

    private var lastX = 0f
    private var lastY = 0f
    private var downTime = 0L
    private var moved = 0f
    private var maxPointers = 1
    private var touching = false
    private var holding = false

    private val startHold = Runnable {
        holding = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onHold?.invoke(true)
        invalidate()
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2f * density
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(0x2E, 255, 255, 255)
    }
    private val touchPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.withAlpha(Palette.TEXT_DIM, 0x66)
        textAlign = Paint.Align.CENTER
        textSize = 18f * density
        isFakeBoldText = true
    }
    private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.TEXT_DIM
        textAlign = Paint.Align.CENTER
        textSize = 10f * density
    }

    private val rect = RectF()
    private val shape = Path()
    private var dots = FloatArray(0)
    private var shader: Shader? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val inset = stroke.strokeWidth
        rect.set(inset, inset, w - inset, h - inset)
        val radius = 14f * density
        shape.reset()
        shape.addRoundRect(rect, radius, radius, Path.Direction.CW)

        // Titik-titik halus sebagai tekstur permukaan trackpad
        val step = 16f * density
        val points = ArrayList<Float>()
        var y = step
        while (y < h) {
            var x = step
            while (x < w) {
                points.add(x)
                points.add(y)
                x += step
            }
            y += step
        }
        dots = points.toFloatArray()

        shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            Palette.SURFACE, Palette.SURFACE_LO, Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        fill.shader = shader
        canvas.drawPath(shape, fill)
        fill.shader = null

        canvas.save()
        canvas.clipPath(shape)
        canvas.drawPoints(dots, dotPaint)
        if (touching) {
            touchPaint.color = Palette.withAlpha(Palette.ACCENT, if (holding) 0xAA else 0x55)
            canvas.drawCircle(lastX, lastY, (if (holding) 26f else 18f) * density, touchPaint)
        }
        canvas.restore()

        stroke.color = if (touching) Palette.ACCENT else Palette.OUTLINE
        canvas.drawPath(shape, stroke)

        canvas.drawText("MODE KURSOR", width / 2f, height / 2f, title)
        canvas.drawText(
            "Geser = kursor  ·  Ketuk = klik  ·  Ketuk 2 jari = klik kanan  ·  Tahan = seret",
            width / 2f, height - 14f * density, hint
        )
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                lastX = e.x
                lastY = e.y
                downTime = e.eventTime
                moved = 0f
                maxPointers = 1
                holding = false
                touching = true
                handler.postDelayed(startHold, HOLD_MS)
                onTouching?.invoke(true)
                invalidate()
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                maxPointers = maxOf(maxPointers, e.pointerCount)
                handler.removeCallbacks(startHold)
            }
            MotionEvent.ACTION_POINTER_UP -> {
                // Samakan posisi acuan dengan jari yang masih menyentuh supaya kursor tidak melompat
                val remaining = if (e.actionIndex == 0) 1 else 0
                lastX = e.getX(remaining)
                lastY = e.getY(remaining)
            }
            MotionEvent.ACTION_MOVE -> {
                val x = e.getX(0)
                val y = e.getY(0)
                val dx = x - lastX
                val dy = y - lastY
                lastX = x
                lastY = y
                moved += hypot(dx, dy)
                if (!holding && moved > slop) handler.removeCallbacks(startHold)
                onMove?.invoke(dx, dy)
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(startHold)
                val wasHolding = holding
                val quick = e.eventTime - downTime < TAP_MS
                val still = moved < slop
                touching = false
                holding = false
                // Urutan penting: onTouching(false) dulu, supaya jadwal "kembali ke tombol"
                // dari klik/seret (lebih cepat) menimpa jadwal dari jari terangkat.
                onTouching?.invoke(false)
                if (wasHolding) {
                    onHold?.invoke(false)
                } else if (quick && still) {
                    onMouseClick?.invoke(if (maxPointers >= 2) 1 else 0)
                }
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(startHold)
                val wasHolding = holding
                touching = false
                holding = false
                onTouching?.invoke(false)
                if (wasHolding) onHold?.invoke(false)
                invalidate()
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(startHold)
        super.onDetachedFromWindow()
    }

    private companion object {
        const val HOLD_MS = 380L // tahan sepanjang ini tanpa bergeser = mulai seret
        const val TAP_MS = 220L  // ketuk lebih singkat dari ini dianggap klik
    }
}
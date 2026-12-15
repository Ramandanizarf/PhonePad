package com.example.phonepad

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

/**
 * D-pad bentuk plus. Mengirim nilai hat: 0 = netral, 1 = atas, 2 = atas-kanan, 3 = kanan,
 * 4 = bawah-kanan, 5 = bawah, 6 = bawah-kiri, 7 = kiri, 8 = atas-kiri.
 */
class DpadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onHat: ((Int) -> Unit)? = null

    private var hat = 0
    private val density = resources.displayMetrics.density

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = Palette.OUTLINE
    }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(0x66, 0, 0, 0)
    }
    private val highlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.withAlpha(Palette.ACCENT, 0xCC)
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dimple = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.withAlpha(Palette.SURFACE_LO, 0xAA)
    }

    private val cross = Path()
    private val arrow = Path()
    private var shader: Shader? = null

    private var cx = 0f
    private var cy = 0f
    private var span = 0f // panjang total satu sisi plus
    private var arm = 0f  // tebal satu lengan

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val margin = 4f * density
        span = min(w, h) - 2 * margin
        arm = span / 3f
        cx = w / 2f
        cy = h / 2f
        val r = arm * 0.28f

        cross.reset()
        cross.addRoundRect(
            RectF(cx - arm / 2, cy - span / 2, cx + arm / 2, cy + span / 2),
            r, r, Path.Direction.CW
        )
        val horizontal = Path()
        horizontal.addRoundRect(
            RectF(cx - span / 2, cy - arm / 2, cx + span / 2, cy + arm / 2),
            r, r, Path.Direction.CW
        )
        cross.op(horizontal, Path.Op.UNION)

        // Segitiga panah di ujung lengan atas; lengan lain didapat dengan memutar kanvas
        val t = arm * 0.2f
        val ay = cy - span / 2 + arm * 0.45f
        arrow.reset()
        arrow.moveTo(cx, ay - t)
        arrow.lineTo(cx - t * 1.1f, ay + t * 0.7f)
        arrow.lineTo(cx + t * 1.1f, ay + t * 0.7f)
        arrow.close()

        shader = LinearGradient(
            0f, cy - span / 2, 0f, cy + span / 2,
            Palette.SURFACE_HI, Palette.SURFACE, Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val up = hat == 8 || hat == 1 || hat == 2
        val right = hat in 2..4
        val down = hat in 4..6
        val left = hat in 6..8

        // Bayangan
        canvas.save()
        canvas.translate(0f, 2f * density)
        canvas.drawPath(cross, shadow)
        canvas.restore()

        // Badan plus
        fill.shader = shader
        canvas.drawPath(cross, fill)
        fill.shader = null

        // Lengan yang sedang ditekan menyala
        canvas.save()
        canvas.clipPath(cross)
        if (up) canvas.drawRect(cx - arm / 2, cy - span / 2, cx + arm / 2, cy, highlight)
        if (down) canvas.drawRect(cx - arm / 2, cy, cx + arm / 2, cy + span / 2, highlight)
        if (left) canvas.drawRect(cx - span / 2, cy - arm / 2, cx, cy + arm / 2, highlight)
        if (right) canvas.drawRect(cx, cy - arm / 2, cx + span / 2, cy + arm / 2, highlight)
        canvas.restore()

        canvas.drawPath(cross, outline)
        canvas.drawCircle(cx, cy, arm * 0.26f, dimple)

        drawArrow(canvas, 0f, up)
        drawArrow(canvas, 90f, right)
        drawArrow(canvas, 180f, down)
        drawArrow(canvas, 270f, left)
    }

    private fun drawArrow(canvas: Canvas, degrees: Float, active: Boolean) {
        arrowPaint.color = if (active) Palette.ON_ACCENT else Palette.TEXT_DIM
        canvas.save()
        canvas.rotate(degrees, cx, cy)
        canvas.drawPath(arrow, arrowPaint)
        canvas.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> setHat(hatAt(e.x, e.y))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> setHat(0)
        }
        return true
    }

    override fun onDetachedFromWindow() {
        setHat(0)
        super.onDetachedFromWindow()
    }

    private fun hatAt(x: Float, y: Float): Int {
        val dx = x - width / 2f
        val dy = y - height / 2f
        if (hypot(dx, dy) < min(width, height) * 0.12f) return 0
        // sudut 0 = atas, bertambah searah jarum jam
        var angle = Math.toDegrees(atan2(dx, -dy).toDouble())
        if (angle < 0) angle += 360.0
        val sector = ((angle + 22.5) / 45.0).toInt() % 8
        return sector + 1
    }

    private fun setHat(value: Int) {
        if (value == hat) return
        hat = value
        invalidate()
        onHat?.invoke(value)
    }
}

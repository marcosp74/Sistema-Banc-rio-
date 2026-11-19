package star.code42

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

class ExpensePieChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    data class Slice(val label: String, val value: Float, val color: Int)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var slices: List<Slice> = emptyList()

    fun setSlices(value: List<Slice>) {
        slices = value.filter { it.value > 0f }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val total = slices.sumOf { it.value.toDouble() }.toFloat()
        val size = minOf(width.toFloat(), height.toFloat()) * 0.9f
        val left = (width - size) / 2f
        val top = (height - size) / 2f
        val bounds = RectF(left, top, left + size, top + size)

        if (total <= 0f) {
            paint.color = context.getColor(R.color.chart_empty)
            canvas.drawCircle(bounds.centerX(), bounds.centerY(), size / 2f, paint)
            paint.color = context.getColor(R.color.text_secondary)
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 14f * resources.displayMetrics.scaledDensity
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            val label = context.getString(R.string.chart_empty_label)
            val baseline = bounds.centerY() - (paint.ascent() + paint.descent()) / 2f
            canvas.drawText(label, bounds.centerX(), baseline, paint)
            paint.textAlign = Paint.Align.LEFT
            paint.typeface = Typeface.DEFAULT
            return
        }

        var startAngle = -90f

        slices.forEach { slice ->
            val sweepAngle = slice.value / total * 360f
            paint.color = slice.color
            canvas.drawArc(bounds, startAngle, sweepAngle, true, paint)
            startAngle += sweepAngle
        }
    }
}

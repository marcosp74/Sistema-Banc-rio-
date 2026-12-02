package star.code42

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import com.google.android.material.color.MaterialColors

class ExpensePieChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    data class Slice(val label: String, val value: Float, val color: Int)

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private var slices: List<Slice> = emptyList()
    private var centerAmount = "R$ 0,00"
    private var centerCaption = ""

    fun setSlices(value: List<Slice>) {
        slices = value.filter { it.value > 0f }
        invalidate()
    }

    fun setCenterAmount(value: String) {
        centerAmount = value
        invalidate()
    }

    fun setCenterCaption(value: String) {
        centerCaption = value
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val diameter = minOf(width.toFloat(), height.toFloat()) * 0.78f
        val strokeWidth = 25f * resources.displayMetrics.density
        val left = (width - diameter) / 2f
        val top = (height - diameter) / 2f
        val inset = strokeWidth / 2f
        val bounds = RectF(left + inset, top + inset, left + diameter - inset, top + diameter - inset)
        val total = slices.sumOf { it.value.toDouble() }.toFloat()

        ringPaint.strokeWidth = strokeWidth
        ringPaint.color = MaterialColors.getColor(
            this,
            R.attr.paletteOutline,
            context.getColor(R.color.chart_empty)
        )
        canvas.drawArc(bounds, -90f, 360f, false, ringPaint)

        if (total > 0f) {
            var startAngle = -90f
            slices.forEach { slice ->
                val sweepAngle = slice.value / total * 360f
                val gap = minOf(2.5f, sweepAngle * 0.12f)
                ringPaint.color = slice.color
                canvas.drawArc(
                    bounds,
                    startAngle + gap / 2f,
                    (sweepAngle - gap).coerceAtLeast(0.2f),
                    false,
                    ringPaint
                )
                startAngle += sweepAngle
            }
        }

        drawCenterText(canvas, bounds.centerX(), bounds.centerY())
    }

    private fun drawCenterText(canvas: Canvas, centerX: Float, centerY: Float) {
        val availableWidth = minOf(width.toFloat(), height.toFloat()) * 0.48f
        textPaint.color = context.getColor(R.color.text_primary)
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.textSize = sp(18f)
        if (textPaint.measureText(centerAmount) > availableWidth) {
            textPaint.textSize *= availableWidth / textPaint.measureText(centerAmount)
        }
        val amountBaseline = centerY - (textPaint.ascent() + textPaint.descent()) / 2f -
            4f * resources.displayMetrics.density
        canvas.drawText(centerAmount, centerX, amountBaseline, textPaint)

        textPaint.color = context.getColor(R.color.text_secondary)
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.textSize = sp(10f)
        val captionBaseline = amountBaseline + 19f * resources.displayMetrics.density
        canvas.drawText(centerCaption, centerX, captionBaseline, textPaint)
    }

    private fun sp(value: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        value,
        resources.displayMetrics
    )
}

package star.code42

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.math.BigDecimal
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MonthlyReportActivity : AppCompatActivity() {
    private lateinit var monthLabel: TextView
    private lateinit var monthTotalLabel: TextView
    private lateinit var monthCountLabel: TextView
    private lateinit var monthChart: ExpensePieChartView
    private lateinit var monthLegend: LinearLayout

    private var selectedMonthMillis = System.currentTimeMillis()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_monthly_report)

        monthLabel = findViewById(R.id.monthLabel)
        monthTotalLabel = findViewById(R.id.monthTotalLabel)
        monthCountLabel = findViewById(R.id.monthCountLabel)
        monthChart = findViewById(R.id.monthChart)
        monthLegend = findViewById(R.id.monthLegend)

        findViewById<Button>(R.id.buttonBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.buttonPreviousMonth).setOnClickListener { shiftMonth(-1) }
        findViewById<Button>(R.id.buttonNextMonth).setOnClickListener { shiftMonth(1) }
        refreshReport()
    }

    private fun refreshReport() {
        val range = monthRange(selectedMonthMillis)
        val monthDate = SimpleDateFormat("MMMM 'de' yyyy", Locale.forLanguageTag("pt-BR"))
            .format(Date(range.first))
        monthLabel.text = monthDate.replaceFirstChar { it.uppercase(Locale.forLanguageTag("pt-BR")) }

        Thread {
            try {
                val report = ExpenseRepository.dailyReport(
                    applicationContext,
                    range.first,
                    range.second
                )
                runOnUiThread { renderReport(report) }
            } catch (_: Exception) {
                runOnUiThread {
                    Toast.makeText(this, R.string.report_unavailable, Toast.LENGTH_SHORT).show()
                    monthChart.setSlices(emptyList())
                    monthChart.setCenterAmount(formatMoney(0L))
                    monthChart.setCenterCaption(getString(R.string.chart_center_empty_caption))
                    monthLegend.removeAllViews()
                }
            }
        }.start()

        val currentMonth = monthRange(System.currentTimeMillis())
        findViewById<Button>(R.id.buttonNextMonth).isEnabled = range.first < currentMonth.first
    }

    private fun renderReport(report: DailyReport) {
        val totalCents = BigDecimal(report.total).movePointRight(2).longValueExact()
        monthTotalLabel.text = formatMoney(totalCents)
        monthCountLabel.text = getString(R.string.monthly_expense_count, report.quantity)
        monthChart.setCenterAmount(formatMoney(totalCents))
        monthLegend.removeAllViews()

        val grouped = report.expenses.groupBy { expense ->
            if (expense.type == "pagamento_fatura") {
                getString(R.string.expense_invoice_payment)
            } else {
                expense.establishment?.takeIf { it.isNotBlank() }
                    ?: getString(R.string.unknown_establishment)
            }
        }.mapValues { (_, expenses) ->
            expenses.sumOf { BigDecimal(it.amount).movePointRight(2).longValueExact() }
        }.toList().sortedByDescending { it.second }

        if (grouped.isEmpty()) {
            monthChart.setSlices(emptyList())
            monthChart.setCenterCaption(getString(R.string.chart_center_empty_caption))
            addLegendLine(getString(R.string.no_expenses), null, null)
            return
        }

        monthChart.setCenterCaption(getString(R.string.monthly_chart_center_caption))
        monthChart.setSlices(grouped.mapIndexed { index, (label, amount) ->
            ExpensePieChartView.Slice(label, amount.toFloat(), chartColor(index))
        })
        grouped.forEachIndexed { index, (label, amount) ->
            addLegendLine(label, chartColor(index), formatMoney(amount))
        }
    }

    private fun addLegendLine(label: String, color: Int?, amount: String?) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 6, 0, 6)
        }
        if (color != null) {
            row.addView(View(this).apply {
                setBackgroundColor(color)
                layoutParams = LinearLayout.LayoutParams(dp(12), dp(12)).apply {
                    marginEnd = dp(8)
                }
            })
        }
        row.addView(TextView(this).apply {
            text = label
            textSize = 14f
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (amount != null) {
            row.addView(TextView(this).apply {
                text = amount
                textSize = 14f
                setTextColor(getColor(R.color.text_primary))
            })
        }
        monthLegend.addView(row)
    }

    private fun shiftMonth(amount: Int) {
        selectedMonthMillis = Calendar.getInstance().apply {
            timeInMillis = selectedMonthMillis
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, amount)
        }.timeInMillis
        refreshReport()
    }

    private fun monthRange(timestampMillis: Long): Pair<Long, Long> {
        val start = Calendar.getInstance().apply {
            timeInMillis = timestampMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        return start.timeInMillis to end.timeInMillis
    }

    private fun chartColor(index: Int): Int = AppTheme.chartColor(this, index)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun formatMoney(cents: Long): String =
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"))
            .format(BigDecimal.valueOf(cents, 2))
}

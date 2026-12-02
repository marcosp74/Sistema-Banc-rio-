package star.code42

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private val notificationStoredReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshReport()
        }
    }
    private var receiverRegistered = false

    private lateinit var dateLabel: TextView
    private lateinit var greetingLabel: TextView
    private lateinit var totalLabel: TextView
    private lateinit var countLabel: TextView
    private lateinit var limitLabel: TextView
    private lateinit var remainingLabel: TextView
    private lateinit var progressBudget: ProgressBar
    private lateinit var expenseChart: ExpensePieChartView
    private lateinit var chartLegend: LinearLayout

    private var selectedDateMillis = System.currentTimeMillis()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        bindViews()
        bindActions()
        greetingLabel.text = getString(R.string.greeting, AccountRepository.displayName(this))
    }

    override fun onResume() {
        super.onResume()
        refreshReport()
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            notificationStoredReceiver,
            IntentFilter(ExpenseRepository.ACTION_NOTIFICATION_STORED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
    }

    override fun onStop() {
        if (receiverRegistered) {
            unregisterReceiver(notificationStoredReceiver)
            receiverRegistered = false
        }
        super.onStop()
    }

    private fun bindViews() {
        greetingLabel = findViewById(R.id.greetingLabel)
        dateLabel = findViewById(R.id.dateLabel)
        totalLabel = findViewById(R.id.totalLabel)
        countLabel = findViewById(R.id.countLabel)
        limitLabel = findViewById(R.id.limitLabel)
        remainingLabel = findViewById(R.id.remainingLabel)
        progressBudget = findViewById(R.id.progressBudget)
        expenseChart = findViewById(R.id.expenseChart)
        chartLegend = findViewById(R.id.chartLegend)
    }

    private fun bindActions() {
        findViewById<Button>(R.id.buttonOptions).setOnClickListener {
            startActivity(Intent(this, OptionsActivity::class.java).apply {
                putExtra(OptionsActivity.EXTRA_HISTORY_DATE_MILLIS, selectedDateMillis)
            })
        }
        findViewById<Button>(R.id.buttonPreviousDay).setOnClickListener {
            shiftSelectedDay(-1)
        }
        findViewById<Button>(R.id.buttonNextDay).setOnClickListener {
            shiftSelectedDay(1)
        }
    }

    private fun refreshReport() {
        val day = LocalDayRange.containing(selectedDateMillis)
        val preferences = ExpenseRepository.preferences(this)
        val limit = if (preferences.contains(ExpenseRepository.LIMIT_CENTS_KEY)) {
            preferences.getLong(ExpenseRepository.LIMIT_CENTS_KEY, 0L)
        } else {
            null
        }
        dateLabel.text = day.displayDate

        Thread {
            try {
                val report = ExpenseRepository.dailyReport(
                    applicationContext,
                    day.startMillis,
                    day.endMillis,
                    limit
                )
                runOnUiThread { renderReport(report, limit) }
            } catch (_: Exception) {
                runOnUiThread {
                    Toast.makeText(this, R.string.report_unavailable, Toast.LENGTH_SHORT).show()
                    expenseChart.setSlices(emptyList())
                    expenseChart.setCenterAmount(formatMoney(0L))
                    expenseChart.setCenterCaption(getString(R.string.chart_center_empty_caption))
                    chartLegend.removeAllViews()
                }
            }
        }.start()

        val nextButton = findViewById<Button>(R.id.buttonNextDay)
        nextButton.isEnabled = day.key != LocalDayRange.containing(System.currentTimeMillis()).key
    }

    private fun renderReport(report: DailyReport, limitCents: Long?) {
        val totalCents = BigDecimal(report.total).movePointRight(2).longValueExact()
        totalLabel.text = formatMoney(totalCents)
        totalLabel.setTextColor(
            getColor(if (limitCents != null && totalCents > limitCents) {
                R.color.budget_exceeded
            } else {
                R.color.text_primary
            })
        )
        countLabel.text = getString(R.string.expense_count, report.quantity)
        limitLabel.text = limitCents?.let(::formatMoney) ?: getString(R.string.limit_not_configured)

        if (limitCents == null || limitCents <= 0) {
            progressBudget.progress = 0
            remainingLabel.text = getString(R.string.configure_limit_hint)
        } else {
            progressBudget.progress = ((totalCents * 100) / limitCents).coerceIn(0L, 100L).toInt()
            val remaining = limitCents - totalCents
            remainingLabel.text = getString(R.string.remaining_amount, formatMoney(remaining))
            remainingLabel.setTextColor(
                getColor(if (remaining < 0) R.color.budget_exceeded else R.color.budget_ok)
            )
        }

        renderExpenseChart(report)
    }

    private fun renderExpenseChart(report: DailyReport) {
        chartLegend.removeAllViews()
        expenseChart.setCenterAmount(formatMoney(BigDecimal(report.total).movePointRight(2).longValueExact()))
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
            expenseChart.setSlices(emptyList())
            expenseChart.setCenterCaption(getString(R.string.chart_center_empty_caption))
            addLegendLine(getString(R.string.no_expenses), null, null)
            return
        }

        expenseChart.setCenterCaption(getString(R.string.chart_center_caption))
        val slices = grouped.mapIndexed { index, (label, cents) ->
            ExpensePieChartView.Slice(label, cents.toFloat(), chartColor(index))
        }
        expenseChart.setSlices(slices)
        grouped.forEachIndexed { index, (label, cents) ->
            addLegendLine(label, chartColor(index), formatMoney(cents))
        }
    }

    private fun chartColor(index: Int): Int = AppTheme.chartColor(this, index)

    private fun addLegendLine(label: String, color: Int?, amount: String?) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 5, 0, 5)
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
        chartLegend.addView(row)
    }

    private fun shiftSelectedDay(days: Int) {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = selectedDateMillis
            add(Calendar.DAY_OF_MONTH, days)
        }
        selectedDateMillis = calendar.timeInMillis
        refreshReport()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun formatMoney(cents: Long): String =
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"))
            .format(BigDecimal.valueOf(cents, 2))
}

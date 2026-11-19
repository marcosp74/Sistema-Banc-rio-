package star.code42

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.IntentFilter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.NumberFormat
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private val notificationStoredReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            refreshReport()
        }
    }
    private var receiverRegistered = false

    private lateinit var captureStatus: TextView
    private lateinit var dateLabel: TextView
    private lateinit var totalLabel: TextView
    private lateinit var countLabel: TextView
    private lateinit var limitLabel: TextView
    private lateinit var remainingLabel: TextView
    private lateinit var progressBudget: ProgressBar
    private lateinit var limitInput: EditText
    private lateinit var expenseChart: ExpensePieChartView
    private lateinit var chartLegend: LinearLayout
    private lateinit var simulationLabel: TextView

    private var selectedDateMillis = System.currentTimeMillis()
    private var currentReport = DailyReport("0.00", 0, emptyList(), false)
    private var simulationCents = 0L
    private var simulationAlertSent = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        bindViews()
        bindActions()
        loadSavedLimit()
        refreshCaptureStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshCaptureStatus()
        refreshReport()
        savedLimitCents()?.let(::checkCurrentTotalAgainstLimit)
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

    @Deprecated("Deprecated by Android; the permission result is still delivered here for minSdk compatibility.")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_POST_NOTIFICATIONS) {
            refreshCaptureStatus()
            savedLimitCents()?.let(::checkCurrentTotalAgainstLimit)
        }
    }

    private fun bindViews() {
        captureStatus = findViewById(R.id.captureStatus)
        dateLabel = findViewById(R.id.dateLabel)
        totalLabel = findViewById(R.id.totalLabel)
        countLabel = findViewById(R.id.countLabel)
        limitLabel = findViewById(R.id.limitLabel)
        remainingLabel = findViewById(R.id.remainingLabel)
        progressBudget = findViewById(R.id.progressBudget)
        limitInput = findViewById(R.id.limitInput)
        expenseChart = findViewById(R.id.expenseChart)
        chartLegend = findViewById(R.id.chartLegend)
        simulationLabel = findViewById(R.id.simulationLabel)
    }

    private fun bindActions() {
        findViewById<Button>(R.id.buttonCaptureAccess).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        findViewById<Button>(R.id.buttonNotificationsPermission).setOnClickListener {
            requestNotificationPermission()
        }
        findViewById<Button>(R.id.buttonPreviousDay).setOnClickListener {
            shiftSelectedDay(-1)
        }
        findViewById<Button>(R.id.buttonNextDay).setOnClickListener {
            shiftSelectedDay(1)
        }
        findViewById<Button>(R.id.buttonSaveLimit).setOnClickListener {
            saveLimit()
        }
        findViewById<Button>(R.id.buttonAllExpenses).setOnClickListener {
            val day = LocalDayRange.containing(selectedDateMillis)
            startActivity(Intent(this, ExpenseHistoryActivity::class.java).apply {
                putExtra(ExpenseHistoryActivity.EXTRA_START_MILLIS, day.startMillis)
                putExtra(ExpenseHistoryActivity.EXTRA_END_MILLIS, day.endMillis)
                putExtra(ExpenseHistoryActivity.EXTRA_DISPLAY_DATE, day.displayDate)
            })
        }
        findViewById<Button>(R.id.buttonSimulateExpense).setOnClickListener {
            simulateExpense()
        }
        findViewById<Button>(R.id.buttonTestAlert).setOnClickListener {
            sendSimulationAlert()
        }
        findViewById<Button>(R.id.buttonResetSimulation).setOnClickListener {
            simulationCents = 0L
            simulationAlertSent = false
            BudgetNotificationManager.cancelSimulation(this)
            renderReport(currentReport)
        }
    }

    private fun loadSavedLimit() {
        val preferences = ExpenseRepository.preferences(this)
        if (preferences.contains(ExpenseRepository.LIMIT_CENTS_KEY)) {
            val cents = preferences.getLong(ExpenseRepository.LIMIT_CENTS_KEY, 0L)
            limitInput.setText(BigDecimal.valueOf(cents, 2).toPlainString().replace('.', ','))
        }
    }

    private fun refreshCaptureStatus() {
        val enabled = Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        val service = ComponentName(this, NotificationCaptureService::class.java)
        val authorized = enabled.split(':').any {
            ComponentName.unflattenFromString(it) == service
        }
        captureStatus.text = if (authorized) {
            getString(R.string.capture_status_enabled)
        } else {
            getString(R.string.capture_status_disabled)
        }

        val notificationsAllowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        findViewById<Button>(R.id.buttonNotificationsPermission).visibility =
            if (notificationsAllowed) View.GONE else View.VISIBLE
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_POST_NOTIFICATIONS)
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
                runOnUiThread {
                    currentReport = report
                    renderReport(report)
                }
            } catch (_: Exception) {
                runOnUiThread {
                    Toast.makeText(
                        this,
                        R.string.report_unavailable,
                        Toast.LENGTH_SHORT
                    ).show()
                    expenseChart.setSlices(emptyList())
                    chartLegend.removeAllViews()
                }
            }
        }.start()

        val nextButton = findViewById<Button>(R.id.buttonNextDay)
        nextButton.isEnabled = day.key != LocalDayRange.containing(System.currentTimeMillis()).key
    }

    private fun renderReport(report: DailyReport) {
        val limitCents = savedLimitCents()
        val realTotalCents = BigDecimal(report.total).movePointRight(2).longValueExact()
        val displayedTotal = realTotalCents + simulationCents
        val exceeded = limitCents != null && displayedTotal > limitCents

        totalLabel.text = formatMoney(displayedTotal)
        totalLabel.setTextColor(getColor(if (exceeded) R.color.budget_exceeded else R.color.text_primary))
        countLabel.text = getString(R.string.expense_count, report.quantity)
        limitLabel.text = if (limitCents == null) {
            getString(R.string.limit_not_configured)
        } else {
            formatMoney(limitCents)
        }

        if (limitCents == null || limitCents <= 0) {
            progressBudget.progress = 0
            remainingLabel.text = getString(R.string.configure_limit_hint)
        } else {
            val percentage = ((displayedTotal * 100) / limitCents).coerceIn(0L, 100L).toInt()
            progressBudget.progress = percentage
            val remaining = limitCents - displayedTotal
            remainingLabel.text = getString(R.string.remaining_amount, formatMoney(remaining))
            remainingLabel.setTextColor(
                getColor(if (remaining < 0) R.color.budget_exceeded else R.color.budget_ok)
            )
        }

        simulationLabel.text = if (simulationCents > 0) {
            getString(R.string.simulation_total, formatMoney(simulationCents))
        } else {
            getString(R.string.simulation_empty)
        }
        renderExpenseChart(report)
    }

    private fun renderExpenseChart(report: DailyReport) {
        chartLegend.removeAllViews()
        val grouped = report.expenses.groupBy { expense ->
            if (expense.type == "pagamento_fatura") {
                getString(R.string.expense_invoice_payment)
            } else {
                expense.establishment
                    ?.takeIf { it.isNotBlank() }
                    ?: getString(R.string.unknown_establishment)
            }
        }.mapValues { (_, expenses) ->
            expenses.sumOf { BigDecimal(it.amount).movePointRight(2).longValueExact() }
        }.toList().sortedByDescending { it.second }

        if (grouped.isEmpty()) {
            expenseChart.setSlices(emptyList())
            addLegendLine(getString(R.string.no_expenses), null, null)
            return
        }

        val slices = grouped.mapIndexed { index, (label, cents) ->
            ExpensePieChartView.Slice(label, cents.toFloat(), chartColor(index))
        }
        expenseChart.setSlices(slices)
        grouped.forEachIndexed { index, (label, cents) ->
            addLegendLine(label, chartColor(index), formatMoney(cents))
        }
    }

    private fun chartColor(index: Int): Int = android.graphics.Color.HSVToColor(
        floatArrayOf((index * 137.508f) % 360f, 0.68f, 0.85f)
    )

    private fun addLegendLine(label: String, color: Int?, amount: String?) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 5, 0, 5)
        }
        if (color != null) {
            val marker = View(this).apply {
                setBackgroundColor(color)
                layoutParams = LinearLayout.LayoutParams(dp(12), dp(12)).apply {
                    marginEnd = dp(8)
                }
            }
            row.addView(marker)
        }
        val labelView = TextView(this).apply {
            text = label
            textSize = 14f
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        row.addView(labelView)
        if (amount != null) {
            row.addView(TextView(this).apply {
                text = amount
                textSize = 14f
                setTextColor(getColor(R.color.text_primary))
            })
        }
        chartLegend.addView(row)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun saveLimit() {
        val cents = parseLimitCents(limitInput.text?.toString().orEmpty())
        if (cents == null || cents <= 0) {
            limitInput.error = getString(R.string.invalid_limit)
            return
        }

        ExpenseRepository.preferences(this).edit()
            .putLong(ExpenseRepository.LIMIT_CENTS_KEY, cents)
            .apply()
        Toast.makeText(this, R.string.limit_saved, Toast.LENGTH_SHORT).show()
        refreshReport()
        checkCurrentTotalAgainstLimit(cents)
    }

    private fun checkCurrentTotalAgainstLimit(limitCents: Long) {
        val day = LocalDayRange.containing(System.currentTimeMillis())
        val preferences = ExpenseRepository.preferences(this)
        Thread {
            try {
                val report = ExpenseRepository.dailyReport(
                    applicationContext,
                    day.startMillis,
                    day.endMillis,
                    limitCents
                )
                val alreadyNotified = preferences.getString(
                    ExpenseRepository.LAST_ALERT_DATE_KEY,
                    null
                ) == day.key
                if (report.limitExceeded && !alreadyNotified) {
                    val totalCents = BigDecimal(report.total).movePointRight(2).longValueExact()
                    if (BudgetNotificationManager.showBudgetExceeded(
                            applicationContext,
                            formatMoney(limitCents),
                            formatMoney(totalCents)
                        )
                    ) {
                        preferences.edit()
                            .putString(ExpenseRepository.LAST_ALERT_DATE_KEY, day.key)
                            .apply()
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    Toast.makeText(this, R.string.report_unavailable, Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    private fun simulateExpense() {
        if (LocalDayRange.containing(selectedDateMillis).key !=
            LocalDayRange.containing(System.currentTimeMillis()).key
        ) {
            Toast.makeText(this, R.string.simulation_today_only, Toast.LENGTH_SHORT).show()
            return
        }
        val limit = savedLimitCents()
        if (limit == null) {
            Toast.makeText(this, R.string.configure_limit_first, Toast.LENGTH_SHORT).show()
            return
        }

        val before = BigDecimal(currentReport.total).movePointRight(2).longValueExact() + simulationCents
        simulationCents += SIMULATED_EXPENSE_CENTS
        val after = BigDecimal(currentReport.total).movePointRight(2).longValueExact() + simulationCents
        renderReport(currentReport)

        if (before <= limit && after > limit && !simulationAlertSent) {
            val sent = BudgetNotificationManager.showBudgetExceeded(
                this,
                formatMoney(limit),
                formatMoney(after),
                simulation = true
            )
            if (sent) {
                simulationAlertSent = true
            } else {
                Toast.makeText(this, R.string.notifications_permission_needed, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun sendSimulationAlert() {
        if (LocalDayRange.containing(selectedDateMillis).key !=
            LocalDayRange.containing(System.currentTimeMillis()).key
        ) {
            Toast.makeText(this, R.string.simulation_today_only, Toast.LENGTH_SHORT).show()
            return
        }
        val limit = savedLimitCents()
        if (limit == null) {
            Toast.makeText(this, R.string.configure_limit_first, Toast.LENGTH_SHORT).show()
            return
        }
        val total = BigDecimal(currentReport.total).movePointRight(2).longValueExact() +
            maxOf(simulationCents, SIMULATED_EXPENSE_CENTS)
        val sent = BudgetNotificationManager.showBudgetExceeded(
            this,
            formatMoney(limit),
            formatMoney(total),
            simulation = true
        )
        if (!sent) {
            Toast.makeText(this, R.string.notifications_permission_needed, Toast.LENGTH_LONG).show()
        }
    }

    private fun savedLimitCents(): Long? {
        val preferences = ExpenseRepository.preferences(this)
        return if (preferences.contains(ExpenseRepository.LIMIT_CENTS_KEY)) {
            preferences.getLong(ExpenseRepository.LIMIT_CENTS_KEY, 0L)
        } else {
            null
        }
    }

    private fun shiftSelectedDay(days: Int) {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = selectedDateMillis
            add(Calendar.DAY_OF_MONTH, days)
        }
        selectedDateMillis = calendar.timeInMillis
        refreshReport()
    }

    private fun parseLimitCents(input: String): Long? {
        val cleaned = input.trim().replace("R$", "").trim()
        if (cleaned.isEmpty()) return null
        val formatter = NumberFormat.getNumberInstance(Locale.forLanguageTag("pt-BR")) as? DecimalFormat
            ?: return null
        formatter.isParseBigDecimal = true
        val position = ParsePosition(0)
        val parsed = formatter.parse(cleaned, position) as? BigDecimal ?: return null
        if (position.index != cleaned.length || position.errorIndex >= 0) return null
        return try {
            parsed.movePointRight(2)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: ArithmeticException) {
            null
        }
    }

    private fun formatMoney(cents: Long): String =
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"))
            .format(BigDecimal.valueOf(cents, 2))

    private fun formatDecimal(value: String): String =
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"))
            .format(BigDecimal(value))

    companion object {
        private const val REQUEST_POST_NOTIFICATIONS = 42
        private const val SIMULATED_EXPENSE_CENTS = 4_000L
    }
}

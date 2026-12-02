package star.code42

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.NumberFormat
import java.text.ParsePosition
import java.util.Locale

class DailyLimitActivity : AppCompatActivity() {
    private lateinit var limitInput: EditText
    private lateinit var currentLimitLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_daily_limit)

        limitInput = findViewById(R.id.limitInput)
        currentLimitLabel = findViewById(R.id.currentLimitLabel)
        findViewById<Button>(R.id.buttonBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.buttonSaveLimit).setOnClickListener { saveLimit() }
        loadSavedLimit()
    }

    private fun loadSavedLimit() {
        val preferences = ExpenseRepository.preferences(this)
        if (preferences.contains(ExpenseRepository.LIMIT_CENTS_KEY)) {
            val cents = preferences.getLong(ExpenseRepository.LIMIT_CENTS_KEY, 0L)
            currentLimitLabel.text = formatMoney(cents)
            limitInput.setText(BigDecimal.valueOf(cents, 2).toPlainString().replace('.', ','))
        } else {
            currentLimitLabel.setText(R.string.limit_not_configured)
        }
    }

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
        checkCurrentTotalAgainstLimit(cents)
        finish()
    }

    private fun checkCurrentTotalAgainstLimit(limitCents: Long) {
        val day = LocalDayRange.containing(System.currentTimeMillis())
        val preferences = ExpenseRepository.preferences(this)
        val appContext = applicationContext
        Thread {
            try {
                val report = ExpenseRepository.dailyReport(
                    appContext,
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
                            appContext,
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
}

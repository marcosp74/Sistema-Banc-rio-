package star.code42

import android.os.Bundle
import android.view.Gravity
import android.net.Uri
import android.content.Intent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.math.BigDecimal
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ExpenseHistoryActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_expense_history)

        findViewById<Button>(R.id.buttonHistoryBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.historyDate).text =
            intent.getStringExtra(EXTRA_DISPLAY_DATE).orEmpty()

        val startMillis = intent.getLongExtra(EXTRA_START_MILLIS, Long.MIN_VALUE)
        val endMillis = intent.getLongExtra(EXTRA_END_MILLIS, Long.MIN_VALUE)
        if (startMillis == Long.MIN_VALUE || endMillis <= startMillis) {
            finish()
            return
        }

        Thread {
            try {
                val report = ExpenseRepository.dailyReport(
                    applicationContext,
                    startMillis,
                    endMillis
                )
                runOnUiThread { renderExpenses(report.expenses) }
            } catch (_: Exception) {
                runOnUiThread {
                    Toast.makeText(this, R.string.report_unavailable, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }.start()
    }

    private fun renderExpenses(expenses: List<ExpenseItem>) {
        val list = findViewById<LinearLayout>(R.id.historyExpenseList)
        list.removeAllViews()
        if (expenses.isEmpty()) {
            list.addView(TextView(this).apply {
                text = getString(R.string.no_expenses)
                textSize = 15f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, 20, 0, 20)
            })
            return
        }

        val timeFormat = SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR"))
        expenses.sortedBy { it.receivedAtMillis }.forEach { expense ->
            val location = if (expense.type == "pagamento_fatura") {
                getString(R.string.expense_invoice_payment)
            } else {
                expense.establishment?.takeIf { it.isNotBlank() }
                    ?: getString(R.string.unknown_establishment)
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 14, 0, 14)
            }
            row.addView(TextView(this).apply {
                text = "${timeFormat.format(Date(expense.receivedAtMillis))}  ·  $location"
                textSize = 15f
                setTextColor(getColor(R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(this).apply {
                text = formatMoney(expense.amount)
                textSize = 15f
                setTextColor(getColor(R.color.text_primary))
            })
            list.addView(row)
            if (expense.latitude != null && expense.longitude != null) {
                list.addView(Button(this).apply {
                    text = getString(R.string.open_map_button)
                    setOnClickListener {
                        val uri = Uri.parse("geo:${expense.latitude},${expense.longitude}?q=${expense.latitude},${expense.longitude}")
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    }
                })
            }
        }
    }

    private fun formatMoney(value: String): String =
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"))
            .format(BigDecimal(value))

    companion object {
        const val EXTRA_START_MILLIS = "history_start_millis"
        const val EXTRA_END_MILLIS = "history_end_millis"
        const val EXTRA_DISPLAY_DATE = "history_display_date"
    }
}

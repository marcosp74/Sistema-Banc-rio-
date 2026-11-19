package star.code42

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONObject
import java.io.File
import java.math.BigDecimal

data class ExpenseItem(
    val receivedAtMillis: Long,
    val type: String,
    val amount: String,
    val establishment: String?
)

data class DailyReport(
    val total: String,
    val quantity: Int,
    val expenses: List<ExpenseItem>,
    val limitExceeded: Boolean
)

object ExpenseRepository {
    private const val HISTORY_FILE = "notificacoes_nubank.jsonl"
    private const val PREFERENCES = "starcode42_preferences"
    const val ACTION_NOTIFICATION_STORED = "star.code42.ACTION_NOTIFICATION_STORED"
    const val LIMIT_CENTS_KEY = "daily_limit_cents"
    const val LAST_ALERT_DATE_KEY = "last_budget_alert_date"

    fun historyFile(context: Context): File = File(context.filesDir, HISTORY_FILE)

    fun preferences(context: Context) =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    @Synchronized
    fun ensurePython(context: Context) {
        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(context.applicationContext))
        }
    }

    fun storeNotification(
        context: Context,
        packageName: String,
        title: String,
        text: String,
        receivedAtMillis: Long,
        notificationId: String
    ): String {
        ensurePython(context)
        val result = Python.getInstance()
            .getModule("processamento")
            .callAttr(
                "receber_notificacao",
                packageName,
                title,
                text,
                receivedAtMillis,
                notificationId,
                historyFile(context).absolutePath
            )
        return result.toString()
    }

    fun dailyReport(
        context: Context,
        startMillis: Long,
        endMillis: Long,
        limitCents: Long? = null
    ): DailyReport {
        ensurePython(context)
        val limit = limitCents?.let { BigDecimal.valueOf(it, 2).toPlainString() }
        val result = Python.getInstance()
            .getModule("relatorios")
            .callAttr(
                "gerar_relatorio_diario_json",
                historyFile(context).absolutePath,
                startMillis,
                endMillis,
                limit
            )
            .toString()
        return parseReport(result)
    }

    private fun parseReport(json: String): DailyReport {
        val objectValue = JSONObject(json)
        val expensesJson = objectValue.getJSONArray("despesas")
        val expenses = (0 until expensesJson.length()).map { index ->
            val item = expensesJson.getJSONObject(index)
            ExpenseItem(
                receivedAtMillis = item.getLong("data_recebimento"),
                type = item.getString("tipo"),
                amount = item.getString("valor"),
                establishment = if (item.isNull("estabelecimento")) {
                    null
                } else {
                    item.getString("estabelecimento")
                }
            )
        }
        return DailyReport(
            total = objectValue.getString("total"),
            quantity = objectValue.getInt("quantidade"),
            expenses = expenses,
            limitExceeded = objectValue.getBoolean("limite_ultrapassado")
        )
    }
}

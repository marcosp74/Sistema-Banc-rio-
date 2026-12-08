package star.code42

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONObject
import java.math.BigDecimal

data class ExpenseItem(
    val receivedAtMillis: Long,
    val type: String,
    val amount: String,
    val establishment: String?,
    val latitude: Double? = null,
    val longitude: Double? = null
)

data class DailyReport(
    val total: String,
    val quantity: Int,
    val expenses: List<ExpenseItem>,
    val limitExceeded: Boolean
)

object ExpenseRepository {
    private const val PREFERENCES = "starcode42_preferences"
    const val ACTION_NOTIFICATION_STORED = "star.code42.ACTION_NOTIFICATION_STORED"
    const val LIMIT_CENTS_KEY = "daily_limit_cents"
    const val LAST_ALERT_DATE_KEY = "last_budget_alert_date"
    const val ALERT_SOUND_URI_KEY = "budget_alert_sound_uri"
    const val NIGHT_MODE_KEY = "night_mode_enabled"
    const val ALERT_SCHEDULE_ENABLED_KEY = "limit_alert_schedule_enabled"
    const val ALERT_DAYS_MASK_KEY = "limit_alert_days_mask"
    const val ALERT_START_MINUTE_KEY = "limit_alert_start_minute"
    const val ALERT_END_MINUTE_KEY = "limit_alert_end_minute"
    const val SAFE_LOCATION_LATITUDE_KEY = "safe_location_latitude"
    const val SAFE_LOCATION_LONGITUDE_KEY = "safe_location_longitude"
    const val LOCATION_CAPTURE_ENABLED_KEY = "purchase_location_enabled"
    const val PENDING_ALERT_LIMIT_KEY = "pending_budget_alert_limit"
    const val PENDING_ALERT_TOTAL_KEY = "pending_budget_alert_total"
    const val PENDING_ALERT_DAY_KEY = "pending_budget_alert_day"
    const val LAST_SAFE_LOCATION_ALERT_KEY = "last_safe_location_alert_id"
    const val CLOUD_SYNC_ENABLED_KEY = "cloud_sync_enabled"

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
        notificationId: String,
        purchaseLocation: JSONObject? = null
    ): String {
        ensurePython(context)
        val recordJson = Python.getInstance()
            .getModule("processamento")
            .callAttr(
                "preparar_registro_notificacao",
                packageName,
                title,
                text,
                receivedAtMillis,
                notificationId,
                purchaseLocation?.toString()
            ).toString()
        val appContext = context.applicationContext
        val syncEnabled = preferences(appContext).getBoolean(CLOUD_SYNC_ENABLED_KEY, false)
        ExpenseDatabase.get(context).save(JSONObject(recordJson), appContext, syncToCloud = syncEnabled)
        if (syncEnabled) SupabaseCloudSync.syncPending(appContext)
        return "Notificação armazenada ou atualizada com sucesso!"
    }

    fun isApprovedPurchase(context: Context, title: String, text: String): Boolean {
        ensurePython(context)
        return try {
            Python.getInstance().getModule("interpretador")
                .callAttr("eh_compra_aprovada", title, text).toBoolean()
        } catch (_: Exception) { false }
    }

    fun isConfirmedBankMovement(context: Context, title: String, text: String): Boolean {
        ensurePython(context)
        return try {
            Python.getInstance().getModule("interpretador")
                .callAttr("eh_movimentacao_confirmada", title, text).toBoolean()
        } catch (_: Exception) { false }
    }

    fun dailyReport(
        context: Context,
        startMillis: Long,
        endMillis: Long,
        limitCents: Long? = null
    ): DailyReport {
        ensurePython(context)
        val limit = limitCents?.let { BigDecimal.valueOf(it, 2).toPlainString() }
        val records = ExpenseDatabase.get(context).records(context.applicationContext, startMillis, endMillis)
        val result = Python.getInstance()
            .getModule("relatorios")
            .callAttr(
                "gerar_relatorio_registros_json",
                records,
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
                },
                latitude = item.optJSONObject("localizacao")?.optDouble("latitude")?.takeIf { it.isFinite() },
                longitude = item.optJSONObject("localizacao")?.optDouble("longitude")?.takeIf { it.isFinite() }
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

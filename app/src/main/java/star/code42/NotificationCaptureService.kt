package star.code42

import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

class NotificationCaptureService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            ExpenseRepository.ensurePython(applicationContext)
            Log.d(TAG, "Serviço de notificações conectado.")
        } catch (_: Exception) {
            Log.e(TAG, "Não foi possível inicializar o processamento Python.")
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        super.onNotificationPosted(sbn)

        if (sbn.packageName != NUBANK_PACKAGE) return

        try {
            val extras = sbn.notification.extras
            val title = extras.getCharSequence("android.title")?.toString().orEmpty()
            val text = (
                extras.getCharSequence("android.bigText")
                    ?: extras.getCharSequence("android.text")
                )?.toString().orEmpty()
            val day = LocalDayRange.containing(sbn.postTime)
            val preferences = ExpenseRepository.preferences(applicationContext)
            val limitCents = if (preferences.contains(ExpenseRepository.LIMIT_CENTS_KEY)) {
                preferences.getLong(ExpenseRepository.LIMIT_CENTS_KEY, 0L)
            } else {
                null
            }

            val before = try {
                ExpenseRepository.dailyReport(
                    applicationContext,
                    day.startMillis,
                    day.endMillis,
                    limitCents
                )
            } catch (_: Exception) {
                Log.e(TAG, "Relatório indisponível antes da captura; armazenamento continuará.")
                null
            }
            ExpenseRepository.storeNotification(
                applicationContext,
                sbn.packageName,
                title,
                text,
                sbn.postTime,
                sbn.key
            )
            sendBroadcast(
                Intent(ExpenseRepository.ACTION_NOTIFICATION_STORED)
                    .setPackage(packageName)
            )
            val after = try {
                ExpenseRepository.dailyReport(
                    applicationContext,
                    day.startMillis,
                    day.endMillis,
                    limitCents
                )
            } catch (_: Exception) {
                Log.e(TAG, "Relatório indisponível após a captura.")
                null
            }

            val alreadyNotified = preferences.getString(
                ExpenseRepository.LAST_ALERT_DATE_KEY,
                null
            ) == day.key
            val isToday = day.key == LocalDayRange.containing(System.currentTimeMillis()).key
            if (isToday && before != null && after != null && limitCents != null &&
                limitCents > 0 &&
                !before.limitExceeded &&
                after.limitExceeded &&
                !alreadyNotified
            ) {
                val totalCents = BigDecimal(after.total)
                    .movePointRight(2)
                    .longValueExact()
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

            Log.d(TAG, "Notificação Nubank processada pelo Python.")
        } catch (_: Exception) {
            Log.e(TAG, "Falha ao processar notificação Nubank.")
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.d(TAG, "Serviço de notificações desconectado.")
    }

    private fun formatMoney(cents: Long): String =
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"))
            .format(BigDecimal.valueOf(cents, 2))

    companion object {
        private const val TAG = "STARCODE42"
        private const val NUBANK_PACKAGE = "com.nu.production"
    }
}

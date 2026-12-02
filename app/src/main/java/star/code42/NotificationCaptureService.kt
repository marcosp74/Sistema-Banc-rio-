package star.code42

import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.util.Log
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale
import org.json.JSONObject
import androidx.core.content.ContextCompat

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
            val isApprovedPurchase = ExpenseRepository.isApprovedPurchase(
                applicationContext, title, text
            )
            val isConfirmedMovement = ExpenseRepository.isConfirmedBankMovement(
                applicationContext, title, text
            )
            val purchaseLocation = if (isApprovedPurchase) captureLocationIfConfigured() else null
            ExpenseRepository.storeNotification(
                applicationContext,
                sbn.packageName,
                title,
                text,
                sbn.postTime,
                sbn.key,
                purchaseLocation?.let {
                    JSONObject().put("latitude", it.latitude)
                        .put("longitude", it.longitude)
                        .put("precisao", it.accuracy.toDouble())
                }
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
            if (isConfirmedMovement && BudgetNotificationManager.isOutsideMovementWindow(
                    applicationContext,
                    sbn.postTime
                )
            ) {
                BudgetNotificationManager.showOutsideMovementAlert(applicationContext, sbn.key)
            }
            if (purchaseLocation != null) alertIfOutsideSafeArea(purchaseLocation, sbn.key)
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

    private fun captureLocationIfConfigured(): Location? {
        val prefs = ExpenseRepository.preferences(applicationContext)
        if (!prefs.getBoolean(ExpenseRepository.LOCATION_CAPTURE_ENABLED_KEY, false) ||
            !prefs.contains(ExpenseRepository.SAFE_LOCATION_LATITUDE_KEY)) return null
        if (listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                .none { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }) return null
        return try {
            val manager = getSystemService(LOCATION_SERVICE) as LocationManager
            manager.getProviders(true).mapNotNull { provider ->
                try { manager.getLastKnownLocation(provider) } catch (_: SecurityException) { null }
            }.filter { System.currentTimeMillis() - it.time in 0..MAX_LOCATION_AGE_MS }
                .maxByOrNull { it.time }
        } catch (_: SecurityException) { null }
    }

    private fun alertIfOutsideSafeArea(purchase: Location, notificationId: String) {
        val prefs = ExpenseRepository.preferences(applicationContext)
        if (prefs.getString(ExpenseRepository.LAST_SAFE_LOCATION_ALERT_KEY, null) == notificationId) return
        val safeLat = prefs.getString(ExpenseRepository.SAFE_LOCATION_LATITUDE_KEY, null)?.toDoubleOrNull() ?: return
        val safeLon = prefs.getString(ExpenseRepository.SAFE_LOCATION_LONGITUDE_KEY, null)?.toDoubleOrNull() ?: return
        val radius = SAFE_LOCATION_RADIUS_METERS
        val distance = FloatArray(1)
        Location.distanceBetween(safeLat, safeLon, purchase.latitude, purchase.longitude, distance)
        if (distance[0] - purchase.accuracy > radius &&
            BudgetNotificationManager.showSafeLocationAlert(applicationContext)) {
            prefs.edit().putString(ExpenseRepository.LAST_SAFE_LOCATION_ALERT_KEY, notificationId).apply()
        }
    }

    companion object {
        private const val TAG = "STARCODE42"
        private const val NUBANK_PACKAGE = "com.nu.production"
        private const val MAX_LOCATION_AGE_MS = 3 * 60 * 1000L
        private const val SAFE_LOCATION_RADIUS_METERS = 150
    }
}

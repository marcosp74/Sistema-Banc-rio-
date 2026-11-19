package star.code42

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object BudgetNotificationManager {
    private const val CHANNEL_ID = "daily_budget_alert_v1"
    private const val REAL_ALERT_ID = 4200
    private const val SIMULATION_ALERT_ID = 4201

    fun showBudgetExceeded(
        context: Context,
        limitText: String,
        totalText: String,
        simulation: Boolean = false
    ): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        createChannel(context)
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }

        val title = if (simulation) {
            "Simulação: limite ultrapassado"
        } else {
            "Limite diário ultrapassado"
        }
        val message = "Limite: $limitText · Total: $totalText"
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)

        if (Build.VERSION.SDK_INT < 26) {
            builder.setSound(alertSoundUri(context))
        }

        return try {
            notifications.notify(
                if (simulation) SIMULATION_ALERT_ID else REAL_ALERT_ID,
                builder.build()
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancelSimulation(context: Context) {
        NotificationManagerCompat.from(context).cancel(SIMULATION_ALERT_ID)
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.budget_notification_channel),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.budget_notification_channel_description)
            setSound(alertSoundUri(context), audioAttributes)
        }
        manager.createNotificationChannel(channel)
    }

    private fun alertSoundUri(context: Context): Uri = Uri.parse(
        "android.resource://${context.packageName}/${R.raw.limit_alert}"
    )
}

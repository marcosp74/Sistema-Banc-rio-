package star.code42

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import java.util.Calendar
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object BudgetNotificationManager {
    private const val DEFAULT_CHANNEL_ID = "daily_budget_alert_v1"
    private const val REAL_ALERT_ID = 4200
    private const val SIMULATION_ALERT_ID = 4201

    fun showBudgetExceeded(
        context: Context,
        limitText: String,
        totalText: String,
        simulation: Boolean = false,
        bypassSchedule: Boolean = false
    ): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        val selectedSound = selectedAlertSoundUri(context)
        val channelId = createChannel(context, selectedSound)
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            if (manager.getNotificationChannel(channelId)?.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }

        val title = if (simulation) {
            "Simulação: limite ultrapassado"
        } else {
            "Limite diário ultrapassado"
        }
        val message = "Limite: $limitText · Total: $totalText"
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)

        if (Build.VERSION.SDK_INT < 26) {
            builder.setSound(selectedSound)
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

    fun showOutsideMovementAlert(context: Context, notificationId: String): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return false

        val sound = selectedAlertSoundUri(context)
        val channelId = outsideMovementChannelId(context, sound)
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            if (manager.getNotificationChannel(channelId)?.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }

        return try {
            notifications.notify(
                OUTSIDE_MOVEMENT_ALERT_ID_BASE + (notificationId.hashCode() and 0x0FFFFFFF),
                NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(context.getString(R.string.outside_movement_alert_title))
                    .setContentText(context.getString(R.string.outside_movement_alert_text))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .build()
            )
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showSafeLocationAlert(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED) return false
        val channelId = "safe_location_alert_v1"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(channelId) == null) {
            manager.createNotificationChannel(NotificationChannel(
                channelId, context.getString(R.string.safe_location_title), NotificationManager.IMPORTANCE_HIGH
            ))
        }
        return try {
            NotificationManagerCompat.from(context).notify(4300,
                NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(context.getString(R.string.safe_location_outside_alert_title))
                    .setContentText(context.getString(R.string.safe_location_outside_alert_text))
                    .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build())
            true
        } catch (_: SecurityException) { false }
    }

    fun isInsideMovementWindow(context: Context, timestampMillis: Long = System.currentTimeMillis()): Boolean {
        val preferences = ExpenseRepository.preferences(context)
        if (!preferences.getBoolean(ExpenseRepository.ALERT_SCHEDULE_ENABLED_KEY, true)) return true

        val daysMask = preferences.getInt(ExpenseRepository.ALERT_DAYS_MASK_KEY, ALL_DAYS_MASK)
        val startMinute = preferences.getInt(ExpenseRepository.ALERT_START_MINUTE_KEY, DEFAULT_START_MINUTE)
        val endMinute = preferences.getInt(ExpenseRepository.ALERT_END_MINUTE_KEY, DEFAULT_END_MINUTE)
        val now = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val minuteOfDay = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val todayBit = 1 shl (now.get(Calendar.DAY_OF_WEEK) - 1)
        val yesterdayBit = 1 shl ((now.get(Calendar.DAY_OF_WEEK) + 5) % 7)

        if (startMinute == endMinute) return daysMask and todayBit != 0
        return if (startMinute < endMinute) {
            daysMask and todayBit != 0 && minuteOfDay in startMinute until endMinute
        } else {
            (daysMask and todayBit != 0 && minuteOfDay >= startMinute) ||
                (daysMask and yesterdayBit != 0 && minuteOfDay < endMinute)
        }
    }

    fun isOutsideMovementWindow(context: Context, timestampMillis: Long): Boolean =
        !isInsideMovementWindow(context, timestampMillis)

    fun refreshPendingAlert(context: Context) {
        val preferences = ExpenseRepository.preferences(context)
        if (!preferences.contains(ExpenseRepository.PENDING_ALERT_LIMIT_KEY) ||
            !preferences.contains(ExpenseRepository.PENDING_ALERT_TOTAL_KEY)
        ) return

        val triggerAt = if (isInsideMovementWindow(context)) {
            System.currentTimeMillis() + 1_000L
        } else {
            nextAlertWindowStart(context, System.currentTimeMillis())
        }
        schedulePendingAlert(context, triggerAt)
    }

    fun clearPendingAlert(context: Context) {
        ExpenseRepository.preferences(context).edit()
            .remove(ExpenseRepository.PENDING_ALERT_LIMIT_KEY)
            .remove(ExpenseRepository.PENDING_ALERT_TOTAL_KEY)
            .remove(ExpenseRepository.PENDING_ALERT_DAY_KEY)
            .apply()
    }

    private fun createChannel(context: Context, selectedSound: Uri): String {
        val hasCustomSound = ExpenseRepository.preferences(context)
            .contains(ExpenseRepository.ALERT_SOUND_URI_KEY)
        val channelId = if (hasCustomSound) {
            "daily_budget_alert_${selectedSound.toString().hashCode().toUInt().toString(16)}"
        } else {
            DEFAULT_CHANNEL_ID
        }
        if (Build.VERSION.SDK_INT < 26) return channelId

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        if (manager.getNotificationChannel(channelId) != null) return channelId

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val channel = NotificationChannel(
            channelId,
            context.getString(R.string.budget_notification_channel),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.budget_notification_channel_description)
            setSound(selectedSound, audioAttributes)
        }
        manager.createNotificationChannel(channel)
        return channelId
    }

    private fun outsideMovementChannelId(context: Context, sound: Uri): String {
        val hasCustomSound = ExpenseRepository.preferences(context)
            .contains(ExpenseRepository.ALERT_SOUND_URI_KEY)
        val channelId = if (hasCustomSound) {
            "outside_movement_alert_${sound.toString().hashCode().toUInt().toString(16)}"
        } else {
            OUTSIDE_MOVEMENT_CHANNEL_ID
        }
        if (Build.VERSION.SDK_INT < 26) return channelId

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager
        if (manager.getNotificationChannel(channelId) != null) return channelId

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        manager.createNotificationChannel(
            NotificationChannel(
                channelId,
                context.getString(R.string.outside_movement_channel),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.outside_movement_channel_description)
                setSound(sound, audioAttributes)
            }
        )
        return channelId
    }

    private fun alertSoundUri(context: Context): Uri = Uri.parse(
        "android.resource://${context.packageName}/${R.raw.limit_alert}"
    )

    private fun selectedAlertSoundUri(context: Context): Uri = ExpenseRepository.preferences(context)
        .getString(ExpenseRepository.ALERT_SOUND_URI_KEY, null)
        ?.let(Uri::parse)
        ?: alertSoundUri(context)

    private fun schedulePendingAlert(context: Context, limitText: String, totalText: String): Boolean {
        val day = LocalDayRange.containing(System.currentTimeMillis())
        ExpenseRepository.preferences(context).edit()
            .putString(ExpenseRepository.PENDING_ALERT_LIMIT_KEY, limitText)
            .putString(ExpenseRepository.PENDING_ALERT_TOTAL_KEY, totalText)
            .putString(ExpenseRepository.PENDING_ALERT_DAY_KEY, day.key)
            .apply()
        val triggerAt = nextAlertWindowStart(context, System.currentTimeMillis())
        schedulePendingAlert(context, triggerAt)
        return true
    }

    private fun schedulePendingAlert(context: Context, triggerAtMillis: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            PENDING_ALERT_REQUEST_CODE,
            Intent(context, BudgetAlertReceiver::class.java).setAction(ACTION_PENDING_BUDGET_ALERT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
    }

    private fun nextAlertWindowStart(context: Context, nowMillis: Long): Long {
        val preferences = ExpenseRepository.preferences(context)
        if (!preferences.getBoolean(ExpenseRepository.ALERT_SCHEDULE_ENABLED_KEY, true)) {
            return nowMillis + 1_000L
        }
        val daysMask = preferences.getInt(ExpenseRepository.ALERT_DAYS_MASK_KEY, ALL_DAYS_MASK)
        val startMinute = preferences.getInt(ExpenseRepository.ALERT_START_MINUTE_KEY, DEFAULT_START_MINUTE)
        for (offset in 0..8) {
            val candidate = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.DAY_OF_MONTH, get(Calendar.DAY_OF_MONTH) + offset)
                set(Calendar.HOUR_OF_DAY, startMinute / 60)
                set(Calendar.MINUTE, startMinute % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val weekdayBit = 1 shl (candidate.get(Calendar.DAY_OF_WEEK) - 1)
            if (daysMask and weekdayBit != 0 && candidate.timeInMillis > nowMillis) {
                return candidate.timeInMillis
            }
        }
        return nowMillis + AlarmManager.INTERVAL_DAY
    }

    private const val ALL_DAYS_MASK = 0b01111111
    private const val DEFAULT_START_MINUTE = 8 * 60
    private const val DEFAULT_END_MINUTE = 22 * 60
    private const val OUTSIDE_MOVEMENT_CHANNEL_ID = "outside_movement_alert_v1"
    private const val OUTSIDE_MOVEMENT_ALERT_ID_BASE = 5000
    private const val PENDING_ALERT_REQUEST_CODE = 7210
    const val ACTION_PENDING_BUDGET_ALERT = "star.code42.action.PENDING_BUDGET_ALERT"
}

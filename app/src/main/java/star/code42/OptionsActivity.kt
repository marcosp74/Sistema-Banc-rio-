package star.code42

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat

class OptionsActivity : AppCompatActivity() {
    private lateinit var captureStatus: TextView
    private lateinit var notificationPermissionButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_options)

        findViewById<Button>(R.id.buttonOptionsBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.buttonSoundSettings).setOnClickListener {
            startActivity(Intent(this, SoundSettingsActivity::class.java))
        }
        findViewById<Button>(R.id.buttonAccountSettings).setOnClickListener {
            startActivity(Intent(this, AccountSettingsActivity::class.java))
        }
        findViewById<Button>(R.id.buttonDailyLimitSettings).setOnClickListener {
            startActivity(Intent(this, DailyLimitActivity::class.java))
        }
        findViewById<Button>(R.id.buttonMonthlyReport).setOnClickListener {
            startActivity(Intent(this, MonthlyReportActivity::class.java))
        }
        findViewById<Button>(R.id.buttonDailyHistory).setOnClickListener {
            val historyDate = intent.getLongExtra(
                EXTRA_HISTORY_DATE_MILLIS,
                System.currentTimeMillis()
            )
            val day = LocalDayRange.containing(historyDate)
            startActivity(Intent(this, ExpenseHistoryActivity::class.java).apply {
                putExtra(ExpenseHistoryActivity.EXTRA_START_MILLIS, day.startMillis)
                putExtra(ExpenseHistoryActivity.EXTRA_END_MILLIS, day.endMillis)
                putExtra(ExpenseHistoryActivity.EXTRA_DISPLAY_DATE, day.displayDate)
            })
        }
        findViewById<Button>(R.id.buttonCaptureAccess).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        findViewById<Button>(R.id.buttonAlertSchedule).setOnClickListener {
            startActivity(Intent(this, AlertScheduleActivity::class.java))
        }
        findViewById<Button>(R.id.buttonSafeLocation).setOnClickListener {
            startActivity(Intent(this, SafeLocationActivity::class.java))
        }

        captureStatus = findViewById(R.id.captureStatus)
        notificationPermissionButton = findViewById(R.id.buttonNotificationsPermission)
        notificationPermissionButton.setOnClickListener { requestNotificationPermission() }

        val nightModeSwitch = findViewById<SwitchCompat>(R.id.switchNightMode)
        nightModeSwitch.isChecked = ExpenseRepository.preferences(this)
            .getBoolean(ExpenseRepository.NIGHT_MODE_KEY, false)
        nightModeSwitch.setOnCheckedChangeListener { _, checked ->
            AppTheme.setNightMode(this, checked)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshCaptureStatus()
    }

    @Deprecated("The runtime permission result is delivered through this callback for minSdk compatibility.")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_POST_NOTIFICATIONS) refreshCaptureStatus()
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
        captureStatus.setText(
            if (authorized) R.string.capture_status_enabled
            else R.string.capture_status_disabled
        )

        val notificationsAllowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        notificationPermissionButton.visibility = if (notificationsAllowed) View.GONE else View.VISIBLE
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_POST_NOTIFICATIONS
            )
        }
    }

    companion object {
        private const val REQUEST_POST_NOTIFICATIONS = 42
        const val EXTRA_HISTORY_DATE_MILLIS = "options_history_date_millis"
    }
}

package star.code42

import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class AlertScheduleActivity : AppCompatActivity() {
    private lateinit var enabledSwitch: androidx.appcompat.widget.SwitchCompat
    private lateinit var startButton: Button
    private lateinit var endButton: Button
    private val dayChecks = mutableListOf<Pair<Int, CheckBox>>()
    private var startMinute = DEFAULT_START_MINUTE
    private var endMinute = DEFAULT_END_MINUTE

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_alert_schedule)

        val preferences = ExpenseRepository.preferences(this)
        enabledSwitch = findViewById(R.id.switchScheduleEnabled)
        startButton = findViewById(R.id.buttonStartTime)
        endButton = findViewById(R.id.buttonEndTime)

        enabledSwitch.isChecked = preferences.getBoolean(
            ExpenseRepository.ALERT_SCHEDULE_ENABLED_KEY,
            true
        )
        val daysMask = preferences.getInt(ExpenseRepository.ALERT_DAYS_MASK_KEY, ALL_DAYS_MASK)
        startMinute = preferences.getInt(ExpenseRepository.ALERT_START_MINUTE_KEY, DEFAULT_START_MINUTE)
        endMinute = preferences.getInt(ExpenseRepository.ALERT_END_MINUTE_KEY, DEFAULT_END_MINUTE)
        populateWeekdays(daysMask)
        updateTimeButtons()

        findViewById<Button>(R.id.buttonBack).setOnClickListener { finish() }
        startButton.setOnClickListener { showTimePicker(startMinute, true) }
        endButton.setOnClickListener { showTimePicker(endMinute, false) }
        findViewById<Button>(R.id.buttonSaveSchedule).setOnClickListener { saveSchedule() }
    }

    private fun populateWeekdays(daysMask: Int) {
        val labels = listOf(
            R.string.day_sunday,
            R.string.day_monday,
            R.string.day_tuesday,
            R.string.day_wednesday,
            R.string.day_thursday,
            R.string.day_friday,
            R.string.day_saturday
        )
        val container = findViewById<LinearLayout>(R.id.weekdaysContainer)
        labels.forEachIndexed { index, label ->
            val checkBox = CheckBox(this).apply {
                text = getString(label)
                isChecked = daysMask and (1 shl index) != 0
                setTextColor(getColor(R.color.text_primary))
            }
            dayChecks += index to checkBox
            container.addView(checkBox)
        }
    }

    private fun showTimePicker(currentValue: Int, isStart: Boolean) {
        TimePickerDialog(
            this,
            { _, hour, minute ->
                val value = hour * 60 + minute
                if (isStart) startMinute = value else endMinute = value
                updateTimeButtons()
            },
            currentValue / 60,
            currentValue % 60,
            true
        ).show()
    }

    private fun updateTimeButtons() {
        startButton.text = getString(R.string.alert_time_start_value, formatTime(startMinute))
        endButton.text = getString(R.string.alert_time_end_value, formatTime(endMinute))
    }

    private fun saveSchedule() {
        var daysMask = 0
        dayChecks.forEach { (index, checkBox) ->
            if (checkBox.isChecked) daysMask = daysMask or (1 shl index)
        }
        if (enabledSwitch.isChecked && daysMask == 0) {
            Toast.makeText(this, R.string.schedule_needs_day, Toast.LENGTH_LONG).show()
            return
        }
        if (enabledSwitch.isChecked && startMinute == endMinute) {
            Toast.makeText(this, R.string.schedule_invalid_times, Toast.LENGTH_LONG).show()
            return
        }

        ExpenseRepository.preferences(this).edit()
            .putBoolean(ExpenseRepository.ALERT_SCHEDULE_ENABLED_KEY, enabledSwitch.isChecked)
            .putInt(ExpenseRepository.ALERT_DAYS_MASK_KEY, daysMask)
            .putInt(ExpenseRepository.ALERT_START_MINUTE_KEY, startMinute)
            .putInt(ExpenseRepository.ALERT_END_MINUTE_KEY, endMinute)
            .apply()
        Toast.makeText(this, R.string.schedule_saved, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun formatTime(minutes: Int): String =
        "%02d:%02d".format(minutes / 60, minutes % 60)

    companion object {
        private const val DEFAULT_START_MINUTE = 8 * 60
        private const val DEFAULT_END_MINUTE = 22 * 60
        private const val ALL_DAYS_MASK = 0b01111111
    }
}

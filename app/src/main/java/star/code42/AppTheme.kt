package star.code42

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate

object AppTheme {
    private val chartColorResources = intArrayOf(
        R.color.chart_green,
        R.color.chart_orange,
        R.color.chart_lilac,
        R.color.chart_blue
    )

    fun applyTo(activity: AppCompatActivity) {
        val nightEnabled = ExpenseRepository.preferences(activity)
            .getBoolean(ExpenseRepository.NIGHT_MODE_KEY, false)
        val nightMode = if (nightEnabled) {
            AppCompatDelegate.MODE_NIGHT_YES
        } else {
            AppCompatDelegate.MODE_NIGHT_NO
        }
        if (AppCompatDelegate.getDefaultNightMode() != nightMode) {
            AppCompatDelegate.setDefaultNightMode(nightMode)
        }
        activity.setTheme(R.style.Theme_Starcode42)
    }

    fun chartColor(context: Context, index: Int): Int =
        context.getColor(chartColorResources[Math.floorMod(index, chartColorResources.size)])

    fun setNightMode(context: Context, enabled: Boolean) {
        ExpenseRepository.preferences(context).edit()
            .putBoolean(ExpenseRepository.NIGHT_MODE_KEY, enabled)
            .apply()
        AppCompatDelegate.setDefaultNightMode(
            if (enabled) AppCompatDelegate.MODE_NIGHT_YES
            else AppCompatDelegate.MODE_NIGHT_NO
        )
    }
}

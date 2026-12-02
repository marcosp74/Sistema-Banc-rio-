package star.code42

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BudgetAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val preferences = ExpenseRepository.preferences(context)
        val limit = preferences.getString(ExpenseRepository.PENDING_ALERT_LIMIT_KEY, null) ?: return
        val total = preferences.getString(ExpenseRepository.PENDING_ALERT_TOTAL_KEY, null) ?: return

        if (BudgetNotificationManager.showBudgetExceeded(
                context,
                limit,
                total,
                bypassSchedule = true
            )
        ) {
            BudgetNotificationManager.clearPendingAlert(context)
        }
    }
}

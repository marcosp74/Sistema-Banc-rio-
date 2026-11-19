package star.code42

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class LocalDayRange(
    val startMillis: Long,
    val endMillis: Long,
    val key: String,
    val displayDate: String
) {
    companion object {
        fun containing(timestampMillis: Long): LocalDayRange {
            val start = Calendar.getInstance().apply {
                timeInMillis = timestampMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val end = (start.clone() as Calendar).apply {
                add(Calendar.DAY_OF_MONTH, 1)
            }
            return LocalDayRange(
                startMillis = start.timeInMillis,
                endMillis = end.timeInMillis,
                key = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(start.timeInMillis)),
                displayDate = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))
                    .format(Date(start.timeInMillis))
            )
        }
    }
}

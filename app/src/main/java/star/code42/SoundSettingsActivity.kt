package star.code42

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class SoundSettingsActivity : AppCompatActivity() {
    private lateinit var currentSoundLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sound_settings)

        currentSoundLabel = findViewById(R.id.currentSoundLabel)
        findViewById<Button>(R.id.buttonBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.buttonChooseSound).setOnClickListener { chooseSound() }
        findViewById<Button>(R.id.buttonTestSound).setOnClickListener { testSound() }
        updateSoundLabel()
    }

    private fun chooseSound() {
        val selectedUri = ExpenseRepository.preferences(this)
            .getString(ExpenseRepository.ALERT_SOUND_URI_KEY, null)
            ?.let(Uri::parse)
        val picker = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, getString(R.string.choose_alert_sound_title))
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(
                RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            )
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, selectedUri)
        }
        @Suppress("DEPRECATION")
        startActivityForResult(picker, REQUEST_ALERT_SOUND)
    }

    @Deprecated("The ringtone picker still returns its result through this API.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_ALERT_SOUND || resultCode != RESULT_OK) return

        @Suppress("DEPRECATION")
        val selectedUri = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            ?: return
        ExpenseRepository.preferences(this).edit()
            .putString(ExpenseRepository.ALERT_SOUND_URI_KEY, selectedUri.toString())
            .apply()
        updateSoundLabel(selectedUri)
        Toast.makeText(this, R.string.alert_sound_saved, Toast.LENGTH_SHORT).show()
    }

    private fun updateSoundLabel(uri: Uri? = ExpenseRepository.preferences(this)
        .getString(ExpenseRepository.ALERT_SOUND_URI_KEY, null)?.let(Uri::parse)) {
        currentSoundLabel.text = if (uri == null) {
            getString(R.string.alert_sound_default)
        } else {
            RingtoneManager.getRingtone(this, uri)?.getTitle(this)
                ?: getString(R.string.alert_sound_selected)
        }
    }

    private fun testSound() {
        val sent = BudgetNotificationManager.showBudgetExceeded(
            this,
            getString(R.string.test_limit_value),
            getString(R.string.test_total_value),
            simulation = true
        )
        if (!sent) {
            Toast.makeText(this, R.string.notifications_permission_needed, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val REQUEST_ALERT_SOUND = 43
    }
}

package star.code42

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.switchmaterial.SwitchMaterial
import java.util.UUID

class AccountSettingsActivity : AppCompatActivity() {
    private lateinit var newEmailInput: EditText
    private lateinit var pinForEmailInput: EditText
    private lateinit var currentPinInput: EditText
    private lateinit var newPinInput: EditText
    private lateinit var confirmNewPinInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_account_settings)

        newEmailInput = findViewById(R.id.newEmailInput)
        pinForEmailInput = findViewById(R.id.pinForEmailInput)
        currentPinInput = findViewById(R.id.currentPinInput)
        newPinInput = findViewById(R.id.newPinInput)
        confirmNewPinInput = findViewById(R.id.confirmNewPinInput)

        findViewById<Button>(R.id.buttonBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.buttonChangeEmail).setOnClickListener { changeEmail() }
        findViewById<Button>(R.id.buttonChangePin).setOnClickListener { changePin() }
        findViewById<Button>(R.id.buttonLogout).setOnClickListener { logOut() }
        val cloudSyncSwitch = findViewById<SwitchMaterial>(R.id.cloudSyncSwitch)
        cloudSyncSwitch.isChecked = ExpenseRepository.preferences(this)
            .getBoolean(ExpenseRepository.CLOUD_SYNC_ENABLED_KEY, false)
        cloudSyncSwitch.setOnCheckedChangeListener { button, enabled ->
            if (enabled && !SupabaseCloudSync.isConfigured()) {
                button.isChecked = false
                Toast.makeText(this, R.string.cloud_sync_not_configured, Toast.LENGTH_LONG).show()
            } else {
                ExpenseRepository.preferences(this).edit()
                    .putBoolean(ExpenseRepository.CLOUD_SYNC_ENABLED_KEY, enabled)
                    .apply()
                if (enabled) {
                    SupabaseCloudSync.syncPending(this)
                    Toast.makeText(this, R.string.cloud_sync_enabled_notice, Toast.LENGTH_LONG).show()
                }
            }
        }
        findViewById<Button>(R.id.buttonDemoCloudExpense).apply {
            visibility = if (BuildConfig.DEBUG) View.VISIBLE else View.GONE
            setOnClickListener {
                if (!cloudSyncSwitch.isChecked || !SupabaseCloudSync.isConfigured()) {
                    Toast.makeText(this@AccountSettingsActivity, R.string.cloud_sync_demo_enable, Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                runCatching {
                    ExpenseRepository.storeNotification(
                        this@AccountSettingsActivity,
                        "com.nu.production",
                        getString(R.string.cloud_sync_demo_title),
                        getString(R.string.cloud_sync_demo_text),
                        System.currentTimeMillis(),
                        "demo-${UUID.randomUUID()}"
                    )
                }.onSuccess {
                    Toast.makeText(this@AccountSettingsActivity, R.string.cloud_sync_demo_created, Toast.LENGTH_LONG).show()
                }.onFailure {
                    Toast.makeText(this@AccountSettingsActivity, R.string.cloud_sync_demo_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
        renderProfile()
    }

    private fun renderProfile() {
        findViewById<TextView>(R.id.profileSummary).text = getString(
            R.string.account_profile_summary,
            AccountRepository.displayName(this),
            AccountRepository.email(this),
            AccountRepository.phone(this),
            AccountRepository.postalCode(this)
        )
    }

    private fun changeEmail() {
        val newEmail = newEmailInput.text?.toString().orEmpty().trim()
        val currentPin = pinForEmailInput.text?.toString().orEmpty()
        if (!AccountRepository.isValidEmail(newEmail)) {
            newEmailInput.error = getString(R.string.invalid_email)
            return
        }
        if (!AccountRepository.authenticate(this, AccountRepository.email(this), currentPin)) {
            pinForEmailInput.error = getString(R.string.current_pin_incorrect)
            return
        }
        if (!AccountRepository.updateEmail(this, newEmail)) {
            Toast.makeText(this, R.string.email_update_failed, Toast.LENGTH_LONG).show()
            return
        }
        pinForEmailInput.text?.clear()
        newEmailInput.text?.clear()
        renderProfile()
        Toast.makeText(this, R.string.email_updated, Toast.LENGTH_SHORT).show()
    }

    private fun changePin() {
        val oldPin = currentPinInput.text?.toString().orEmpty()
        val newPin = newPinInput.text?.toString().orEmpty()
        val confirmation = confirmNewPinInput.text?.toString().orEmpty()
        if (!AccountRepository.authenticate(this, AccountRepository.email(this), oldPin)) {
            currentPinInput.error = getString(R.string.current_pin_incorrect)
            return
        }
        if (!AccountRepository.isValidPin(newPin)) {
            newPinInput.error = getString(R.string.invalid_pin)
            return
        }
        if (newPin != confirmation) {
            confirmNewPinInput.error = getString(R.string.pin_confirmation_mismatch)
            return
        }
        if (!AccountRepository.updatePin(this, newPin)) {
            Toast.makeText(this, R.string.pin_update_failed, Toast.LENGTH_LONG).show()
            return
        }
        currentPinInput.text?.clear()
        newPinInput.text?.clear()
        confirmNewPinInput.text?.clear()
        Toast.makeText(this, R.string.pin_updated, Toast.LENGTH_SHORT).show()
    }

    private fun logOut() {
        startActivity(Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }
}

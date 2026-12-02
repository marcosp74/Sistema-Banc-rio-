package star.code42

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class LoginActivity : AppCompatActivity() {
    private lateinit var nameInput: EditText
    private lateinit var emailInput: EditText
    private lateinit var phoneInput: EditText
    private lateinit var postalCodeInput: EditText
    private lateinit var pinInput: EditText
    private lateinit var confirmPinInput: EditText
    private lateinit var authTitle: TextView
    private lateinit var authSubtitle: TextView
    private lateinit var localAccountNote: TextView
    private lateinit var authOptions: View
    private lateinit var authForm: View
    private var registrationMode = false
    private var replaceExistingAccount = false

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        nameInput = findViewById(R.id.nameInput)
        emailInput = findViewById(R.id.emailInput)
        phoneInput = findViewById(R.id.phoneInput)
        postalCodeInput = findViewById(R.id.postalCodeInput)
        pinInput = findViewById(R.id.pinInput)
        confirmPinInput = findViewById(R.id.confirmPinInput)
        authTitle = findViewById(R.id.authTitle)
        authSubtitle = findViewById(R.id.authSubtitle)
        localAccountNote = findViewById(R.id.localAccountNote)
        authOptions = findViewById(R.id.authOptions)
        authForm = findViewById(R.id.authFormCard)

        findViewById<Button>(R.id.buttonAuthenticate).setOnClickListener { authenticateOrRegister() }
        findViewById<Button>(R.id.buttonLoginOption).setOnClickListener { openLogin() }
        findViewById<Button>(R.id.buttonRegistrationOption).setOnClickListener {
            selectRegistration()
        }
        findViewById<Button>(R.id.buttonBackToAuthOptions).setOnClickListener {
            showAuthOptions()
        }
        showAuthOptions()
    }

    private fun showAuthOptions() {
        registrationMode = false
        replaceExistingAccount = false
        clearInputValues()
        authOptions.visibility = View.VISIBLE
        authForm.visibility = View.GONE
        authTitle.setText(R.string.welcome_title)
        authSubtitle.setText(R.string.auth_choice_subtitle)
    }

    private fun openLogin() {
        registrationMode = false
        replaceExistingAccount = false
        clearInputValues()
        emailInput.setText(AccountRepository.email(this))
        showAuthForm()
    }

    private fun selectRegistration() {
        if (!AccountRepository.hasAccount(this)) {
            openRegistration(replaceExisting = false)
            return
        }

        AlertDialog.Builder(this)
            .setTitle(R.string.replace_account_confirmation_title)
            .setMessage(R.string.replace_account_confirmation_message)
            .setNegativeButton(R.string.cancel_button, null)
            .setPositiveButton(R.string.replace_account_button) { _, _ ->
                openRegistration(replaceExisting = true)
            }
            .show()
    }

    private fun openRegistration(replaceExisting: Boolean) {
        registrationMode = true
        replaceExistingAccount = replaceExisting
        clearInputValues()
        showAuthForm()
    }

    private fun showAuthForm() {
        authOptions.visibility = View.GONE
        authForm.visibility = View.VISIBLE
        configureMode()
    }

    private fun clearInputValues() {
        nameInput.text?.clear()
        emailInput.text?.clear()
        phoneInput.text?.clear()
        postalCodeInput.text?.clear()
        pinInput.text?.clear()
        confirmPinInput.text?.clear()
    }

    private fun configureMode() {
        val registrationFields = listOf(
            nameInput,
            phoneInput,
            postalCodeInput,
            confirmPinInput
        )
        registrationFields.forEach { it.visibility = if (registrationMode) View.VISIBLE else View.GONE }
        localAccountNote.visibility = if (registrationMode) View.VISIBLE else View.GONE
        authTitle.setText(if (registrationMode) R.string.create_account_title else R.string.login_title)
        authSubtitle.setText(
            if (registrationMode) R.string.create_account_subtitle
            else R.string.login_subtitle
        )
        findViewById<Button>(R.id.buttonAuthenticate).setText(
            if (registrationMode) R.string.create_account_button else R.string.login_button
        )
        if (!registrationMode) emailInput.setText(AccountRepository.email(this))
    }

    private fun authenticateOrRegister() {
        val email = emailInput.text?.toString().orEmpty().trim()
        val pin = pinInput.text?.toString().orEmpty()
        if (!AccountRepository.isValidEmail(email)) {
            emailInput.error = getString(R.string.invalid_email)
            return
        }
        if (!AccountRepository.isValidPin(pin)) {
            pinInput.error = getString(R.string.invalid_pin)
            return
        }

        if (registrationMode) {
            registerAccount(email, pin)
            return
        }

        if (!AccountRepository.authenticate(this, email, pin)) {
            Toast.makeText(this, R.string.login_failed, Toast.LENGTH_LONG).show()
            pinInput.text?.clear()
            return
        }
        openMain()
    }

    private fun registerAccount(email: String, pin: String) {
        val name = nameInput.text?.toString().orEmpty().trim()
        val phone = phoneInput.text?.toString().orEmpty()
        val postalCode = postalCodeInput.text?.toString().orEmpty()

        if (!AccountRepository.isValidName(name)) {
            nameInput.error = getString(R.string.invalid_full_name)
            return
        }
        if (!AccountRepository.isValidPhone(phone)) {
            phoneInput.error = getString(R.string.invalid_phone)
            return
        }
        if (!AccountRepository.isValidPostalCode(postalCode)) {
            postalCodeInput.error = getString(R.string.invalid_postal_code)
            return
        }
        if (pin != confirmPinInput.text?.toString().orEmpty()) {
            confirmPinInput.error = getString(R.string.pin_confirmation_mismatch)
            return
        }

        if (!AccountRepository.register(
                this,
                name,
                email,
                phone,
                postalCode,
                pin,
                replaceExistingAccount
            )
        ) {
            Toast.makeText(this, R.string.account_creation_failed, Toast.LENGTH_LONG).show()
            return
        }
        openMain()
    }

    private fun openMain() {
        pinInput.text?.clear()
        confirmPinInput.text?.clear()
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}

package star.code42

import android.content.Context
import android.os.Build
import android.util.Base64
import android.util.Patterns
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object AccountRepository {
    private const val PREFERENCES = "meu_controle_account"
    private const val EMAIL_KEY = "email"
    private const val NAME_KEY = "display_name"
    private const val PHONE_KEY = "phone"
    private const val POSTAL_CODE_KEY = "postal_code"
    private const val SALT_KEY = "pin_salt"
    private const val HASH_KEY = "pin_hash"
    private const val ALGORITHM_KEY = "pin_algorithm"
    private const val ITERATIONS = 150_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_LENGTH_BYTES = 16

    fun hasAccount(context: Context): Boolean =
        preferences(context).contains(EMAIL_KEY) && preferences(context).contains(HASH_KEY)

    fun email(context: Context): String = preferences(context).getString(EMAIL_KEY, "").orEmpty()

    fun displayName(context: Context): String =
        preferences(context).getString(NAME_KEY, "").orEmpty()

    fun phone(context: Context): String = preferences(context).getString(PHONE_KEY, "").orEmpty()

    fun postalCode(context: Context): String =
        preferences(context).getString(POSTAL_CODE_KEY, "").orEmpty()

    fun isValidEmail(value: String): Boolean =
        Patterns.EMAIL_ADDRESS.matcher(value.trim()).matches()

    fun isValidName(value: String): Boolean =
        value.trim().split(Regex("\\s+")).count { it.isNotBlank() } >= 2 && value.trim().length <= 80

    fun isValidPhone(value: String): Boolean = value.filter(Char::isDigit).length in 10..11

    fun isValidPostalCode(value: String): Boolean = value.filter(Char::isDigit).length == 8

    fun isValidPin(value: String): Boolean = value.matches(Regex("\\d{4,8}"))

    fun register(
        context: Context,
        name: String,
        email: String,
        phone: String,
        postalCode: String,
        pin: String,
        replaceExistingAccount: Boolean = false
    ): Boolean {
        if ((hasAccount(context) && !replaceExistingAccount) || !isValidName(name) || !isValidEmail(email) ||
            !isValidPhone(phone) || !isValidPostalCode(postalCode) || !isValidPin(pin)
        ) {
            return false
        }
        val salt = ByteArray(SALT_LENGTH_BYTES).also(SecureRandom()::nextBytes)
        val algorithm = if (Build.VERSION.SDK_INT >= 26) "PBKDF2WithHmacSHA256" else "PBKDF2WithHmacSHA1"
        val hash = deriveHash(pin, salt, algorithm)
        return preferences(context).edit()
            .putString(EMAIL_KEY, normalizeEmail(email))
            .putString(NAME_KEY, name.trim())
            .putString(PHONE_KEY, phone.filter(Char::isDigit))
            .putString(POSTAL_CODE_KEY, postalCode.filter(Char::isDigit))
            .putString(SALT_KEY, encode(salt))
            .putString(HASH_KEY, encode(hash))
            .putString(ALGORITHM_KEY, algorithm)
            .commit()
    }

    fun authenticate(context: Context, email: String, pin: String): Boolean {
        if (!isValidPin(pin)) return false
        val preferences = preferences(context)
        if (normalizeEmail(email) != preferences.getString(EMAIL_KEY, null)) return false
        val salt = preferences.getString(SALT_KEY, null)?.let(::decode) ?: return false
        val expected = preferences.getString(HASH_KEY, null)?.let(::decode) ?: return false
        val algorithm = preferences.getString(ALGORITHM_KEY, null) ?: return false
        val actual = deriveHash(pin, salt, algorithm)
        return MessageDigest.isEqual(expected, actual)
    }

    fun updateEmail(context: Context, newEmail: String): Boolean {
        if (!isValidEmail(newEmail)) return false
        return preferences(context).edit()
            .putString(EMAIL_KEY, normalizeEmail(newEmail))
            .commit()
    }

    fun updatePin(context: Context, newPin: String): Boolean {
        if (!isValidPin(newPin)) return false
        val preferences = preferences(context)
        if (!preferences.contains(EMAIL_KEY)) return false
        val salt = ByteArray(SALT_LENGTH_BYTES).also(SecureRandom()::nextBytes)
        val algorithm = if (Build.VERSION.SDK_INT >= 26) "PBKDF2WithHmacSHA256" else "PBKDF2WithHmacSHA1"
        val hash = deriveHash(newPin, salt, algorithm)
        return preferences.edit()
            .putString(SALT_KEY, encode(salt))
            .putString(HASH_KEY, encode(hash))
            .putString(ALGORITHM_KEY, algorithm)
            .commit()
    }

    private fun deriveHash(pin: String, salt: ByteArray, algorithm: String): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    private fun normalizeEmail(value: String): String = value.trim().lowercase(Locale.ROOT)

    private fun encode(value: ByteArray): String = Base64.encodeToString(value, Base64.NO_WRAP)

    private fun decode(value: String): ByteArray = Base64.decode(value, Base64.NO_WRAP)
}

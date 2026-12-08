package star.code42

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Sincroniza, com autenticação e RLS, apenas os campos classificados de novos lançamentos. */
internal object SupabaseCloudSync {
    private const val TOKEN_PREFS = "supabase_session"
    private const val REFRESH_TOKEN_KEY = "encrypted_refresh_token"
    private const val KEY_ALIAS = "starcode42_supabase_session_key"
    private const val AES_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val REQUEST_TIMEOUT_MS = 15_000

    private val executor = Executors.newSingleThreadExecutor()
    private val sessionLock = Any()

    @Volatile
    private var cachedSession: Session? = null

    private data class Session(
        val accessToken: String,
        val userId: String,
        val expiresAtMillis: Long
    )

    private data class HttpResult(val status: Int, val body: String)

    fun isConfigured(): Boolean = projectUrlOrNull() != null && BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()

    fun syncPending(context: Context) {
        val appContext = context.applicationContext
        if (!isConfigured() || !ExpenseRepository.preferences(appContext)
                .getBoolean(ExpenseRepository.CLOUD_SYNC_ENABLED_KEY, false)) return

        executor.execute {
            try {
                syncPendingNow(appContext)
            } catch (_: Exception) {
                // A próxima ativação ou novo lançamento tenta novamente. Nunca registrar dados do lançamento.
            }
        }
    }

    private fun syncPendingNow(context: Context) {
        val database = ExpenseDatabase.get(context)
        val pending = database.pendingCloudExpenses(context)
        if (pending.isEmpty()) return

        val session = session(context)
        for (expense in pending) {
            val result = insertExpense(session, expense)
            val isDuplicate = result.status == HttpURLConnection.HTTP_CONFLICT &&
                runCatching { JSONObject(result.body).optString("code") == "23505" }.getOrDefault(false)
            if ((result.status in 200..299) || isDuplicate) {
                database.markCloudExpenseSynced(context, expense.notificationId)
            } else {
                throw IOException("Não foi possível sincronizar os lançamentos.")
            }
        }
    }

    private fun session(context: Context): Session = synchronized(sessionLock) {
        val now = System.currentTimeMillis()
        cachedSession?.takeIf { it.expiresAtMillis > now + 30_000 }?.let { return it }

        val storedRefreshToken = readEncryptedRefreshToken(context)
        val response = if (storedRefreshToken == null) {
            authRequest("/auth/v1/signup", JSONObject().put("data", JSONObject()).toString())
        } else {
            authRequest(
                "/auth/v1/token?grant_type=refresh_token",
                JSONObject().put("refresh_token", storedRefreshToken).toString()
            )
        }
        if (response.status !in 200..299) throw IOException("Não foi possível autenticar no Supabase.")

        val json = JSONObject(response.body)
        val accessToken = json.optString("access_token")
        val refreshToken = json.optString("refresh_token")
        val userId = json.optJSONObject("user")?.optString("id").orEmpty()
        if (accessToken.isBlank() || refreshToken.isBlank() || userId.isBlank()) {
            throw IOException("A resposta de autenticação está incompleta.")
        }
        saveEncryptedRefreshToken(context, refreshToken)
        Session(
            accessToken = accessToken,
            userId = userId,
            expiresAtMillis = now + json.optLong("expires_in", 3600L) * 1000L
        ).also { cachedSession = it }
    }

    private fun insertExpense(session: Session, expense: ExpenseDatabase.CloudExpense): HttpResult {
        val payload = JSONObject()
            .put("user_id", session.userId)
            .put("source_notification_id", expense.notificationId)
            .put("received_at", formatTimestamp(expense.receivedAtMillis))
            .put("type", expense.type)
            .put("status", expense.status)
            .put(
                "amount",
                expense.amountCents?.let { java.math.BigDecimal.valueOf(it, 2) } ?: JSONObject.NULL
            )
            .put("establishment", expense.establishment ?: JSONObject.NULL)
            .put("latitude", expense.latitude ?: JSONObject.NULL)
            .put("longitude", expense.longitude ?: JSONObject.NULL)

        return request(
            method = "POST",
            path = "/rest/v1/expenses",
            bearerToken = session.accessToken,
            body = payload.toString()
        )
    }

    private fun authRequest(path: String, body: String): HttpResult = request(
        method = "POST",
        path = path,
        bearerToken = null,
        body = body
    )

    private fun request(
        method: String,
        path: String,
        bearerToken: String?,
        body: String
    ): HttpResult {
        val baseUrl = projectUrlOrNull() ?: throw IOException("A URL do Supabase não está configurada.")
        val apiKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
        if (apiKey.isBlank()) throw IOException("A chave pública do Supabase não está configurada.")

        val connection = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = REQUEST_TIMEOUT_MS
            readTimeout = REQUEST_TIMEOUT_MS
            doInput = true
            setRequestProperty("apikey", apiKey)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json")
            if (bearerToken != null) setRequestProperty("Authorization", "Bearer $bearerToken")
            doOutput = true
        }

        return try {
            connection.outputStream.use { output ->
                output.write(body.toByteArray(StandardCharsets.UTF_8))
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            HttpResult(status, responseText)
        } finally {
            connection.disconnect()
        }
    }

    private fun projectUrlOrNull(): String? {
        val value = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
        if (!value.startsWith("https://", ignoreCase = true)) return null
        return value
    }

    private fun formatTimestamp(millis: Long): String = SimpleDateFormat(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US
    ).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(millis))

    private fun readEncryptedRefreshToken(context: Context): String? {
        val encoded = tokenPreferences(context).getString(REFRESH_TOKEN_KEY, null) ?: return null
        return try {
            val bytes = Base64.decode(encoded, Base64.NO_WRAP)
            val ivSize = 12
            if (bytes.size <= ivSize) throw IllegalStateException("Sessão local inválida.")
            val iv = bytes.copyOfRange(0, ivSize)
            val ciphertext = bytes.copyOfRange(ivSize, bytes.size)
            val cipher = Cipher.getInstance(AES_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            tokenPreferences(context).edit().remove(REFRESH_TOKEN_KEY).apply()
            null
        }
    }

    private fun saveEncryptedRefreshToken(context: Context, token: String) {
        val cipher = Cipher.getInstance(AES_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
        val encrypted = cipher.doFinal(token.toByteArray(StandardCharsets.UTF_8))
        val combined = cipher.iv + encrypted
        val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
        check(tokenPreferences(context).edit().putString(REFRESH_TOKEN_KEY, encoded).commit())
    }

    private fun encryptionKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun tokenPreferences(context: Context) =
        context.getSharedPreferences(TOKEN_PREFS, Context.MODE_PRIVATE)
}

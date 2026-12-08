package star.code42

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject
import java.io.File
import java.math.BigDecimal

/** Banco local dos registros de notificações e importação única do histórico antigo. */
internal class ExpenseDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    data class CloudExpense(
        val notificationId: String,
        val receivedAtMillis: Long,
        val type: String,
        val status: String,
        val amountCents: Long?,
        val establishment: String?,
        val latitude: Double?,
        val longitude: Double?
    )

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE notification_records (
            notification_id TEXT NOT NULL PRIMARY KEY,
            package_name TEXT NOT NULL,
            received_at_ms INTEGER NOT NULL CHECK(received_at_ms >= 0),
            original_title TEXT NOT NULL DEFAULT '', original_text TEXT NOT NULL DEFAULT '',
            transaction_type TEXT NOT NULL DEFAULT 'nao_identificado',
            transaction_status TEXT NOT NULL DEFAULT 'nao_identificado',
            amount_cents INTEGER CHECK(amount_cents IS NULL OR amount_cents >= 0),
            merchant TEXT, latitude REAL, longitude REAL, accuracy_meters REAL,
            cloud_sync_state INTEGER NOT NULL DEFAULT 0 CHECK(cloud_sync_state IN (0,1,2)),
            CHECK ((latitude IS NULL AND longitude IS NULL AND accuracy_meters IS NULL) OR
              (latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180
               AND accuracy_meters BETWEEN 0 AND 10000))
        )""".trimIndent())
        db.execSQL("CREATE INDEX idx_records_received ON notification_records(received_at_ms)")
        db.execSQL("CREATE INDEX idx_records_report ON notification_records(transaction_type, transaction_status, received_at_ms)")
        db.execSQL("CREATE TABLE storage_metadata (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE notification_records ADD COLUMN cloud_sync_state INTEGER NOT NULL DEFAULT 0 CHECK(cloud_sync_state IN (0,1,2))")
        }
    }

    @Synchronized
    fun databaseWithLegacyImport(context: Context): SQLiteDatabase {
        val db = writableDatabase
        val done = db.rawQuery("SELECT value FROM storage_metadata WHERE key=?", arrayOf(IMPORT_KEY)).use {
            it.moveToFirst()
        }
        if (done) return db

        db.beginTransaction()
        try {
            val legacy = File(context.filesDir, LEGACY_FILE)
            if (legacy.exists()) {
                legacy.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        if (line.isBlank()) throw IllegalStateException("Histórico antigo inválido; banco não foi alterado.")
                        val record = try { JSONObject(line) } catch (_: Exception) {
                            throw IllegalStateException("Histórico antigo inválido; banco não foi alterado.")
                        }
                        if (!record.has("identificador") || record.isNull("identificador") ||
                            !record.has("data_recebimento")) {
                            throw IllegalStateException("Histórico antigo inválido; banco não foi alterado.")
                        }
                        // O histórico antigo substituía duplicados pelo último registro.
                        insertRecord(db, record, replace = true)
                    }
                }
            }
            db.execSQL("INSERT INTO storage_metadata(key,value) VALUES(?,?)", arrayOf(IMPORT_KEY, "done"))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return db
    }

    fun save(record: JSONObject, context: Context, syncToCloud: Boolean = false) {
        insertRecord(databaseWithLegacyImport(context), record, replace = true, syncToCloud = syncToCloud)
    }

    @Synchronized
    fun pendingCloudExpenses(context: Context): List<CloudExpense> {
        val db = databaseWithLegacyImport(context)
        val pending = mutableListOf<CloudExpense>()
        db.rawQuery(
            "SELECT notification_id, received_at_ms, transaction_type, transaction_status, amount_cents, merchant, latitude, longitude FROM notification_records WHERE cloud_sync_state=1 ORDER BY received_at_ms",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val amountIndex = cursor.getColumnIndexOrThrow("amount_cents")
                val merchantIndex = cursor.getColumnIndexOrThrow("merchant")
                val latitudeIndex = cursor.getColumnIndexOrThrow("latitude")
                val longitudeIndex = cursor.getColumnIndexOrThrow("longitude")
                pending += CloudExpense(
                    notificationId = cursor.getString(0),
                    receivedAtMillis = cursor.getLong(1),
                    type = cursor.getString(2),
                    status = cursor.getString(3),
                    amountCents = if (cursor.isNull(amountIndex)) null else cursor.getLong(amountIndex),
                    establishment = if (cursor.isNull(merchantIndex)) null else cursor.getString(merchantIndex),
                    latitude = if (cursor.isNull(latitudeIndex)) null else cursor.getDouble(latitudeIndex),
                    longitude = if (cursor.isNull(longitudeIndex)) null else cursor.getDouble(longitudeIndex)
                )
            }
        }
        return pending
    }

    @Synchronized
    fun markCloudExpenseSynced(context: Context, notificationId: String) {
        val values = ContentValues().apply { put("cloud_sync_state", 2) }
        writableDatabase.update(
            "notification_records", values, "notification_id=? AND cloud_sync_state=1", arrayOf(notificationId)
        )
    }

    fun records(context: Context, start: Long, end: Long): String {
        val db = databaseWithLegacyImport(context)
        val records = org.json.JSONArray()
        db.rawQuery("""SELECT * FROM notification_records
            WHERE received_at_ms >= ? AND received_at_ms < ? ORDER BY received_at_ms""",
            arrayOf(start.toString(), end.toString())).use { cursor ->
            while (cursor.moveToNext()) {
                val item = JSONObject()
                item.put("identificador", cursor.getString(cursor.getColumnIndexOrThrow("notification_id")))
                item.put("data_recebimento", cursor.getLong(cursor.getColumnIndexOrThrow("received_at_ms")))
                item.put("tipo", cursor.getString(cursor.getColumnIndexOrThrow("transaction_type")))
                item.put("status", cursor.getString(cursor.getColumnIndexOrThrow("transaction_status")))
                val amount = cursor.getColumnIndexOrThrow("amount_cents")
                item.put("valor", if (cursor.isNull(amount)) JSONObject.NULL else
                    BigDecimal.valueOf(cursor.getLong(amount), 2).toPlainString())
                val merchant = cursor.getColumnIndexOrThrow("merchant")
                item.put("estabelecimento", if (cursor.isNull(merchant)) JSONObject.NULL else cursor.getString(merchant))
                val latitude = cursor.getColumnIndexOrThrow("latitude")
                if (!cursor.isNull(latitude)) {
                    item.put("localizacao", JSONObject().put("latitude", cursor.getDouble(latitude))
                        .put("longitude", cursor.getDouble(cursor.getColumnIndexOrThrow("longitude"))))
                }
                records.put(item)
            }
        }
        return records.toString()
    }

    private fun insertRecord(
        db: SQLiteDatabase,
        record: JSONObject,
        replace: Boolean,
        syncToCloud: Boolean = false
    ) {
        val id = record.optString("identificador")
        val timestamp = record.opt("data_recebimento")
        val timestampMillis = try { BigDecimal(timestamp?.toString() ?: "").longValueExact() }
            catch (_: Exception) { throw IllegalStateException("Data antiga inválida; banco não foi alterado.") }
        if (id.isBlank() || timestamp !is Number || timestampMillis < 0) {
            throw IllegalStateException("Registro de notificação inválido.")
        }
        val values = ContentValues().apply {
            put("notification_id", id)
            put("package_name", record.optString("pacote", ""))
            put("received_at_ms", timestampMillis)
            put("original_title", record.optString("titulo", ""))
            put("original_text", record.optString("texto", ""))
            put("transaction_type", record.optString("tipo", "nao_identificado"))
            put("transaction_status", record.optString("status", "nao_identificado"))
            put("cloud_sync_state", if (syncToCloud) 1 else 0)
            val amount = record.opt("valor")
            if (amount == null || amount == JSONObject.NULL) putNull("amount_cents") else {
                if (amount !is String) throw IllegalStateException("Valor antigo inválido; banco não foi alterado.")
                val cents = try { BigDecimal(amount.toString()).movePointRight(2).longValueExact() }
                catch (_: Exception) { throw IllegalStateException("Valor antigo inválido; banco não foi alterado.") }
                if (cents < 0) throw IllegalStateException("Valor antigo inválido; banco não foi alterado.")
                put("amount_cents", cents)
            }
            val merchant = record.opt("estabelecimento")
            if (merchant == null || merchant == JSONObject.NULL) putNull("merchant") else put("merchant", merchant.toString())
            val location = record.optJSONObject("localizacao")
            if (location != null) {
                val lat = location.optDouble("latitude", Double.NaN)
                val lon = location.optDouble("longitude", Double.NaN)
                val accuracy = location.optDouble("precisao", Double.NaN)
                if (!lat.isFinite() || !lon.isFinite() || !accuracy.isFinite() ||
                    lat !in -90.0..90.0 || lon !in -180.0..180.0 || accuracy !in 0.0..10000.0) {
                    throw IllegalStateException("Localização antiga inválida; banco não foi alterado.")
                }
                put("latitude", lat); put("longitude", lon); put("accuracy_meters", accuracy)
            } else {
                putNull("latitude"); putNull("longitude"); putNull("accuracy_meters")
            }
        }
        val conflict = if (replace) SQLiteDatabase.CONFLICT_REPLACE else SQLiteDatabase.CONFLICT_IGNORE
        if (db.insertWithOnConflict("notification_records", null, values, conflict) == -1L && !replace) {
            throw IllegalStateException("Não foi possível importar o histórico antigo.")
        }
    }

    companion object {
        private const val DATABASE_NAME = "starcode42.db"
        private const val DATABASE_VERSION = 2
        private const val LEGACY_FILE = "notificacoes_nubank.jsonl"
        private const val IMPORT_KEY = "legacy_jsonl_import_v1"
        @Volatile private var instance: ExpenseDatabase? = null
        fun get(context: Context): ExpenseDatabase = instance ?: synchronized(this) {
            instance ?: ExpenseDatabase(context.applicationContext).also { instance = it }
        }
    }
}

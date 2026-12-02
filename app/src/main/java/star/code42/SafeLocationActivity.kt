package star.code42

import android.Manifest
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager

class SafeLocationActivity : AppCompatActivity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.applyTo(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_safe_location)
        status = findViewById(R.id.safeLocationStatus)
        val preferences = ExpenseRepository.preferences(this)
        findViewById<Button>(R.id.buttonSafeBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.buttonLocationPermission).setOnClickListener { requestLocationAccess() }
        findViewById<Button>(R.id.buttonSetSafeLocation).setOnClickListener { saveCurrentLocation() }
        findViewById<Button>(R.id.buttonRemoveSafeLocation).setOnClickListener {
            preferences.edit().remove(ExpenseRepository.SAFE_LOCATION_LATITUDE_KEY)
                .remove(ExpenseRepository.SAFE_LOCATION_LONGITUDE_KEY).apply()
            Toast.makeText(this, R.string.safe_location_removed, Toast.LENGTH_SHORT).show()
            refreshStatus()
        }
        refreshStatus()
    }

    override fun onResume() { super.onResume(); refreshStatus() }

    private fun requestLocationAccess() {
        val missing = arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
            .filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), REQUEST_LOCATION)
        else {
            ExpenseRepository.preferences(this).edit()
                .putBoolean(ExpenseRepository.LOCATION_CAPTURE_ENABLED_KEY, true).apply()
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")))
        }
    }

    private fun saveCurrentLocation() {
        if (!hasForegroundLocation()) {
            requestLocationAccess()
            return
        }
        val current = mostRecentLocation()
        if (current == null || System.currentTimeMillis() - current.time > MAX_LOCATION_AGE_MS) {
            Toast.makeText(this, R.string.safe_location_not_available, Toast.LENGTH_LONG).show()
            return
        }
        ExpenseRepository.preferences(this).edit()
            .putString(ExpenseRepository.SAFE_LOCATION_LATITUDE_KEY, current.latitude.toString())
            .putString(ExpenseRepository.SAFE_LOCATION_LONGITUDE_KEY, current.longitude.toString())
            .apply()
        Toast.makeText(this, R.string.safe_location_saved, Toast.LENGTH_SHORT).show()
        refreshStatus()
    }

    private fun mostRecentLocation(): Location? {
        val manager = getSystemService(LOCATION_SERVICE) as LocationManager
        return try {
            manager.getProviders(true).mapNotNull { provider ->
                try { manager.getLastKnownLocation(provider) } catch (_: SecurityException) { null }
            }.maxByOrNull { it.time }
        } catch (_: SecurityException) { null }
    }

    private fun hasForegroundLocation() = listOf(Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.ACCESS_FINE_LOCATION).any {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun refreshStatus() {
        val prefs = ExpenseRepository.preferences(this)
        val lat = prefs.getString(ExpenseRepository.SAFE_LOCATION_LATITUDE_KEY, null)
        val lon = prefs.getString(ExpenseRepository.SAFE_LOCATION_LONGITUDE_KEY, null)
        status.text = if (lat != null && lon != null) {
            getString(R.string.safe_location_status_saved)
        } else {
            getString(R.string.safe_location_status_missing)
        }
    }

    companion object {
        private const val REQUEST_LOCATION = 81
        private const val MAX_LOCATION_AGE_MS = 3 * 60 * 1000L
    }
}

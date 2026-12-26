package dev.findmetester.sdk

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.util.Base64
import android.util.Log
import androidx.work.*
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * FindMeTester SDK
 *
 * Integrates your Android app with the FindMeTester testing platform.
 * - On first init: sends app metadata (name, icon, package name) to backend
 * - Daily heartbeat: WorkManager job sends "still installed" signal every 24h
 *
 * No extra permissions required.
 *
 * Usage:
 *   class MyApp : Application() {
 *       override fun onCreate() {
 *           super.onCreate()
 *           FindMeTester.init(this, "fmt_your_sdk_key")
 *       }
 *   }
 */
object FindMeTester {
    private const val TAG = "FindMeTester"
    private const val BASE_URL = "https://findmetester.dev/api"
    private const val PREF_NAME = "findmetester_prefs"
    private const val KEY_REGISTERED = "app_registered"
    private const val KEY_REGISTERED_VERSION = "app_registered_version"
    private const val ICON_MAX_SIZE = 128
    private const val HEARTBEAT_WORK_NAME = "findmetester_heartbeat"

    private var sdkKey: String = ""

    /**
     * Initialize the SDK. Call this in Application.onCreate().
     * Safe to call multiple times — registers once per version, heartbeat always scheduled.
     */
    fun init(app: Application, sdkKey: String) {
        if (sdkKey.isBlank()) {
            Log.e(TAG, "SDK key cannot be empty")
            return
        }

        this.sdkKey = sdkKey

        // Store SDK key for WorkManager access
        app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString("sdk_key", sdkKey).apply()

        // Registration — background thread
        Thread {
            try {
                registerIfNeeded(app)
            } catch (e: Exception) {
                Log.w(TAG, "Registration failed: ${e.message}")
            }
        }.start()

        // Schedule daily heartbeat
        scheduleHeartbeat(app)

        Log.d(TAG, "FindMeTester SDK initialized")
    }

    // ── Registration ──

    private fun registerIfNeeded(context: Context) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val pm = context.packageManager
        val packageName = context.packageName

        val versionName = try {
            pm.getPackageInfo(packageName, 0).versionName ?: "unknown"
        } catch (e: PackageManager.NameNotFoundException) {
            "unknown"
        }

        val registeredVersion = prefs.getString(KEY_REGISTERED_VERSION, null)
        if (prefs.getBoolean(KEY_REGISTERED, false) && registeredVersion == versionName) {
            return
        }

        val appInfo = pm.getApplicationInfo(packageName, 0)
        val appName = pm.getApplicationLabel(appInfo).toString()

        val iconBase64 = try {
            val drawable = pm.getApplicationIcon(appInfo)
            val bitmap = if (drawable is BitmapDrawable) {
                drawable.bitmap
            } else {
                val bmp = Bitmap.createBitmap(ICON_MAX_SIZE, ICON_MAX_SIZE, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
                bmp
            }
            val scaled = if (bitmap.width > ICON_MAX_SIZE || bitmap.height > ICON_MAX_SIZE) {
                Bitmap.createScaledBitmap(bitmap, ICON_MAX_SIZE, ICON_MAX_SIZE, true)
            } else bitmap

            val stream = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, 90, stream)
            Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to encode icon: ${e.message}")
            null
        }

        val json = JSONObject().apply {
            put("sdkKey", sdkKey)
            put("packageName", packageName)
            put("appName", appName)
            if (iconBase64 != null) put("appIcon", iconBase64)
            put("versionName", versionName)
        }

        post("$BASE_URL/sdk/register", json)?.let {
            if (it == 200) {
                prefs.edit()
                    .putBoolean(KEY_REGISTERED, true)
                    .putString(KEY_REGISTERED_VERSION, versionName)
                    .apply()
                Log.d(TAG, "Registered: $appName ($packageName)")
            }
        }
    }

    // ── Heartbeat ──

    private fun scheduleHeartbeat(app: Application) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val heartbeatWork = PeriodicWorkRequestBuilder<HeartbeatWorker>(
            24, TimeUnit.HOURS,
            1, TimeUnit.HOURS // flex interval — can run within last 1h of period
        )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(app).enqueueUniquePeriodicWork(
            HEARTBEAT_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP, // don't restart if already scheduled
            heartbeatWork
        )
    }

    // ── HTTP helper ──

    private fun post(endpoint: String, json: JSONObject): Int? {
        val conn = URL(endpoint).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.outputStream.use { it.write(json.toString().toByteArray()) }
            conn.responseCode
        } catch (e: Exception) {
            Log.w(TAG, "HTTP failed: ${e.message}")
            null
        } finally {
            conn.disconnect()
        }
    }

    /**
     * WorkManager worker that sends a daily heartbeat.
     * Runs even if the app isn't in foreground — as long as it's installed.
     */
    class HeartbeatWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
        override fun doWork(): Result {
            val prefs = applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val key = prefs.getString("sdk_key", null) ?: return Result.failure()
            val packageName = applicationContext.packageName

            val json = JSONObject().apply {
                put("sdkKey", key)
                put("packageName", packageName)
                put("timestamp", System.currentTimeMillis())
            }

            val code = post("$BASE_URL/sdk/heartbeat", json)
            return if (code == 200) {
                Log.d(TAG, "Heartbeat sent for $packageName")
                Result.success()
            } else {
                Log.w(TAG, "Heartbeat failed: $code")
                Result.retry()
            }
        }

        private fun post(endpoint: String, json: JSONObject): Int? {
            val conn = URL(endpoint).openConnection() as HttpURLConnection
            return try {
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true
                conn.connectTimeout = 10_000
                conn.readTimeout = 10_000
                conn.outputStream.use { it.write(json.toString().toByteArray()) }
                conn.responseCode
            } catch (e: Exception) {
                null
            } finally {
                conn.disconnect()
            }
        }
    }
}

package com.nibras.alhaqq

import com.nibras.alhaqq.BuildConfig

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var webView: WebView
    private var nativeReminderKind: String? = null
    private var nativeReminderTitle: String? = null
    private var nativeReminderBody: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nativeReminderKind = intent?.getStringExtra("nibras_kind")
        nativeReminderTitle = intent?.getStringExtra("nibras_title")
        nativeReminderBody = intent?.getStringExtra("nibras_body")
        createNotificationChannel()
        requestPermissionsIfNeeded()
        recordOpen()
        scheduleRecurringReminders()

        webView = WebView(this)
        setContentView(webView)
        configureWebView(webView)
        webView.addJavascriptInterface(NibrasBridge(this), "NibrasAndroid")
        webView.loadUrl("file:///android_asset/index.html")
    }

    private fun jsString(value: String): String {
        val escaped = value
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "\\n")
            .replace("\r", "")
        return "'$escaped'"
    }

    private fun configureWebView(view: WebView) {
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.allowFileAccess = true
        view.settings.allowContentAccess = true
        view.settings.mediaPlaybackRequiresUserGesture = false
        view.settings.cacheMode = WebSettings.LOAD_DEFAULT
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (request.url.scheme == "file") {
                    view.loadUrl(request.url.toString())
                    return true
                }
                return false
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                schedulePrayersFromPage(view)
                if (nativeReminderKind != null) {
                    val kind = nativeReminderKind ?: "reminder"
                    val title = jsString(nativeReminderTitle ?: "")
                    val body = jsString(nativeReminderBody ?: "")
                    view.evaluateJavascript(
                        "setTimeout(function(){if(typeof showNativeReminder==='function')showNativeReminder('$kind',$title,$body)},350)",
                        null
                    )
                }
            }
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback
            ) {
                callback.invoke(origin, true, false)
            }
        }
    }

    private fun schedulePrayersFromPage(view: WebView) {
        val script = """
            (function(){
              if(typeof calcPrayerForDate !== 'function') return '[]';
              var out=[];
              var d=new Date();
              for(var i=0;i<30;i++){
                var x=new Date(d.getFullYear(),d.getMonth(),d.getDate()+i);
                var key=x.getFullYear()+'-'+String(x.getMonth()+1).padStart(2,'0')+'-'+String(x.getDate()).padStart(2,'0');
                try{
                  var r=rowForDate ? rowForDate(key) : calcPrayerForDate(key);
                  out.push({date:key,fajr:r[1],dhuhr:r[3],asr:r[4],maghrib:r[5],isha:r[6]});
                }catch(e){}
              }
              return JSON.stringify(out);
            })();
        """.trimIndent()
        view.evaluateJavascript(script) { json ->
            val clean = json.trim().removePrefix("\"").removeSuffix("\"").replace("\\\"", "\"").replace("\\n", "")
            schedulePrayerJson(clean)
        }
    }

    private fun schedulePrayerJson(json: String) {
        val alarms = mutableListOf<Triple<String, String, String>>()
        try {
            val root = JSONArray(json)
            val names = listOf("fajr" to "Фаджр", "dhuhr" to "Зухр", "asr" to "Аср", "maghrib" to "Магриб", "isha" to "Иша")
            for (i in 0 until root.length()) {
                val row = root.getJSONObject(i)
                val date = row.getString("date")
                for ((key, title) in names) {
                    val time = row.optString(key)
                    if (time.matches(Regex("\\d{2}:\\d{2}"))) alarms.add(Triple(date, time, title))
                }
            }
            AlarmScheduler(this).schedulePrayerTimes(alarms)
        } catch (_: Exception) {
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                "nibras-reminders",
                "Nibras reminders",
                NotificationManager.IMPORTANCE_HIGH
            )
            channel.description = "Prayer, dhikr, and Friday reminders"
            manager.createNotificationChannel(channel)
        }
    }

    private fun requestPermissionsIfNeeded() {
        val locationPermissions = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val missingLocation = locationPermissions.any {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missingLocation) {
            ActivityCompat.requestPermissions(this, locationPermissions, 101)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarm = getSystemService(AlarmManager::class.java)
            if (!alarm.canScheduleExactAlarms()) {
                startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
            }
        }
    }

    override fun onBackPressed() {
        if (this::webView.isInitialized && webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }

    private fun recordOpen() {
        val prefs = getSharedPreferences("nibras", Context.MODE_PRIVATE)
        var installId = prefs.getString("install_id", null)
        if (installId == null) {
            installId = UUID.randomUUID().toString()
            prefs.edit().putString("install_id", installId).apply()
        }
        val endpoint = prefs.getString("analytics_endpoint", "") ?: ""
        if (endpoint.isBlank()) return
        val payload = "id=$installId&event=open&version=${BuildConfig.VERSION_NAME}"
        Executors.newSingleThreadExecutor().execute {
            try {
                val connection = URL(endpoint).openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                connection.outputStream.use { it.write(payload.toByteArray()) }
                connection.responseCode
            } catch (_: Exception) {
            }
        }
    }

    private fun scheduleRecurringReminders() {
        AlarmScheduler(this).scheduleDailyDhikr()
        AlarmScheduler(this).scheduleFridayKahf()
    }

    class NibrasBridge(private val context: Context) {
        @JavascriptInterface
        fun getLocation(): String {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
            ) {
                return "{\"error\":\"permission\"}"
            }
            val manager = context.getSystemService(LocationManager::class.java)
            val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            val location = providers
                .mapNotNull { provider ->
                    try {
                        manager.getLastKnownLocation(provider)
                    } catch (_: Exception) {
                        null
                    }
                }
                .maxByOrNull { it.time }
            return if (location != null) {
                "{\"lat\":${location.latitude},\"lon\":${location.longitude}}"
            } else {
                "{\"error\":\"unavailable\"}"
            }
        }

        @JavascriptInterface
        fun setAnalyticsEndpoint(endpoint: String) {
            context.getSharedPreferences("nibras", Context.MODE_PRIVATE)
                .edit().putString("analytics_endpoint", endpoint.trim()).apply()
        }

        @JavascriptInterface
        fun schedulePrayerJson(json: String) {
            val activity = context as? MainActivity
            activity?.runOnUiThread { activity.schedulePrayerJson(json) }
        }
    }
}

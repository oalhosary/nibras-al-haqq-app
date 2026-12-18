package com.nibras.alhaqq

import com.nibras.alhaqq.BuildConfig

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AlertDialog
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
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
        showFirstRunPermissionDialogIfNeeded()
        recordOpen()
        scheduleRecurringReminders()

        webView = WebView(this)
        setContentView(webView)
        configureWebView(webView)
        webView.addJavascriptInterface(NibrasBridge(this), "NibrasAndroid")
        webView.loadUrl("file:///android_asset/index.html")
        checkForAppUpdate()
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
              var ac={on:true,p:{'الفجر':1,'الظهر':1,'العصر':1,'المغرب':1,'العشاء':1}};
              try{var saved=JSON.parse(localStorage.getItem('nibras_adhan_cfg')||'null');if(saved){if(typeof saved.on==='boolean')ac.on=saved.on;if(saved.p)for(var name in ac.p)if(typeof saved.p[name]==='boolean'||typeof saved.p[name]==='number')ac.p[name]=saved.p[name]?1:0}}catch(e){}
              var d=new Date();
              for(var i=0;i<30;i++){
                var x=new Date(d.getFullYear(),d.getMonth(),d.getDate()+i);
                var key=x.getFullYear()+'-'+String(x.getMonth()+1).padStart(2,'0')+'-'+String(x.getDate()).padStart(2,'0');
                try{
                  var r=rowForDate ? rowForDate(key) : calcPrayerForDate(key);
                  out.push({date:key,fajr:r[1],dhuhr:r[3],asr:r[4],maghrib:r[5],isha:r[6],adhanOn:ac.on,p_fajr:ac.p['الفجر'],p_dhuhr:ac.p['الظهر'],p_asr:ac.p['العصر'],p_maghrib:ac.p['المغرب'],p_isha:ac.p['العشاء']});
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
            val names = listOf("fajr" to "الفجر", "dhuhr" to "الظهر", "asr" to "العصر", "maghrib" to "المغرب", "isha" to "العشاء")
            for (i in 0 until root.length()) {
                val row = root.getJSONObject(i)
                if (!row.optBoolean("adhanOn", true)) continue
                val date = row.getString("date")
                for ((key, title) in names) {
                    val time = row.optString(key)
                    if (row.optInt("p_$key", 1) == 1 && time.matches(Regex("\\d{2}:\\d{2}"))) {
                        alarms.add(Triple(date, time, title))
                    }
                }
            }
            AlarmScheduler(this).schedulePrayerTimes(alarms)
            AlarmScheduler(this).scheduleDhikrAfterPrayerTimes(alarms)
        } catch (_: Exception) {
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val prefs = getSharedPreferences("nibras", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("reminders_sound_v1", false)) {
                manager.deleteNotificationChannel("nibras-reminders")
            }
            val channel = NotificationChannel(
                "nibras-reminders",
                "تذكيرات نبراس",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            channel.description = "Text reminders for dhikr and Friday"
            val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            channel.setSound(
                sound,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            channel.enableVibration(false)
            channel.enableLights(false)
            manager.createNotificationChannel(channel)
            if (!prefs.getBoolean("reminders_sound_v1", false)) {
                prefs.edit().putBoolean("reminders_sound_v1", true).apply()
            }

            val updateChannel = NotificationChannel(
                "nibras-updates",
                "تحديثات نبراس",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            updateChannel.description = "إشعارات توفر إصدار جديد من التطبيق"
            updateChannel.setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            manager.createNotificationChannel(updateChannel)
        }
    }

    private fun showFirstRunPermissionDialogIfNeeded() {
        val prefs = getSharedPreferences("nibras", Context.MODE_PRIVATE)
        val alreadyShown = prefs.getBoolean("permission_dialog_v1", false)
        val missingNotification =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        val missingLocation = locationPermissionsMissing()

        if (!alreadyShown && (missingNotification || missingLocation)) {
            prefs.edit().putBoolean("permission_dialog_v1", true).apply()
            AlertDialog.Builder(this)
                .setTitle("السماح بتنبيهات نبراس")
                .setMessage("اسمح بالإشعارات لتصلك تنبيهات الأذان والأذكار والجمعة والتحديثات، واسمح بالموقع لحساب مواقيت الصلاة بدقة. سيفتح التطبيق إعدادات المنبهات الدقيقة وملء الشاشة وتشغيله بالخلفية حتى تعمل التنبيهات عند إغلاق الشاشة.")
                .setCancelable(false)
                .setPositiveButton("السماح") { _, _ -> requestNotificationThenLocation() }
                .setNegativeButton("لاحقًا") { dialog, _ -> dialog.dismiss() }
                .show()
        }
    }

    private fun locationPermissionsMissing(): Boolean {
        val locationPermissions = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        return locationPermissions.any {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestNotificationThenLocation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
        } else {
            requestLocation()
        }
    }

    private fun requestLocation() {
        if (locationPermissionsMissing()) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                101
            )
        } else {
            showAdvancedNotificationSettingsDialog()
        }
    }

    private fun requestExactAlarmIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarm = getSystemService(AlarmManager::class.java)
            if (!alarm.canScheduleExactAlarms()) {
                startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
            }
        }
    }

    private fun showAdvancedNotificationSettingsDialog() {
        AlertDialog.Builder(this)
            .setTitle("إكمال صلاحيات التنبيهات")
            .setMessage("فعّل المنبهات الدقيقة وملء الشاشة واسمح للتطبيق بالعمل في الخلفية لتصل الأذان والأذكار والأذان عند إغلاق الهاتف.")
            .setPositiveButton("المنبهات الدقيقة") { _, _ -> requestExactAlarmIfNeeded() }
            .setNeutralButton("ملء الشاشة") { _, _ ->
                if (Build.VERSION.SDK_INT >= 34) {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                } else {
                    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    })
                }
            }
            .setNegativeButton("تشغيل بالخلفية") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    })
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
            .setCancelable(true)
            .show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100) {
            requestLocation()
        } else if (requestCode == 101) {
            showAdvancedNotificationSettingsDialog()
        }
    }

    private fun checkForAppUpdate() {
        Executors.newSingleThreadExecutor().execute {
            try {
                val connection = URL(
                    "https://api.github.com/repos/oalhosary/nibras-al-haqq-app/releases/latest"
                ).openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.connectTimeout = 10000
                connection.readTimeout = 10000
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return@execute

                val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val tag = release.optString("tag_name").trim()
                val latestVersion = parseVersion(tag)
                val currentVersion = parseVersion(BuildConfig.VERSION_NAME)
                if (latestVersion <= currentVersion) return@execute

                var apkUrl = release.optString("html_url")
                val assets = release.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name").lowercase()
                        if (name.endsWith(".apk")) {
                            apkUrl = asset.optString("browser_download_url", apkUrl)
                            break
                        }
                    }
                }
                val finalUrl = apkUrl
                runOnUiThread { showUpdateAvailable(tag, finalUrl) }
            } catch (_: Exception) {
            }
        }
    }

    private fun parseVersion(tag: String): Int {
        val numbers = Regex("(\\d+)").findAll(tag).map { it.value }.toList()
        if (numbers.isEmpty()) return BuildConfig.VERSION_CODE
        val major = numbers.getOrNull(0)?.toIntOrNull() ?: 0
        val minor = numbers.getOrNull(1)?.toIntOrNull() ?: 0
        val patch = numbers.getOrNull(2)?.toIntOrNull() ?: 0
        return major * 10000 + minor * 100 + patch
    }

    private fun showUpdateAvailable(tag: String, downloadUrl: String) {
        val prefs = getSharedPreferences("nibras", Context.MODE_PRIVATE)
        val lastTag = prefs.getString("last_update_notification_tag", "")
        if (lastTag != tag) {
            prefs.edit().putString("last_update_notification_tag", tag).apply()
            val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl))
            val pending = PendingIntent.getActivity(
                this,
                9001,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(this, "nibras-updates")
                .setSmallIcon(R.mipmap.ic_launcher)
                .setLargeIcon(BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher_round))
                .setContentTitle("تحديث جديد متاح")
                .setContentText("الإصدار $tag متاح الآن")
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            ) {
                NotificationManagerCompat.from(this).notify(9001, notification)
            }
        }

        AlertDialog.Builder(this)
            .setTitle("تحديث جديد متاح")
            .setMessage("الإصدار $tag متاح الآن. هل تريد تنزيله وتثبيته؟")
            .setPositiveButton("تنزيل التحديث") { _, _ ->
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)))
            }
            .setNegativeButton("لاحقًا", null)
            .setCancelable(true)
            .show()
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
        val defaultEndpoint = "https://script.google.com/macros/s/AKfycbz6umczX9piro6CUJ0mjE1LOiEreiMkllfAXnBft6xjknvBsrfeQusjOqqOl-lQDTBN0w/exec"
        val endpoint = prefs.getString("analytics_endpoint", defaultEndpoint) ?: defaultEndpoint
        val firstOpen = !prefs.getBoolean("first_open_recorded_v1", false)
        val event = if (firstOpen) "first_open" else "app_open"
        val payload = "id=$installId&event=$event&version=${BuildConfig.VERSION_NAME}"
        if (firstOpen) prefs.edit().putBoolean("first_open_recorded_v1", true).apply()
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
        AlarmScheduler(this).scheduleDhikrTextReminders()
        AlarmScheduler(this).scheduleFridayKahf()
    }

    class NibrasBridge(private val context: Context) {
        @JavascriptInterface
        fun playAdhan(kind: String) {
            val title = if (kind == "fajr") "الفجر" else "الظهر"
            val intent = Intent(context, AdhanService::class.java).apply {
                putExtra("prayerTitle", title)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        @JavascriptInterface
        fun stopAdhan() {
            context.startService(
                Intent(context, AdhanService::class.java).setAction(AdhanService.ACTION_STOP)
            )
        }

        @JavascriptInterface
        fun shareApk(): String {
            return try {
                val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
                val apkCopy = File(sharedDir, "Nibras-Al-Haqq.apk")
                FileInputStream(context.applicationInfo.sourceDir).use { input ->
                    FileOutputStream(apkCopy).use { output -> input.copyTo(output) }
                }
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkCopy
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/vnd.android.package-archive"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "نبراس الحق — تطبيق القرآن والصلاة والأذكار")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(shareIntent, "مشاركة تطبيق نبراس")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "ok"
            } catch (_: Exception) {
                "error"
            }
        }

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

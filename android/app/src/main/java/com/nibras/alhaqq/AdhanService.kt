package com.nibras.alhaqq

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class AdhanService : Service() {
    companion object {
        const val ACTION_STOP = "com.nibras.alhaqq.ACTION_STOP_ADHAN"
    }

    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAdhan()
            return START_NOT_STICKY
        }
        val title = intent?.getStringExtra("prayerTitle") ?: ""
        createChannel()

        val adhanIntent = Intent(this, AdhanActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("nibras_title", "Время намаза: $title")
            putExtra("nibras_body", "Наступило время намаза $title")
        }
        try {
            startActivity(adhanIntent)
        } catch (_: Exception) {
        }
        val pending = PendingIntent.getActivity(
            this,
            7001,
            adhanIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, "nibras-adhan-player")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setLargeIcon(BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher_round))
            .setContentTitle("Время намаза: $title")
            .setContentText("Наступило время намаза $title")
            .setContentIntent(pending)
            .setCategory(Notification.CATEGORY_ALARM)
            .setSilent(true)
            .setOngoing(true)
            .setFullScreenIntent(pending, true)
            .build()
        startForeground(7001, notification)

        player?.release()
        val resource = if (title.contains("Фаджр")) R.raw.adhan_fajr else R.raw.adhan_normal
        player = MediaPlayer.create(this, resource)?.apply {
            setOnCompletionListener {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            setOnErrorListener { _, _, _ ->
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                true
            }
            start()
        }
        if (player == null) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    private fun stopAdhan() {
        player?.stop()
        player?.release()
        player = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                "nibras-adhan-player",
                "Adhan player",
                NotificationManager.IMPORTANCE_LOW
            )
            channel.setSound(null, null)
            channel.enableVibration(false)
            manager.createNotificationChannel(channel)
        }
    }
}

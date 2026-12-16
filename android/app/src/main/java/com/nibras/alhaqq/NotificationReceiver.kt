package com.nibras.alhaqq

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlin.math.abs

class NotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "نِبْرَاسُ الْحَقِّ"
        val body = intent.getStringExtra("body") ?: ""
        val kind = intent.getStringExtra("kind") ?: "reminder"
        val openIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("nibras_kind", kind)
            putExtra("nibras_title", title)
            putExtra("nibras_body", body)
        }
        val pending = PendingIntent.getActivity(
            context,
            abs(kind.hashCode()),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, "nibras-reminders")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setCategory(if (kind == "prayer") android.app.Notification.CATEGORY_ALARM else android.app.Notification.CATEGORY_REMINDER)
            .setFullScreenIntent(pending, kind == "prayer")
            .build()
        NotificationManagerCompat.from(context).notify(abs(kind.hashCode()), notification)
    }
}

package com.nibras.alhaqq

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class AlarmScheduler(private val context: Context) {
    fun scheduleDhikrTextReminders() {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        scheduleRepeatingText(
            alarmManager,
            2001,
            LocalTime.of(7, 0),
            "أذكار الصباح",
            "حان وقت أذكار الصباح",
            "morning-dhikr"
        )
        scheduleRepeatingText(
            alarmManager,
            2002,
            LocalTime.of(17, 0),
            "أذكار المساء",
            "حان وقت أذكار المساء",
            "evening-dhikr"
        )
    }

    private fun scheduleRepeatingText(
        alarmManager: AlarmManager,
        id: Int,
        time: LocalTime,
        title: String,
        body: String,
        kind: String
    ) {
        val intent = Intent(context, NotificationReceiver::class.java).apply {
            putExtra("title", title)
            putExtra("body", body)
            putExtra("kind", kind)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        var next = LocalDateTime.of(LocalDate.now(), time)
        if (next.isBefore(LocalDateTime.now())) next = next.plusDays(1)
        alarmManager.setRepeating(
            AlarmManager.RTC_WAKEUP,
            next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            AlarmManager.INTERVAL_DAY,
            pending
        )
    }

    fun scheduleDhikrAfterPrayerTimes(entries: List<Triple<String, String, String>>) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        entries.forEachIndexed { index, (date, time, _) ->
            val dt = try {
                LocalDateTime.of(
                    LocalDate.parse(date),
                    LocalTime.parse(time, DateTimeFormatter.ofPattern("HH:mm"))
                ).plusHours(1)
            } catch (_: Exception) {
                null
            }
            val millis = dt?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: return@forEachIndexed
            if (millis <= System.currentTimeMillis()) return@forEachIndexed
            val intent = Intent(context, NotificationReceiver::class.java).apply {
                putExtra("title", "تذكير بالأذكار")
                putExtra("body", "توقيت الأذكار الصوتي")
                putExtra("kind", "dhikr")
            }
            val pending = PendingIntent.getBroadcast(
                context,
                4000 + index,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
        }
    }

    fun schedulePrayerTimes(entries: List<Triple<String, String, String>>) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        entries.forEachIndexed { index, (date, time, title) ->
            val dt = try {
                LocalDateTime.of(
                    LocalDate.parse(date),
                    LocalTime.parse(time, DateTimeFormatter.ofPattern("HH:mm"))
                )
            } catch (_: Exception) {
                null
            }
            val millis = dt?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: return@forEachIndexed
            if (millis <= System.currentTimeMillis()) return@forEachIndexed
            val intent = Intent(context, NotificationReceiver::class.java).apply {
                putExtra("title", "حان وقت صلاة $title")
                putExtra("body", "حان الآن وقت صلاة $title")
                putExtra("kind", "prayer")
            }
            val pending = PendingIntent.getBroadcast(
                context,
                1000 + index,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
        }
    }

    fun scheduleFridayKahf() {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, NotificationReceiver::class.java).apply {
            putExtra("title", "تذكير الجمعة")
            putExtra("body", "اقرأ سورة الكهف وأكثر من الصلاة على النبي ﷺ ومن سنن يوم الجمعة المستحبة")
            putExtra("kind", "kahf")
        }
        val pending = PendingIntent.getBroadcast(
            context, 3000, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val now = LocalDateTime.now()
        var friday = now
            .with(java.time.temporal.TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY))
            .withHour(9)
            .withMinute(0)
            .withSecond(0)
        if (friday.isBefore(now)) friday = friday.plusWeeks(1)
        alarmManager.setRepeating(
            AlarmManager.RTC_WAKEUP,
            friday.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            AlarmManager.INTERVAL_DAY * 7,
            pending
        )
    }

}

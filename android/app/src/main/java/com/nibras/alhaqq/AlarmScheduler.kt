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
                putExtra("title", "Время намаза: $title")
                putExtra("body", "Наступило время намаза $title")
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

    fun scheduleDailyDhikr() {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, NotificationReceiver::class.java).apply {
            putExtra("title", "Зикр дня")
            putExtra("body", "СубханАллах ва бихамдихи")
            putExtra("kind", "dhikr")
        }
        val pending = PendingIntent.getBroadcast(
            context, 2000, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val next = nextTimeToday(LocalTime.of(8, 0))
        alarmManager.setRepeating(
            AlarmManager.RTC_WAKEUP,
            next,
            AlarmManager.INTERVAL_DAY,
            pending
        )
    }

    fun scheduleFridayKahf() {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, NotificationReceiver::class.java).apply {
            putExtra("title", "Напоминание в пятницу")
            putExtra("body", "Не забудьте прочитать суру Аль-Кахф")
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

    private fun nextTimeToday(time: LocalTime): Long {
        var dt = LocalDateTime.of(LocalDate.now(), time)
        if (dt.isBefore(LocalDateTime.now())) dt = dt.plusDays(1)
        return dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}

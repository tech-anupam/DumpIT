package dev.dumpit.anupam.data.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.AlarmManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.dumpit.anupam.data.repository.ItemRepository
import dev.dumpit.anupam.receiver.ReminderAlarmReceiver
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val itemRepository: ItemRepository
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Scheduled DumpIT reminders"
            enableVibration(true)
        }
        notificationManager.createNotificationChannel(channel)
    }

    fun canScheduleExactAlarms(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
    }

    fun scheduleReminder(itemId: Long, triggerAtMillis: Long) {
        ensureNotificationChannel()
        val pendingIntent = buildAlarmPendingIntent(itemId)
        val safeTrigger = triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 5_000L)
        if (canScheduleExactAlarms()) {
            AlarmManagerCompat.setExactAndAllowWhileIdle(
                alarmManager,
                AlarmManager.RTC_WAKEUP,
                safeTrigger,
                pendingIntent
            )
        } else {
            AlarmManagerCompat.setAndAllowWhileIdle(
                alarmManager,
                AlarmManager.RTC_WAKEUP,
                safeTrigger,
                pendingIntent
            )
        }
    }

    fun cancelReminder(itemId: Long) {
        val pendingIntent = buildAlarmPendingIntent(itemId)
        alarmManager.cancel(pendingIntent)
        notificationManager.cancel(notificationIdFor(itemId))
    }

    suspend fun rescheduleAllActiveReminders() {
        val now = System.currentTimeMillis()
        val activeItems = itemRepository.getActiveFutureReminders(now)
        activeItems.forEach { item ->
            val reminderAt = item.reminderAt
            if (reminderAt != null && reminderAt > now) {
                scheduleReminder(item.id, reminderAt)
            }
        }
    }

    private fun buildAlarmPendingIntent(itemId: Long): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(EXTRA_ITEM_ID, itemId)
        }
        return PendingIntent.getBroadcast(
            context,
            itemId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CHANNEL_ID = "dumpit_reminders"
        const val EXTRA_ITEM_ID = "extra_item_id"

        fun notificationIdFor(itemId: Long): Int = (itemId and 0x7FFFFFFFL).toInt()
    }
}

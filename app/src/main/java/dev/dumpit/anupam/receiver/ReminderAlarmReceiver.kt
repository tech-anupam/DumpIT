package dev.dumpit.anupam.receiver

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import dev.dumpit.anupam.MainActivity
import dev.dumpit.anupam.R
import dev.dumpit.anupam.data.alarm.ReminderScheduler
import dev.dumpit.anupam.data.preferences.UserSettingsRepository
import dev.dumpit.anupam.data.repository.ItemRepository
import dev.dumpit.anupam.domain.model.ItemStatus
import dev.dumpit.anupam.util.AiSpeechSpeaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ReminderAlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var itemRepository: ItemRepository
    @Inject lateinit var reminderScheduler: ReminderScheduler
    @Inject lateinit var userSettingsRepository: UserSettingsRepository
    @Inject lateinit var aiSpeechSpeaker: AiSpeechSpeaker

    override fun onReceive(context: Context, intent: Intent) {
        val itemId = intent.getLongExtra(ReminderScheduler.EXTRA_ITEM_ID, -1L)
        if (itemId <= 0L) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                reminderScheduler.ensureNotificationChannel()
                val item = itemRepository.getItemById(itemId) ?: return@launch
                if (item.status != ItemStatus.ACTIVE || item.reminderAt == null) return@launch

                val settings = userSettingsRepository.settingsFlow.first()
                itemRepository.completeAndArchive(itemId, System.currentTimeMillis())

                val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED

                if (canNotify) {
                    val notificationId = ReminderScheduler.notificationIdFor(itemId)
                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(ReminderScheduler.EXTRA_ITEM_ID, itemId)
                    }
                    val openPending = PendingIntent.getActivity(
                        context,
                        notificationId,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val doneIntent = Intent(context, ReminderActionReceiver::class.java).apply {
                        action = ReminderActionReceiver.ACTION_DONE
                        putExtra(ReminderScheduler.EXTRA_ITEM_ID, itemId)
                    }
                    val donePending = PendingIntent.getBroadcast(
                        context,
                        notificationId + 10_000,
                        doneIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val snoozeIntent = Intent(context, ReminderActionReceiver::class.java).apply {
                        action = ReminderActionReceiver.ACTION_SNOOZE
                        putExtra(ReminderScheduler.EXTRA_ITEM_ID, itemId)
                    }
                    val snoozePending = PendingIntent.getBroadcast(
                        context,
                        notificationId + 20_000,
                        snoozeIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_dumpit_launcher_fg)
                        .setContentTitle(item.title)
                        .setContentText(item.summary.ifBlank { item.folderName })
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setCategory(NotificationCompat.CATEGORY_REMINDER)
                        .setAutoCancel(true)
                        .setContentIntent(openPending)
                        .addAction(0, "Done", donePending)
                        .addAction(0, "Snooze 15m", snoozePending)
                        .build()

                    NotificationManagerCompat.from(context).notify(notificationId, notification)
                }

                if (settings.speakReminders) {
                    aiSpeechSpeaker.speak("Reminder: ${item.title}")
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

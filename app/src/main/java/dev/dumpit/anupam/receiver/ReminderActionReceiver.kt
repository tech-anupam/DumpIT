package dev.dumpit.anupam.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.AndroidEntryPoint
import dev.dumpit.anupam.data.alarm.ReminderScheduler
import dev.dumpit.anupam.data.repository.ItemRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ReminderActionReceiver : BroadcastReceiver() {

    @Inject lateinit var itemRepository: ItemRepository
    @Inject lateinit var reminderScheduler: ReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val itemId = intent.getLongExtra(ReminderScheduler.EXTRA_ITEM_ID, -1L)
        if (itemId <= 0L) return

        val action = intent.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                NotificationManagerCompat.from(context)
                    .cancel(ReminderScheduler.notificationIdFor(itemId))
                when (action) {
                    ACTION_DONE -> {
                        reminderScheduler.cancelReminder(itemId)
                        itemRepository.completeAndArchive(itemId, System.currentTimeMillis())
                    }
                    ACTION_SNOOZE -> {
                        val snoozeAt = System.currentTimeMillis() + 15L * 60L * 1000L
                        itemRepository.restoreFromArchive(itemId)
                        itemRepository.snoozeReminder(itemId, snoozeAt)
                        reminderScheduler.scheduleReminder(itemId, snoozeAt)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_DONE = "dev.dumpit.app.ACTION_REMINDER_DONE"
        const val ACTION_SNOOZE = "dev.dumpit.app.ACTION_REMINDER_SNOOZE"
    }
}

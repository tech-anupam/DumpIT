package dev.dumpit.anupam.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.dumpit.anupam.data.preferences.UserSettingsRepository
import dev.dumpit.anupam.data.repository.ItemRepository
import kotlinx.coroutines.flow.first

@HiltWorker
class DailyCleanupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val itemRepository: ItemRepository,
    private val userSettingsRepository: UserSettingsRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val now = System.currentTimeMillis()
        itemRepository.archiveExpiredReminders(now)

        val settings = userSettingsRepository.settingsFlow.first()
        val purgeDays = settings.autoArchivePurgeDays
        if (purgeDays > 0) {
            val cutoffMillis = now - purgeDays.toLong() * 86_400_000L
            itemRepository.purgeArchivedBefore(cutoffMillis)
        }
        return Result.success()
    }
}

package dev.dumpit.anupam.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.dumpit.anupam.data.ai.CaptureAiCoordinator
import dev.dumpit.anupam.data.repository.ItemRepository
import dev.dumpit.anupam.domain.model.ProcessingStage

@HiltWorker
class ItemResearchWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val itemRepository: ItemRepository,
    private val captureAiCoordinator: CaptureAiCoordinator
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val itemId = inputData.getLong(KEY_ITEM_ID, -1L)
        if (itemId <= 0L) return Result.failure()

        val item = itemRepository.getItemById(itemId) ?: return Result.success()
        if (item.researchedAt != null && !item.researchText.isNullOrBlank()) {
            itemRepository.updateProcessingStage(itemId, ProcessingStage.READY)
            return Result.success()
        }

        itemRepository.updateProcessingStage(itemId, ProcessingStage.RESEARCHING)
        val result = captureAiCoordinator.researchItem(item)
        if (result == null) {
            return if (runAttemptCount < 3) {
                Result.retry()
            } else {
                itemRepository.updateProcessingStage(itemId, ProcessingStage.FAILED)
                Result.failure()
            }
        }

        itemRepository.saveResearchResult(
            itemId = itemId,
            researchText = result.summaryText,
            researchSources = result.sources,
            researchedAt = System.currentTimeMillis()
        )
        return Result.success()
    }

    companion object {
        const val KEY_ITEM_ID = "key_item_id"
    }
}

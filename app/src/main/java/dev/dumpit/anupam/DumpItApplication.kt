package dev.dumpit.anupam

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import dev.dumpit.anupam.data.ai.CaptureAiCoordinator
import dev.dumpit.anupam.data.repository.FolderRepository
import dev.dumpit.anupam.di.IoDispatcher
import dev.dumpit.anupam.worker.WorkScheduler
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class DumpItApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var folderRepository: FolderRepository
    @Inject lateinit var workScheduler: WorkScheduler
    @Inject lateinit var captureAiCoordinator: CaptureAiCoordinator
    @Inject @IoDispatcher lateinit var ioDispatcher: CoroutineDispatcher

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + ioDispatcher).launch {
            folderRepository.ensureDefaultFolders()
            workScheduler.ensureDailyCleanupScheduled()
            captureAiCoordinator.warmUpLazily()
        }
    }
}

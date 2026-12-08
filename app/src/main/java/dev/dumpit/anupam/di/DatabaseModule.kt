package dev.dumpit.anupam.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.dumpit.anupam.data.local.DumpItDatabase
import dev.dumpit.anupam.data.local.dao.FolderDao
import dev.dumpit.anupam.data.local.dao.ItemDao
import dev.dumpit.anupam.data.repository.FolderRepository
import dev.dumpit.anupam.data.repository.ItemRepository
import dev.dumpit.anupam.data.repository.RoomFolderRepository
import dev.dumpit.anupam.data.repository.RoomItemRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DatabaseModule {

    @Binds
    @Singleton
    abstract fun bindFolderRepository(
        repository: RoomFolderRepository
    ): FolderRepository

    @Binds
    @Singleton
    abstract fun bindItemRepository(
        repository: RoomItemRepository
    ): ItemRepository

    companion object {
        @Provides
        @Singleton
        fun provideDumpItDatabase(
            @ApplicationContext context: Context
        ): DumpItDatabase = DumpItDatabase.create(context)

        @Provides
        fun provideFolderDao(database: DumpItDatabase): FolderDao = database.folderDao()

        @Provides
        fun provideItemDao(database: DumpItDatabase): ItemDao = database.itemDao()
    }
}

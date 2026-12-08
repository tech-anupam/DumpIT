package dev.dumpit.anupam.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.dumpit.anupam.data.local.converter.DumpItConverters
import dev.dumpit.anupam.data.local.dao.FolderDao
import dev.dumpit.anupam.data.local.dao.ItemDao
import dev.dumpit.anupam.data.local.entity.FolderEntity
import dev.dumpit.anupam.data.local.entity.ItemEntity
import dev.dumpit.anupam.domain.model.DefaultFolder
import java.util.Locale

@Database(
    entities = [FolderEntity::class, ItemEntity::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(DumpItConverters::class)
abstract class DumpItDatabase : RoomDatabase() {
    abstract fun folderDao(): FolderDao
    abstract fun itemDao(): ItemDao

    companion object {
        private const val DATABASE_NAME = "dumpit.db"

        fun create(context: Context): DumpItDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                DumpItDatabase::class.java,
                DATABASE_NAME
            )
                .addCallback(SeedFoldersCallback)
                .build()
        }

        private object SeedFoldersCallback : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                val now = System.currentTimeMillis()
                DefaultFolder.entries.forEach { folder ->
                    val normalized = folder.folderName.trim().lowercase(Locale.ROOT)
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO folders (name, normalizedName, parentFolderId, isUserCreated, createdAt)
                        VALUES (?, ?, NULL, 0, ?)
                        """.trimIndent(),
                        arrayOf<Any>(folder.folderName, normalized, now)
                    )
                }
            }
        }
    }
}

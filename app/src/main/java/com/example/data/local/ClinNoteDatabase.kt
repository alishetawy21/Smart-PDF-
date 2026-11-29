package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FolderEntity::class,
        DocumentEntity::class,
        AnnotationEntity::class,
        BookmarkEntity::class,
        StudyNoteEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ClinNoteDatabase : RoomDatabase() {
    abstract fun clinNoteDao(): ClinNoteDao

    companion object {
        @Volatile
        private var INSTANCE: ClinNoteDatabase? = null

        fun getInstance(context: Context): ClinNoteDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ClinNoteDatabase::class.java,
                    "clinnote_database.db"
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

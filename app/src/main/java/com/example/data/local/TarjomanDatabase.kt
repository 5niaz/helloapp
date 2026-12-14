package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Database(
    entities = [TranslationHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class TarjomanDatabase : RoomDatabase() {
    abstract fun translationHistoryDao(): TranslationHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: TarjomanDatabase? = null

        fun getInstance(context: Context): TarjomanDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TarjomanDatabase::class.java,
                    "tarjoman_local_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class HistoryRepository(private val dao: TranslationHistoryDao) {
    val allHistory: Flow<List<TranslationHistoryEntity>> = dao.observeAll()

    suspend fun saveEntry(entry: TranslationHistoryEntity): Long = dao.insert(entry)

    suspend fun toggleFavorite(id: Long, currentFavorite: Boolean) =
        dao.setFavorite(id, !currentFavorite)

    suspend fun deleteEntry(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}

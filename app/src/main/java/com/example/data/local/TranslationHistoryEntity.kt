package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "translation_history")
data class TranslationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String, // "TEXT" or "PHOTO"
    val sourceLangCode: String,
    val targetLangCode: String,
    val sourceText: String,
    val translatedText: String,
    val styleLabel: String,
    val isFavorite: Boolean = false,
    val isPlaceholder: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis()
)

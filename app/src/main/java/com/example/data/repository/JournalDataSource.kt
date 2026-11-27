package com.example.data.repository

import com.example.data.model.JournalEntry
import com.example.data.model.JournalMood
import kotlinx.coroutines.flow.Flow

interface JournalDataSource {
    fun observeEntries(userId: String): Flow<List<JournalEntry>>

    fun observeReminderEnabled(userId: String): Flow<Boolean>

    suspend fun updateReminderPreference(userId: String, enabled: Boolean): Result<Unit>

    suspend fun createEntry(
        userId: String,
        title: String,
        content: String,
        mood: JournalMood,
        tags: List<String>,
        bookmarked: Boolean,
        promptText: String?,
        entryDateKey: String
    ): Result<String>

    suspend fun updateEntry(
        userId: String,
        entryId: String,
        title: String,
        content: String,
        mood: JournalMood,
        tags: List<String>,
        bookmarked: Boolean,
        entryDateKey: String
    ): Result<Unit>

    suspend fun toggleBookmark(
        userId: String,
        entryId: String,
        bookmarked: Boolean
    ): Result<Unit>

    suspend fun deleteEntry(userId: String, entryId: String): Result<Unit>
}

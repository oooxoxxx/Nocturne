package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.JournalEntry
import com.example.data.model.JournalMood
import com.example.data.repository.JournalDataSource
import com.example.util.DateUtils
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import java.util.Date
import java.util.UUID

@Entity(tableName = "local_journal_entries")
data class LocalJournalEntryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val mood: String,
    val tagsSerialized: String,
    val bookmarked: Boolean,
    val promptText: String?,
    val entryDateKey: String,
    val wordCount: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    fun toDomain(): JournalEntry {
        val tags = if (tagsSerialized.isBlank()) {
            emptyList()
        } else {
            tagsSerialized.split("\u001F").filter { it.isNotBlank() }
        }
        return JournalEntry(
            id = id,
            userId = LOCAL_USER_ID,
            title = title,
            content = content,
            mood = mood,
            tags = tags,
            bookmarked = bookmarked,
            promptText = promptText,
            entryDateKey = entryDateKey,
            wordCount = wordCount,
            createdAt = Timestamp(Date(createdAtMillis)),
            updatedAt = Timestamp(Date(updatedAtMillis))
        )
    }

    companion object {
        const val LOCAL_USER_ID = "local_device_user"
    }
}

@Dao
interface LocalJournalDao {
    @Query("SELECT * FROM local_journal_entries ORDER BY entryDateKey DESC, createdAtMillis DESC")
    fun observeAll(): Flow<List<LocalJournalEntryEntity>>

    @Query("SELECT * FROM local_journal_entries WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): LocalJournalEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: LocalJournalEntryEntity)

    @Query("UPDATE local_journal_entries SET bookmarked = :bookmarked, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateBookmark(id: String, bookmarked: Boolean, updatedAtMillis: Long)

    @Query("DELETE FROM local_journal_entries WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [LocalJournalEntryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ObsidianLocalDatabase : RoomDatabase() {
    abstract fun journalDao(): LocalJournalDao

    companion object {
        @Volatile
        private var instance: ObsidianLocalDatabase? = null

        fun getInstance(context: Context): ObsidianLocalDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ObsidianLocalDatabase::class.java,
                    "obsidian_local_journal.db"
                ).build().also { instance = it }
            }
        }
    }
}

class LocalRoomJournalDataSource(
    context: Context
) : JournalDataSource {
    private val appContext = context.applicationContext
    private val dao = ObsidianLocalDatabase.getInstance(appContext).journalDao()
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val reminderFlow = MutableStateFlow(prefs.getBoolean(KEY_LOCAL_REMINDER, false))

    override fun observeEntries(userId: String): Flow<List<JournalEntry>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeReminderEnabled(userId: String): Flow<Boolean> = reminderFlow.asStateFlow()

    override suspend fun updateReminderPreference(userId: String, enabled: Boolean): Result<Unit> {
        return try {
            prefs.edit().putBoolean(KEY_LOCAL_REMINDER, enabled).apply()
            reminderFlow.value = enabled
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createEntry(
        userId: String,
        title: String,
        content: String,
        mood: JournalMood,
        tags: List<String>,
        bookmarked: Boolean,
        promptText: String?,
        entryDateKey: String
    ): Result<String> {
        return try {
            val cleanTitle = title.trim()
            val cleanContent = content.trim()
            require(cleanTitle.length in 1..160) { "Entry title must be 1 to 160 characters." }
            require(cleanContent.length in 1..20000) { "Entry body must be 1 to 20,000 characters." }
            val cleanTags = tags.map { it.trim().removePrefix("#") }
                .filter { it.isNotBlank() }
                .distinct()
                .take(10)
            val now = System.currentTimeMillis()
            val id = UUID.randomUUID().toString()
            val entity = LocalJournalEntryEntity(
                id = id,
                title = cleanTitle,
                content = cleanContent,
                mood = mood.name,
                tagsSerialized = cleanTags.joinToString("\u001F"),
                bookmarked = bookmarked,
                promptText = promptText?.trim()?.takeIf { it.isNotBlank() }?.take(400),
                entryDateKey = entryDateKey,
                wordCount = DateUtils.countWords(cleanContent).toLong(),
                createdAtMillis = now,
                updatedAtMillis = now
            )
            dao.upsert(entity)
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateEntry(
        userId: String,
        entryId: String,
        title: String,
        content: String,
        mood: JournalMood,
        tags: List<String>,
        bookmarked: Boolean,
        entryDateKey: String
    ): Result<Unit> {
        return try {
            val existing = dao.getById(entryId)
                ?: throw IllegalStateException("Entry not found.")
            val cleanTitle = title.trim()
            val cleanContent = content.trim()
            require(cleanTitle.length in 1..160) { "Entry title must be 1 to 160 characters." }
            require(cleanContent.length in 1..20000) { "Entry body must be 1 to 20,000 characters." }
            val cleanTags = tags.map { it.trim().removePrefix("#") }
                .filter { it.isNotBlank() }
                .distinct()
                .take(10)
            dao.upsert(
                existing.copy(
                    title = cleanTitle,
                    content = cleanContent,
                    mood = mood.name,
                    tagsSerialized = cleanTags.joinToString("\u001F"),
                    bookmarked = bookmarked,
                    entryDateKey = entryDateKey,
                    wordCount = DateUtils.countWords(cleanContent).toLong(),
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun toggleBookmark(
        userId: String,
        entryId: String,
        bookmarked: Boolean
    ): Result<Unit> {
        return try {
            dao.updateBookmark(entryId, bookmarked, System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteEntry(userId: String, entryId: String): Result<Unit> {
        return try {
            dao.deleteById(entryId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val PREFS_NAME = "obsidian_journal_prefs"
        private const val KEY_LOCAL_REMINDER = "local_reminder_enabled"
    }
}

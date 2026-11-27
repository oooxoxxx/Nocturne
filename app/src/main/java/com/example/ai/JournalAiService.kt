package com.example.ai

import android.util.Log
import androidx.annotation.StringRes
import com.example.R
import com.example.data.model.JournalEntry
import com.example.util.DateUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

enum class AiReviewScope(
    val daysBack: Int?,
    @StringRes val labelRes: Int
) {
    SEVEN_DAYS(daysBack = 7, labelRes = R.string.ai_scope_7d),
    THIRTY_DAYS(daysBack = 30, labelRes = R.string.ai_scope_30d),
    ALL(daysBack = null, labelRes = R.string.ai_scope_all)
}

data class JournalAiReview(
    val scope: AiReviewScope,
    val entryCount: Int,
    val summary: String,
    val emotionalPattern: String,
    val themes: List<String>,
    val lookingAhead: String
)

data class EntryAiReflection(
    val entryId: String,
    val takeaway: String,
    val emotionalTone: String,
    val reflectionQuestion: String
)

sealed interface AiUiState<out T> {
    data object Idle : AiUiState<Nothing>
    data object Loading : AiUiState<Nothing>
    data class Success<T>(val data: T) : AiUiState<T>
    data class Error(val message: String) : AiUiState<Nothing>
}

class EmptyAiResponseException : IllegalStateException("Model returned an empty response.")

class AiHighDemandException(cause: Throwable) :
    IllegalStateException(cause.localizedMessage ?: "Model is experiencing high demand.", cause)

class JournalAiService {

    private val periodReviewSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(
                description = "A warm, cohesive 2-4 sentence summary synthesizing the journal entries."
            ),
            "emotionalPattern" to Schema.string(
                description = "A 1-2 sentence observation of emotional patterns, mood shifts, or energy."
            ),
            "themes" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 concise recurring themes or topics."
            ),
            "lookingAhead" to Schema.string(
                description = "A supportive reflection prompt or gentle takeaway for the coming days."
            )
        )
    )

    private val entryReflectionSchema = Schema.obj(
        properties = mapOf(
            "takeaway" to Schema.string(
                description = "A concise 1-2 sentence distillation of the core thought or insight in this entry."
            ),
            "emotionalTone" to Schema.string(
                description = "A gentle description of the emotional tone beneath the entry."
            ),
            "reflectionQuestion" to Schema.string(
                description = "One thoughtful, open-ended follow-up question to deepen self-reflection."
            )
        )
    )

    private val periodReviewModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = periodReviewSchema
            }
        )
    }

    private val periodReviewFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = periodReviewSchema
            }
        )
    }

    private val entryReflectionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = entryReflectionSchema
            }
        )
    }

    private val entryReflectionFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = entryReflectionSchema
            }
        )
    }

    fun filterEntriesForScope(
        entries: List<JournalEntry>,
        scope: AiReviewScope
    ): List<JournalEntry> {
        val days = scope.daysBack ?: return entries
        val cutoffCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -(days - 1))
        }
        val cutoffKey = DateUtils.dateKeyFromCalendar(
            cutoffCal.get(Calendar.YEAR),
            cutoffCal.get(Calendar.MONTH),
            cutoffCal.get(Calendar.DAY_OF_MONTH)
        )
        return entries.filter { it.entryDateKey >= cutoffKey }
    }

    private fun isTransientCapacityError(error: Throwable): Boolean {
        val chainMessages = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase(Locale.US)
        return chainMessages.contains("high demand") ||
            chainMessages.contains("overloaded") ||
            chainMessages.contains("temporarily unavailable") ||
            chainMessages.contains("resource exhausted") ||
            chainMessages.contains("rate limit") ||
            chainMessages.contains("503") ||
            chainMessages.contains("429")
    }

    private suspend fun generateWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): GenerateContentResponse = withTimeout(AI_TIMEOUT_MS) {
        try {
            primary.generateContent(prompt)
        } catch (e: CancellationException) {
            throw e
        } catch (primaryError: Exception) {
            if (!isTransientCapacityError(primaryError)) {
                throw primaryError
            }
            Log.w(TAG, "Primary model busy, falling back to $FALLBACK_MODEL", primaryError)
            delay(FALLBACK_DELAY_MS)
            try {
                fallback.generateContent(prompt)
            } catch (e: CancellationException) {
                throw e
            } catch (fallbackError: Exception) {
                if (isTransientCapacityError(fallbackError)) {
                    throw AiHighDemandException(fallbackError)
                }
                throw fallbackError
            }
        }
    }

    suspend fun generatePeriodReview(
        entries: List<JournalEntry>,
        scope: AiReviewScope,
        locale: Locale = Locale.getDefault()
    ): JournalAiReview {
        val scoped = filterEntriesForScope(entries, scope)
            .sortedByDescending { it.entryDateKey }
            .take(MAX_ENTRIES_FOR_REVIEW)

        val languageInstruction = if (locale.language.equals("zh", ignoreCase = true)) {
            "Traditional Chinese (繁體中文，台灣用語)"
        } else {
            "English"
        }

        val entriesBlock = buildString {
            scoped.forEachIndexed { index, entry ->
                appendLine("--- Entry ${index + 1} ---")
                appendLine("Date: ${entry.entryDateKey}")
                appendLine("Mood: ${entry.resolvedMood().name}")
                if (entry.tags.isNotEmpty()) {
                    appendLine("Tags: ${entry.tags.joinToString(", ")}")
                }
                appendLine("Title: ${entry.title.take(120)}")
                appendLine("Content: ${entry.content.take(MAX_ENTRY_CHARS)}")
                appendLine()
            }
        }

        val prompt = """
            You are a calm, empathetic private journal companion.
            Analyze the user's journal entries below and return a grounded, deeply personal summary and reflection.
            Respond strictly in $languageInstruction for every text field.
            Do not invent facts outside the entries. Keep tone warm, literary, and non-judgmental.

            Entries (${scoped.size} total):
            $entriesBlock
        """.trimIndent()

        val response = generateWithFallback(
            primary = periodReviewModel,
            fallback = periodReviewFallbackModel,
            prompt = prompt
        )
        val jsonString = response.text?.takeIf { it.isNotBlank() }
            ?: throw EmptyAiResponseException()

        val json = JSONObject(jsonString)
        val themesArray = json.optJSONArray("themes")
        val themes = if (themesArray != null) {
            (0 until themesArray.length())
                .mapNotNull { idx -> themesArray.optString(idx).takeIf { it.isNotBlank() } }
                .take(4)
        } else {
            emptyList()
        }

        return JournalAiReview(
            scope = scope,
            entryCount = scoped.size,
            summary = json.getString("summary"),
            emotionalPattern = json.getString("emotionalPattern"),
            themes = themes,
            lookingAhead = json.getString("lookingAhead")
        )
    }

    suspend fun generateEntryReflection(
        entry: JournalEntry,
        locale: Locale = Locale.getDefault()
    ): EntryAiReflection {
        val languageInstruction = if (locale.language.equals("zh", ignoreCase = true)) {
            "Traditional Chinese (繁體中文，台灣用語)"
        } else {
            "English"
        }

        val prompt = """
            You are a calm, empathetic private journal companion.
            Reflect thoughtfully on this single journal entry and respond strictly in $languageInstruction for every text field.
            Do not lecture or judge; offer clarity and one gentle question.

            Date: ${entry.entryDateKey}
            Mood: ${entry.resolvedMood().name}
            Tags: ${entry.tags.joinToString(", ")}
            Title: ${entry.title.take(160)}
            Content: ${entry.content.take(4000)}
        """.trimIndent()

        val response = generateWithFallback(
            primary = entryReflectionModel,
            fallback = entryReflectionFallbackModel,
            prompt = prompt
        )
        val jsonString = response.text?.takeIf { it.isNotBlank() }
            ?: throw EmptyAiResponseException()

        val json = JSONObject(jsonString)
        return EntryAiReflection(
            entryId = entry.id,
            takeaway = json.getString("takeaway"),
            emotionalTone = json.getString("emotionalTone"),
            reflectionQuestion = json.getString("reflectionQuestion")
        )
    }

    private companion object {
        const val TAG = "JournalAiService"
        const val PRIMARY_MODEL = "gemini-3.8-flash"
        const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        const val FALLBACK_DELAY_MS = 600L
        const val AI_TIMEOUT_MS = 60_000L
        const val MAX_ENTRIES_FOR_REVIEW = 25
        const val MAX_ENTRY_CHARS = 650
    }
}

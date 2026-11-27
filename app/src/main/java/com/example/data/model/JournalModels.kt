package com.example.data.model

import androidx.annotation.Keep
import androidx.annotation.StringRes
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class JournalMood(
    @StringRes val labelRes: Int,
    val label: String,
    val usesTertiaryHighlight: Boolean
) {
    CALM(R.string.mood_calm, "Calm", false),
    REFLECTIVE(R.string.mood_reflective, "Reflective", false),
    GRATITUDE(R.string.mood_gratitude, "Gratitude", true),
    JOY(R.string.mood_joy, "Joy", false),
    ANXIOUS(R.string.mood_anxious, "Anxious", true);

    companion object {
        fun fromRaw(raw: String?): JournalMood =
            entries.firstOrNull { it.name == raw } ?: REFLECTIVE
    }
}

@Keep
@IgnoreExtraProperties
data class JournalEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val mood: String = JournalMood.REFLECTIVE.name,
    val tags: List<String> = emptyList(),
    val bookmarked: Boolean = false,
    val promptText: String? = null,
    val entryDateKey: String = "",
    val wordCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedMood(): JournalMood = JournalMood.fromRaw(mood)
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val dailyReminderEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class ReflectionPrompt(
    val id: String,
    @StringRes val categoryRes: Int,
    @StringRes val promptRes: Int,
    val suggestedMood: JournalMood
)

object NightlyPrompts {
    val curated: List<ReflectionPrompt> = listOf(
        ReflectionPrompt(
            id = "p_stillness",
            categoryRes = R.string.prompt_cat_stillness,
            promptRes = R.string.prompt_text_stillness,
            suggestedMood = JournalMood.CALM
        ),
        ReflectionPrompt(
            id = "p_release",
            categoryRes = R.string.prompt_cat_release,
            promptRes = R.string.prompt_text_release,
            suggestedMood = JournalMood.ANXIOUS
        ),
        ReflectionPrompt(
            id = "p_gratitude",
            categoryRes = R.string.prompt_cat_gratitude,
            promptRes = R.string.prompt_text_gratitude,
            suggestedMood = JournalMood.GRATITUDE
        ),
        ReflectionPrompt(
            id = "p_clarity",
            categoryRes = R.string.prompt_cat_clarity,
            promptRes = R.string.prompt_text_clarity,
            suggestedMood = JournalMood.REFLECTIVE
        ),
        ReflectionPrompt(
            id = "p_spark",
            categoryRes = R.string.prompt_cat_spark,
            promptRes = R.string.prompt_text_spark,
            suggestedMood = JournalMood.JOY
        )
    )
}

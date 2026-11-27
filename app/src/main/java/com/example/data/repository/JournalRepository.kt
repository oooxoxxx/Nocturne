package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.JournalEntry
import com.example.data.model.JournalMood
import com.example.data.model.UserProfile
import com.example.util.DateUtils
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class JournalRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : JournalDataSource {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        if (userId.isBlank()) return@flow
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val docPath = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Signed-in user mismatch." }
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            val safeName = (
                user.displayName?.takeIf { it.isNotBlank() }
                    ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                    ?: "Nocturne"
            ).take(80)
            val safePhoto = user.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.take(500)

            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "photoUrl" to safePhoto,
                    "dailyReminderEnabled" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "displayName" to safeName,
                    "photoUrl" to safePhoto,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override fun observeReminderEnabled(userId: String): Flow<Boolean> =
        observeUserProfile(userId).map { it?.dailyReminderEnabled ?: false }

    override suspend fun updateReminderPreference(userId: String, enabled: Boolean): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "dailyReminderEnabled" to enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override fun observeEntries(userId: String): Flow<List<JournalEntry>> = flow {
        if (userId.isBlank()) return@flow
        val path = "users/$userId/entries"
        emitAll(
            db.collection("users").document(userId).collection("entries")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        JournalEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<JournalEntry> { it.entryDateKey }
                            .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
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
        var docPath = "users/$userId/entries"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }

            val cleanTitle = title.trim()
            val cleanContent = content.trim()
            require(cleanTitle.length in 1..160) { "Entry title must be 1 to 160 characters." }
            require(cleanContent.length in 1..20000) { "Entry body must be 1 to 20,000 characters." }
            require(DATE_KEY_REGEX.matches(entryDateKey)) { "Invalid entry date key." }

            val cleanTags = tags.map { it.trim().removePrefix("#") }
                .filter { it.isNotBlank() }
                .distinct()
                .take(10)
            val cleanPrompt = promptText?.trim()?.takeIf { it.isNotBlank() }?.take(400)
            val wordCount = DateUtils.countWords(cleanContent).coerceIn(0, 50000)

            val docRef = db.collection("users").document(uid).collection("entries").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "content" to cleanContent,
                "mood" to mood.name,
                "tags" to cleanTags,
                "bookmarked" to bookmarked,
                "promptText" to cleanPrompt,
                "entryDateKey" to entryDateKey,
                "wordCount" to wordCount,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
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
        var docPath = "users/$userId/entries/$entryId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(entryId.isNotBlank()) { "Entry ID must not be blank." }

            val cleanTitle = title.trim()
            val cleanContent = content.trim()
            require(cleanTitle.length in 1..160) { "Entry title must be 1 to 160 characters." }
            require(cleanContent.length in 1..20000) { "Entry body must be 1 to 20,000 characters." }
            require(DATE_KEY_REGEX.matches(entryDateKey)) { "Invalid entry date key." }

            val cleanTags = tags.map { it.trim().removePrefix("#") }
                .filter { it.isNotBlank() }
                .distinct()
                .take(10)
            val wordCount = DateUtils.countWords(cleanContent).coerceIn(0, 50000)

            val docRef = db.collection("users").document(uid).collection("entries").document(entryId)
            docPath = docRef.path

            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "content" to cleanContent,
                    "mood" to mood.name,
                    "tags" to cleanTags,
                    "bookmarked" to bookmarked,
                    "entryDateKey" to entryDateKey,
                    "wordCount" to wordCount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun toggleBookmark(
        userId: String,
        entryId: String,
        bookmarked: Boolean
    ): Result<Unit> {
        var docPath = "users/$userId/entries/$entryId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(entryId.isNotBlank()) { "Entry ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("entries").document(entryId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "bookmarked" to bookmarked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteEntry(userId: String, entryId: String): Result<Unit> {
        var docPath = "users/$userId/entries/$entryId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(entryId.isNotBlank()) { "Entry ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("entries").document(entryId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private companion object {
        val DATE_KEY_REGEX = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
    }
}

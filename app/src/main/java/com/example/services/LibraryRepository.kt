package com.example.services

import android.content.Context
import com.example.R
import com.example.models.ContinueWatchingItem
import com.example.models.MediaType
import com.example.models.WatchlistItem
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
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

class LibraryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeWatchlist(userId: String): Flow<List<WatchlistItem>> = flow {
        val path = "users/$userId/watchlist"
        emitAll(
            db.collection("users").document(userId).collection("watchlist")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchlistItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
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

    fun observeContinueWatching(userId: String): Flow<List<ContinueWatchingItem>> = flow {
        val path = "users/$userId/continue_watching"
        emitAll(
            db.collection("users").document(userId).collection("continue_watching")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ContinueWatchingItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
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

    suspend fun toggleWatchlist(
        userId: String,
        tmdbId: Int,
        mediaType: MediaType,
        title: String,
        posterPath: String?,
        backdropPath: String?,
        voteAverage: Double,
        releaseYear: String,
        overview: String,
        currentlyInWatchlist: Boolean
    ): Result<Boolean> {
        val docId = WatchlistItem.docIdFor(mediaType, tmdbId)
        val path = "users/$userId/watchlist/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val docRef = db.collection("users").document(uid).collection("watchlist").document(docId)
            if (currentlyInWatchlist) {
                docRef.delete().await()
                Result.success(false)
            } else {
                val payload = WatchlistItem.toCreateMap(
                    userId = uid,
                    tmdbId = tmdbId,
                    mediaType = mediaType,
                    title = title,
                    posterPath = posterPath,
                    backdropPath = backdropPath,
                    voteAverage = voteAverage,
                    releaseYear = releaseYear,
                    overview = overview
                )
                docRef.set(payload).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (currentlyInWatchlist) OperationType.DELETE else OperationType.CREATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun upsertContinueWatching(
        userId: String,
        tmdbId: Int,
        imdbId: String?,
        mediaType: MediaType,
        title: String,
        posterPath: String?,
        backdropPath: String?,
        seasonNumber: Int,
        episodeNumber: Int,
        episodeTitle: String?,
        preferredServerId: String,
        progressSeconds: Long,
        durationSeconds: Long
    ): Result<Unit> {
        val docId = ContinueWatchingItem.docIdFor(mediaType, tmdbId)
        val path = "users/$userId/continue_watching/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val docRef = db.collection("users").document(uid).collection("continue_watching").document(docId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updatePayload = ContinueWatchingItem.toUpdateMap(
                    imdbId = imdbId,
                    title = title,
                    posterPath = posterPath,
                    backdropPath = backdropPath,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    preferredServerId = preferredServerId,
                    progressSeconds = progressSeconds,
                    durationSeconds = durationSeconds
                )
                docRef.update(updatePayload).await()
            } else {
                val createPayload = ContinueWatchingItem.toCreateMap(
                    userId = uid,
                    tmdbId = tmdbId,
                    imdbId = imdbId,
                    mediaType = mediaType,
                    title = title,
                    posterPath = posterPath,
                    backdropPath = backdropPath,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    preferredServerId = preferredServerId,
                    progressSeconds = progressSeconds,
                    durationSeconds = durationSeconds
                )
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeContinueWatching(userId: String, docId: String): Result<Unit> {
        val path = "users/$userId/continue_watching/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            db.collection("users").document(uid).collection("continue_watching").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

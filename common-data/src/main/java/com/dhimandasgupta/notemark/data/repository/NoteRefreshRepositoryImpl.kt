package com.dhimandasgupta.notemark.data.repository

import com.dhimandasgupta.notemark.data.remote.model.Note
import com.dhimandasgupta.notemark.database.NoteEntity
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import org.mobilenativefoundation.store.store5.Fetcher
import org.mobilenativefoundation.store.store5.SourceOfTruth
import org.mobilenativefoundation.store.store5.Store
import org.mobilenativefoundation.store.store5.StoreBuilder
import org.mobilenativefoundation.store.store5.StoreReadRequest
import org.mobilenativefoundation.store.store5.StoreReadResponse

/** The only key: the server returns every note of the user in one list. */
internal data object AllNotes

/**
 * Backed by a Store5 [Store] whose fetcher reads the server list and whose source of truth is the
 * SQLDelight notes table. Store merges concurrent refreshes into one request.
 *
 * The source of truth writer merges instead of replacing (see
 * [NoteMarkRepository.mergeRemoteNotes]), so unsynced local edits and notes marked as deleted
 * survive a refresh. The list itself keeps reading the table through Paging; the reader here is
 * only used to tell when the write has landed.
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class NoteRefreshRepositoryImpl
internal constructor(
  noteMarkRepository: Lazy<NoteMarkRepository>,
  userRepository: Lazy<UserRepository>,
) : NoteRefreshRepository {
  private val noteMarkRepository by noteMarkRepository
  private val userRepository by userRepository

  internal val store: Store<AllNotes, List<NoteEntity>> by lazy {
    StoreBuilder.from(
        fetcher =
          Fetcher.of { _: AllNotes -> this.noteMarkRepository.getRemoteNotes().getOrThrow().notes },
        sourceOfTruth =
          SourceOfTruth.of(
            reader = { _: AllNotes -> this.noteMarkRepository.getAllNotes() },
            writer = { _: AllNotes, remoteNotes: List<Note> ->
              // A refresh that finishes after logout must not refill the table logout cleared.
              if (this.userRepository.getUser().first() != null) {
                this.noteMarkRepository.mergeRemoteNotes(remoteNotes = remoteNotes)
              }
            },
          ),
      )
      // SQLDelight and Paging already serve the UI, and without a memory cache there is nothing
      // to clear on logout.
      .disableCache()
      .build()
  }

  override suspend fun refreshNotes(): Boolean =
    try {
      // stream() never completes, so stop at the first answer from the fetch.
      store.stream(StoreReadRequest.fresh(key = AllNotes, fallBackToSourceOfTruth = false)).first {
        response ->
        response is StoreReadResponse.Data || response is StoreReadResponse.Error
      } is StoreReadResponse.Data
    } catch (_: Exception) {
      currentCoroutineContext().ensureActive()
      false
    }
}

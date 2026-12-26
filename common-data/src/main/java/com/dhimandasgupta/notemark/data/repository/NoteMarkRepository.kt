package com.dhimandasgupta.notemark.data.repository

import androidx.paging.PagingData
import com.dhimandasgupta.notemark.data.remote.model.Note
import com.dhimandasgupta.notemark.data.remote.model.NoteResponse
import com.dhimandasgupta.notemark.data.remote.model.RefreshRequest
import com.dhimandasgupta.notemark.database.NoteEntity
import kotlinx.coroutines.flow.Flow

/** Notes held in memory per page by [NoteMarkRepository.getPagedNotes]. */
internal const val NOTES_PAGE_SIZE: Int = 10

interface NoteMarkRepository {
  /**
   * Pages of notes read straight from the database, newest edit first. The stream re-emits whenever
   * a write touches the notes table, so a sync, an edit or a delete refreshes the pages already
   * loaded.
   */
  fun getPagedNotes(pageSize: Int = NOTES_PAGE_SIZE): Flow<PagingData<NoteEntity>>

  fun getAllNotes(): Flow<List<NoteEntity>>

  /**
   * Notes whose title or content contains [query], newest edit first. Surrounding whitespace is
   * ignored, and the stream re-emits whenever a write touches the notes table.
   */
  fun searchNotes(query: String): Flow<List<NoteEntity>>

  suspend fun getRemoteNotes(page: Int = -1, size: Int = 20): Result<NoteResponse>

  /** Every local note, including those marked as deleted. */
  suspend fun getAllNotesForSync(): List<NoteEntity>

  suspend fun getNoteByUUID(uuid: String): NoteEntity?

  suspend fun createNote(noteEntity: NoteEntity): NoteEntity?

  suspend fun updateLocalNote(
    title: String,
    content: String,
    lastEditedAt: String,
    noteEntity: NoteEntity,
  ): NoteEntity?

  suspend fun createNewRemoteNote(noteEntity: NoteEntity): Boolean

  suspend fun updateRemoteNote(
    title: String,
    content: String,
    lastEditedAt: String,
    noteEntity: NoteEntity,
  ): Boolean

  suspend fun markAsDeleted(noteEntity: NoteEntity): Boolean

  suspend fun deleteRemoteNote(noteEntity: NoteEntity): Boolean

  suspend fun deleteLocalNote(noteEntity: NoteEntity): Boolean

  suspend fun deleteAllLocalNotes(): Boolean

  /**
   * Applies new, newer and deleted server notes to the local table, against the [localNotes]
   * snapshot the caller read.
   *
   * Local changes are never lost: a server note only replaces a local one when its `lastEditedAt`
   * is newer, notes marked as deleted are left for [pushDeletes], and only notes that were synced
   * before are removed when the server no longer has them. Every write also checks that the row's
   * `lastEditedAt` still matches the snapshot, so an edit made meanwhile is kept.
   */
  suspend fun mergeRemoteNotes(remoteNotes: Map<String, Note>, localNotes: List<NoteEntity>)

  /** [mergeRemoteNotes] against a fresh snapshot of every local note. */
  suspend fun mergeRemoteNotes(remoteNotes: List<Note>)

  /**
   * Deletes notes marked as deleted, first on the server, then locally. Returns whether every
   * delete succeeded.
   */
  suspend fun pushDeletes(localNotes: List<NoteEntity>, remoteNotes: Map<String, Note>): Boolean

  /**
   * Uploads local changes, unless the server has a newer edit of the same note. Returns whether
   * every upload succeeded.
   */
  suspend fun pushChanges(localNotes: List<NoteEntity>, remoteNotes: Map<String, Note>): Boolean

  /** Stores server notes that don't exist locally yet, as synced. */
  suspend fun insertRemoteNotesIfMissing(remoteNotes: List<Note>): Boolean

  /**
   * The methods below only change the local note if its `lastEditedAt` still equals the value the
   * caller read, so an edit made in the meantime is kept. Each returns whether the note changed.
   */
  suspend fun replaceWithRemoteNote(remoteNote: Note, expectedLastEditedAt: String): Boolean

  suspend fun markSyncedIfUnchanged(uuid: String, lastEditedAt: String): Boolean

  suspend fun deleteSyncedNoteIfUnchanged(uuid: String, lastEditedAt: String): Boolean

  suspend fun logout(request: RefreshRequest): Result<Unit>
}

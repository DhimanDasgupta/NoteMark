package com.dhimandasgupta.notemark.data.local.datasource

import androidx.paging.PagingSource
import com.dhimandasgupta.notemark.database.NoteEntity
import kotlinx.coroutines.flow.Flow

interface NoteMarkLocalDataSource {
  /**
   * A [PagingSource] over the notes the list shows, newest edit first. Pages are read with SQL
   * `LIMIT`/`OFFSET`, and the source invalidates itself whenever a write touches `NoteEntity`, so
   * inserts, edits and deletes reach the list without the caller re-subscribing.
   */
  fun notesPagingSource(): PagingSource<Int, NoteEntity>

  fun getAllNotes(): Flow<List<NoteEntity>>

  /**
   * Notes whose title or content contains [query], newest edit first. Surrounding whitespace is
   * ignored, and the stream re-emits whenever a write touches the notes table.
   */
  fun searchNotes(query: String): Flow<List<NoteEntity>>

  /** Every row, including those marked as deleted. */
  suspend fun getAllNotesForSync(): List<NoteEntity>

  suspend fun getNoteByUUID(uuid: String): NoteEntity?

  suspend fun createNote(noteEntity: NoteEntity): NoteEntity?

  suspend fun updateNote(
    title: String,
    content: String,
    lastEditedAt: String,
    uuid: String,
    synced: Boolean,
  ): NoteEntity?

  suspend fun markAsDeleted(noteEntity: NoteEntity): Boolean

  suspend fun deleteNote(noteEntity: NoteEntity): Boolean

  /** Inserts notes as synced, leaving any row that already has the same uuid untouched. */
  suspend fun insertRemoteNotesIfMissing(noteEntities: List<NoteEntity>): Boolean

  /**
   * The methods below only change a row whose `lastEditedAt` still equals the value the caller
   * read, so an edit made in the meantime is kept. Each returns whether a row was changed.
   */
  suspend fun replaceWithRemoteNote(remoteNote: NoteEntity, expectedLastEditedAt: String): Boolean

  suspend fun markSyncedIfUnchanged(uuid: String, lastEditedAt: String): Boolean

  suspend fun deleteSyncedNoteIfUnchanged(uuid: String, lastEditedAt: String): Boolean

  suspend fun deleteAllNotes(): Boolean
}

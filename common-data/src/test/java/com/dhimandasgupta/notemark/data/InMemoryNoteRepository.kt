package com.dhimandasgupta.notemark.data

import com.dhimandasgupta.notemark.data.remote.model.Note
import com.dhimandasgupta.notemark.data.remote.model.NoteResponse
import com.dhimandasgupta.notemark.data.repository.NoteMarkRepository
import com.dhimandasgupta.notemark.database.NoteEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Local table and server in memory, for the calls a pull from the server makes. Guarded writes
 * follow the same rules as the SQL queries.
 */
internal class InMemoryNoteRepository(
  private val delegate: NoteMarkRepository = FakeSuccessfulNoteRepository()
) : NoteMarkRepository by delegate {
  val localNotes = MutableStateFlow<Map<String, NoteEntity>>(value = emptyMap())
  val remote = mutableMapOf<String, Note>()
  var remoteFailure: Throwable? = null
  var remoteFetches = 0

  val local: Map<String, NoteEntity>
    get() = localNotes.value

  fun putLocal(note: NoteEntity) = localNotes.update { notes -> notes + (note.uuid to note) }

  override fun getAllNotes(): Flow<List<NoteEntity>> = localNotes.map { notes ->
    notes.values.filterNot { note -> note.markAsDeleted }
  }

  override suspend fun getRemoteNotes(page: Int, size: Int): Result<NoteResponse> {
    remoteFetches++
    return remoteFailure?.let { throwable -> Result.failure(throwable) }
      ?: Result.success(NoteResponse(notes = remote.values.toList(), total = remote.size))
  }

  override suspend fun getAllNotesForSync(): List<NoteEntity> = local.values.toList()

  override suspend fun insertRemoteNotesIfMissing(remoteNotes: List<Note>): Boolean {
    localNotes.update { notes ->
      notes +
        remoteNotes
          .filter { note -> note.uuid !in notes }
          .associate { note ->
            note.uuid to note.toLocal(synced = true)
          }
    }
    return true
  }

  override suspend fun replaceWithRemoteNote(
    remoteNote: Note,
    expectedLastEditedAt: String,
  ): Boolean {
    val note = local[remoteNote.uuid] ?: return false
    if (note.lastEditedAt != expectedLastEditedAt || note.markAsDeleted) return false
    putLocal(
      note.copy(
        title = remoteNote.title,
        content = remoteNote.content,
        lastEditedAt = remoteNote.lastEditedAt,
        synced = true,
      )
    )
    return true
  }

  override suspend fun deleteSyncedNoteIfUnchanged(uuid: String, lastEditedAt: String): Boolean {
    val note = local[uuid] ?: return false
    if (note.lastEditedAt != lastEditedAt || !note.synced || note.markAsDeleted) return false
    localNotes.update { notes -> notes - uuid }
    return true
  }
}

internal fun Note.toLocal(synced: Boolean, markAsDeleted: Boolean = false) =
  NoteEntity(
    id = 0,
    uuid = uuid,
    title = title,
    content = content,
    createdAt = createdAt,
    lastEditedAt = lastEditedAt,
    synced = synced,
    markAsDeleted = markAsDeleted,
  )

internal fun note(uuid: String, lastEditedAt: String, content: String = "content") =
  Note(
    uuid = uuid,
    title = "title",
    content = content,
    createdAt = "2025-07-01T10:00:00Z",
    lastEditedAt = lastEditedAt,
  )

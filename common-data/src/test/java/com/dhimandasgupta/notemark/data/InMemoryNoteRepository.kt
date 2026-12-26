package com.dhimandasgupta.notemark.data

import androidx.paging.PagingSource
import com.dhimandasgupta.notemark.data.local.datasource.NoteMarkLocalDataSource
import com.dhimandasgupta.notemark.data.remote.datasource.NoteMarkApiDataSource
import com.dhimandasgupta.notemark.data.remote.model.Note
import com.dhimandasgupta.notemark.data.remote.model.NoteResponse
import com.dhimandasgupta.notemark.data.remote.model.RefreshRequest
import com.dhimandasgupta.notemark.data.repository.NoteMarkRepository
import com.dhimandasgupta.notemark.data.repository.NoteMarkRepositoryImpl
import com.dhimandasgupta.notemark.database.NoteEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** The real [NoteMarkRepositoryImpl] over a notes table and a server in memory. */
internal class InMemoryNoteRepository(
  private val localDataSource: InMemoryLocalDataSource = InMemoryLocalDataSource(),
  private val apiDataSource: InMemoryApiDataSource = InMemoryApiDataSource(),
) :
  NoteMarkRepository by NoteMarkRepositoryImpl(
    localDataSource = lazyOf(localDataSource),
    remoteDataSource = lazyOf(apiDataSource),
  ) {
  val remote by apiDataSource::notes
  var remoteFailure by apiDataSource::fetchFailure
  val remoteFetches by apiDataSource::fetches

  val local: Map<String, NoteEntity>
    get() = localDataSource.notes.value

  fun putLocal(note: NoteEntity) = localDataSource.put(note)
}

/** The notes table in memory. Guarded writes follow the same rules as the SQL queries. */
internal class InMemoryLocalDataSource : NoteMarkLocalDataSource {
  val notes = MutableStateFlow<Map<String, NoteEntity>>(value = emptyMap())

  fun put(note: NoteEntity) = notes.update { notes -> notes + (note.uuid to note) }

  private fun remove(uuid: String): Boolean {
    if (uuid !in notes.value) return false
    notes.update { notes -> notes - uuid }
    return true
  }

  override fun notesPagingSource(): PagingSource<Int, NoteEntity> = error("Not used")

  override fun getAllNotes(): Flow<List<NoteEntity>> = notes.map { notes ->
    notes.values.filterNot { note -> note.markAsDeleted }
  }

  override fun searchNotes(query: String): Flow<List<NoteEntity>> =
    getAllNotes().map { notes ->
      notes.filter { note ->
        note.title.contains(query, ignoreCase = true) ||
          note.content.contains(query, ignoreCase = true)
      }
    }

  override suspend fun getAllNotesForSync(): List<NoteEntity> = notes.value.values.toList()

  override suspend fun getNoteByUUID(uuid: String): NoteEntity? = notes.value[uuid]

  override suspend fun createNote(noteEntity: NoteEntity): NoteEntity? = error("Not used")

  override suspend fun updateNote(
    title: String,
    content: String,
    lastEditedAt: String,
    uuid: String,
    synced: Boolean,
  ): NoteEntity? = error("Not used")

  override suspend fun markAsDeleted(noteEntity: NoteEntity): Boolean = error("Not used")

  override suspend fun deleteNote(noteEntity: NoteEntity): Boolean = remove(noteEntity.uuid)

  override suspend fun insertRemoteNotesIfMissing(noteEntities: List<NoteEntity>): Boolean {
    notes.update { notes -> noteEntities.associateBy { note -> note.uuid } + notes }
    return true
  }

  override suspend fun replaceWithRemoteNote(
    remoteNote: NoteEntity,
    expectedLastEditedAt: String,
  ): Boolean {
    val note = notes.value[remoteNote.uuid] ?: return false
    if (note.lastEditedAt != expectedLastEditedAt || note.markAsDeleted) return false
    put(
      note.copy(
        title = remoteNote.title,
        content = remoteNote.content,
        lastEditedAt = remoteNote.lastEditedAt,
        synced = true,
      )
    )
    return true
  }

  override suspend fun markSyncedIfUnchanged(uuid: String, lastEditedAt: String): Boolean {
    val note = notes.value[uuid] ?: return false
    if (note.lastEditedAt != lastEditedAt) return false
    put(note.copy(synced = true))
    return true
  }

  override suspend fun deleteSyncedNoteIfUnchanged(uuid: String, lastEditedAt: String): Boolean {
    val note = notes.value[uuid] ?: return false
    if (note.lastEditedAt != lastEditedAt || !note.synced || note.markAsDeleted) return false
    return remove(uuid)
  }

  override suspend fun deleteAllNotes(): Boolean = error("Not used")
}

/** The server in memory, for the calls a pull makes. */
internal class InMemoryApiDataSource : NoteMarkApiDataSource {
  val notes = mutableMapOf<String, Note>()
  var fetchFailure: Throwable? = null
  var fetches = 0

  override suspend fun getAllNotes(page: Int, size: Int): Result<NoteResponse> {
    fetches++
    return fetchFailure?.let { throwable -> Result.failure(throwable) }
      ?: Result.success(NoteResponse(notes = notes.values.toList(), total = notes.size))
  }

  override suspend fun createNote(noteEntity: NoteEntity): Result<Note> = error("Not used")

  override suspend fun updateNote(
    title: String,
    content: String,
    lastEditedAt: String,
    noteEntity: NoteEntity,
  ): Result<Note> = error("Not used")

  override suspend fun deleteNote(noteEntity: NoteEntity): Result<Unit> = error("Not used")

  override suspend fun logout(request: RefreshRequest): Result<Unit> = error("Not used")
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

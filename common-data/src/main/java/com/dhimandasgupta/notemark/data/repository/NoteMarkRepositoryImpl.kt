package com.dhimandasgupta.notemark.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.dhimandasgupta.notemark.common.extensions.kotlin.isIsoTimestampAfter
import com.dhimandasgupta.notemark.data.local.datasource.NoteMarkLocalDataSource
import com.dhimandasgupta.notemark.data.remote.datasource.NoteMarkApiDataSource
import com.dhimandasgupta.notemark.data.remote.model.Note
import com.dhimandasgupta.notemark.data.remote.model.NoteResponse
import com.dhimandasgupta.notemark.data.remote.model.RefreshRequest
import com.dhimandasgupta.notemark.data.remote.model.extension.toNoteEntity
import com.dhimandasgupta.notemark.database.NoteEntity
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class NoteMarkRepositoryImpl(
  localDataSource: Lazy<NoteMarkLocalDataSource>,
  remoteDataSource: Lazy<NoteMarkApiDataSource>,
) : NoteMarkRepository {
  private val localDataSource by localDataSource
  private val remoteDataSource by remoteDataSource

  override fun getPagedNotes(pageSize: Int): Flow<PagingData<NoteEntity>> =
    Pager(
        config =
          PagingConfig(
            pageSize = pageSize,
            enablePlaceholders = true,
            initialLoadSize = pageSize * 2,
          ),
        pagingSourceFactory = { localDataSource.notesPagingSource() },
      )
      .flow

  override fun getAllNotes(): Flow<List<NoteEntity>> = localDataSource.getAllNotes()

  override fun searchNotes(query: String): Flow<List<NoteEntity>> =
    localDataSource.searchNotes(query = query)

  override suspend fun getRemoteNotes(page: Int, size: Int): Result<NoteResponse> =
    remoteDataSource.getAllNotes(page = page, size = size)

  override suspend fun getAllNotesForSync(): List<NoteEntity> = localDataSource.getAllNotesForSync()

  override suspend fun getNoteByUUID(uuid: String) = localDataSource.getNoteByUUID(uuid = uuid)

  override suspend fun createNote(noteEntity: NoteEntity): NoteEntity? =
    localDataSource.createNote(noteEntity = noteEntity.copy(synced = false))

  override suspend fun updateLocalNote(
    title: String,
    content: String,
    lastEditedAt: String,
    noteEntity: NoteEntity,
  ): NoteEntity? =
    localDataSource.updateNote(
      title = title,
      content = content,
      lastEditedAt = lastEditedAt,
      uuid = noteEntity.uuid,
      synced = noteEntity.synced,
    )

  override suspend fun createNewRemoteNote(noteEntity: NoteEntity): Boolean {
    val noteCreatedRemotely = remoteDataSource.createNote(noteEntity = noteEntity)
    return noteCreatedRemotely.getOrNull() != null
  }

  override suspend fun updateRemoteNote(
    title: String,
    content: String,
    lastEditedAt: String,
    noteEntity: NoteEntity,
  ): Boolean {
    val noteUpdatedRemotely =
      remoteDataSource.updateNote(
        title = title,
        content = content,
        lastEditedAt = lastEditedAt,
        noteEntity = noteEntity,
      )
    return noteUpdatedRemotely.getOrNull() != null
  }

  override suspend fun deleteRemoteNote(noteEntity: NoteEntity): Boolean {
    val noteDeletedRemotely = remoteDataSource.deleteNote(noteEntity = noteEntity)
    return noteDeletedRemotely.getOrNull() == Unit
  }

  override suspend fun deleteLocalNote(noteEntity: NoteEntity): Boolean {
    val noteDeletedLocally = localDataSource.deleteNote(noteEntity = noteEntity)
    return noteDeletedLocally
  }

  override suspend fun markAsDeleted(noteEntity: NoteEntity): Boolean =
    localDataSource.markAsDeleted(noteEntity = noteEntity)

  override suspend fun deleteAllLocalNotes() =
    try {
      localDataSource.deleteAllNotes()
    } catch (_: Exception) {
      currentCoroutineContext().ensureActive()
      false
    }

  override suspend fun mergeRemoteNotes(
    remoteNotes: Map<String, Note>,
    localNotes: List<NoteEntity>,
  ) {
    val localNotesByUuid = localNotes.associateBy { note -> note.uuid }

    insertRemoteNotesIfMissing(
      remoteNotes = remoteNotes.values.filter { note -> note.uuid !in localNotesByUuid }
    )

    remoteNotes.values.forEach { remoteNote ->
      val localNote = localNotesByUuid[remoteNote.uuid] ?: return@forEach
      if (localNote.markAsDeleted) return@forEach
      if (isIsoTimestampAfter(first = remoteNote.lastEditedAt, second = localNote.lastEditedAt)) {
        replaceWithRemoteNote(
          remoteNote = remoteNote,
          expectedLastEditedAt = localNote.lastEditedAt,
        )
      }
    }

    // A note that was synced before but is gone from the server was deleted on another device.
    localNotes
      .asSequence()
      .filter { note -> note.synced && !note.markAsDeleted && note.uuid !in remoteNotes }
      .forEach { note ->
        deleteSyncedNoteIfUnchanged(
          uuid = note.uuid,
          lastEditedAt = note.lastEditedAt,
        )
      }
  }

  override suspend fun mergeRemoteNotes(remoteNotes: List<Note>): Unit =
    mergeRemoteNotes(
      remoteNotes = remoteNotes.associateBy { note -> note.uuid },
      localNotes = getAllNotesForSync(),
    )

  override suspend fun pushDeletes(
    localNotes: List<NoteEntity>,
    remoteNotes: Map<String, Note>,
  ): Boolean {
    var allSucceeded = true
    localNotes
      .asSequence()
      .filter { note -> note.markAsDeleted }
      .forEach { note ->
        // A note that never reached the server only needs removing here.
        val deletedRemotely = note.uuid !in remoteNotes || deleteRemoteNote(note)
        if (deletedRemotely) {
          deleteLocalNote(noteEntity = note)
        } else {
          allSucceeded = false
        }
      }
    return allSucceeded
  }

  override suspend fun pushChanges(
    localNotes: List<NoteEntity>,
    remoteNotes: Map<String, Note>,
  ): Boolean {
    var allSucceeded = true
    localNotes
      .asSequence()
      .filter { note -> !note.synced && !note.markAsDeleted }
      .forEach { note ->
        val remoteNote = remoteNotes[note.uuid]
        val uploaded =
          when {
            remoteNote == null -> createNewRemoteNote(noteEntity = note)
            // The server copy is newer; mergeRemoteNotes takes it.
            isIsoTimestampAfter(first = remoteNote.lastEditedAt, second = note.lastEditedAt) ->
              return@forEach
            else ->
              updateRemoteNote(
                title = note.title,
                content = note.content,
                lastEditedAt = note.lastEditedAt,
                noteEntity = note,
              )
          }
        if (uploaded) {
          markSyncedIfUnchanged(
            uuid = note.uuid,
            lastEditedAt = note.lastEditedAt,
          )
        } else {
          allSucceeded = false
        }
      }
    return allSucceeded
  }

  override suspend fun insertRemoteNotesIfMissing(remoteNotes: List<Note>): Boolean =
    localDataSource.insertRemoteNotesIfMissing(
      noteEntities = remoteNotes.map { note -> note.toNoteEntity(synced = true) }
    )

  override suspend fun replaceWithRemoteNote(
    remoteNote: Note,
    expectedLastEditedAt: String,
  ): Boolean =
    localDataSource.replaceWithRemoteNote(
      remoteNote = remoteNote.toNoteEntity(synced = true),
      expectedLastEditedAt = expectedLastEditedAt,
    )

  override suspend fun markSyncedIfUnchanged(
    uuid: String,
    lastEditedAt: String,
  ): Boolean = localDataSource.markSyncedIfUnchanged(uuid = uuid, lastEditedAt = lastEditedAt)

  override suspend fun deleteSyncedNoteIfUnchanged(
    uuid: String,
    lastEditedAt: String,
  ): Boolean = localDataSource.deleteSyncedNoteIfUnchanged(uuid = uuid, lastEditedAt = lastEditedAt)

  override suspend fun logout(request: RefreshRequest): Result<Unit> =
    remoteDataSource.logout(request = request)
}

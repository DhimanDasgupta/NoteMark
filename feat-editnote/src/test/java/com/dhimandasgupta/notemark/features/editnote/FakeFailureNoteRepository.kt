package com.dhimandasgupta.notemark.features.editnote

import androidx.paging.PagingData
import com.dhimandasgupta.notemark.data.remote.model.Note
import com.dhimandasgupta.notemark.data.remote.model.NoteResponse
import com.dhimandasgupta.notemark.data.remote.model.RefreshRequest
import com.dhimandasgupta.notemark.data.repository.NoteMarkRepository
import com.dhimandasgupta.notemark.database.NoteEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class FakeFailureNoteRepository : NoteMarkRepository {
  override fun getPagedNotes(pageSize: Int): Flow<PagingData<NoteEntity>> =
    flowOf(value = PagingData.empty())

  override fun getAllNotes(): Flow<List<NoteEntity>> = flowOf(value = emptyList())

  override fun searchNotes(query: String): Flow<List<NoteEntity>> = flowOf(value = emptyList())

  override suspend fun getRemoteNotes(
    page: Int,
    size: Int,
  ): Result<NoteResponse> = Result.failure(Exception("Some exception"))

  override suspend fun getNoteByUUID(uuid: String): NoteEntity? = null

  override suspend fun createNote(noteEntity: NoteEntity): NoteEntity? = null

  override suspend fun updateLocalNote(
    title: String,
    content: String,
    lastEditedAt: String,
    noteEntity: NoteEntity,
  ): NoteEntity? = null

  override suspend fun createNewRemoteNote(noteEntity: NoteEntity): Boolean = false

  override suspend fun updateRemoteNote(
    title: String,
    content: String,
    lastEditedAt: String,
    noteEntity: NoteEntity,
  ): Boolean = false

  override suspend fun markAsDeleted(noteEntity: NoteEntity): Boolean = false

  override suspend fun deleteRemoteNote(noteEntity: NoteEntity): Boolean = false

  override suspend fun deleteLocalNote(noteEntity: NoteEntity): Boolean = false

  override suspend fun deleteAllLocalNotes(): Boolean = false

  override suspend fun getAllNotesForSync(): List<NoteEntity> = emptyList()

  override suspend fun mergeRemoteNotes(
    remoteNotes: Map<String, Note>,
    localNotes: List<NoteEntity>,
  ) = Unit

  override suspend fun mergeRemoteNotes(remoteNotes: List<Note>) = Unit

  override suspend fun pushDeletes(
    localNotes: List<NoteEntity>,
    remoteNotes: Map<String, Note>,
  ): Boolean = false

  override suspend fun pushChanges(
    localNotes: List<NoteEntity>,
    remoteNotes: Map<String, Note>,
  ): Boolean = false

  override suspend fun insertRemoteNotesIfMissing(remoteNotes: List<Note>): Boolean = false

  override suspend fun replaceWithRemoteNote(
    remoteNote: Note,
    expectedLastEditedAt: String,
  ): Boolean = false

  override suspend fun markSyncedIfUnchanged(
    uuid: String,
    lastEditedAt: String,
  ): Boolean = false

  override suspend fun deleteSyncedNoteIfUnchanged(
    uuid: String,
    lastEditedAt: String,
  ): Boolean = false

  override suspend fun logout(request: RefreshRequest): Result<Unit> =
    Result.failure(Exception("Some exception"))
}

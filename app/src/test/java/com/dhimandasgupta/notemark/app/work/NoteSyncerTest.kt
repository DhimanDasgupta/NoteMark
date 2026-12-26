package com.dhimandasgupta.notemark.app.work

import androidx.paging.PagingSource
import com.dhimandasgupta.notemark.data.local.datasource.NoteMarkLocalDataSource
import com.dhimandasgupta.notemark.data.remote.api.AuthenticationException
import com.dhimandasgupta.notemark.data.remote.datasource.NoteMarkApiDataSource
import com.dhimandasgupta.notemark.data.remote.model.Note
import com.dhimandasgupta.notemark.data.remote.model.NoteResponse
import com.dhimandasgupta.notemark.data.remote.model.RefreshRequest
import com.dhimandasgupta.notemark.data.remote.model.extension.toNote
import com.dhimandasgupta.notemark.data.repository.NoteMarkRepositoryImpl
import com.dhimandasgupta.notemark.data.repository.SyncRepository
import com.dhimandasgupta.notemark.data.repository.UserRepository
import com.dhimandasgupta.notemark.database.NoteEntity
import com.dhimandasgupta.notemark.proto.Sync
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Test

class NoteSyncerTest {
  private val localNotes = InMemoryLocalDataSource()
  private val server = InMemoryApiDataSource()
  private val syncRepository = RecordingSyncRepository()
  private val userRepository = RecordingUserRepository()
  private val syncer =
    NoteSyncer(
      noteMarkRepository =
        NoteMarkRepositoryImpl(
          localDataSource = lazyOf(localNotes),
          remoteDataSource = lazyOf(server),
        ),
      syncRepository = syncRepository,
      userRepository = userRepository,
    )

  @Test
  fun `new local note is uploaded and marked synced`() = runTest {
    localNotes.put(localNote(uuid = "a", lastEditedAt = T1, synced = false))

    assertEquals(SyncOutcome.Success, syncer.sync())

    assertEquals(listOf("create a"), server.calls)
    assertTrue(localNotes.notes.value.getValue("a").synced)
    assertEquals(T1, server.notes.getValue("a").lastEditedAt)
    assertTrue(syncRepository.lastUploadedTime.isNotEmpty())
  }

  @Test
  fun `note edited during upload stays unsynced with the edit kept`() = runTest {
    localNotes.put(localNote(uuid = "a", lastEditedAt = T1, synced = false))
    server.onUpload = { note ->
      localNotes.put(note.copy(content = "edited meanwhile", lastEditedAt = T2, synced = false))
    }

    syncer.sync()

    val local = localNotes.notes.value.getValue("a")
    assertFalse(local.synced)
    assertEquals("edited meanwhile", local.content)
  }

  @Test
  fun `remote newer edit wins over an unsynced local edit`() = runTest {
    localNotes.put(localNote(uuid = "a", lastEditedAt = T1, synced = false))
    server.notes["a"] = remoteNote(uuid = "a", lastEditedAt = T2, content = "server")

    assertEquals(SyncOutcome.Success, syncer.sync())

    assertTrue(server.calls.isEmpty())
    val local = localNotes.notes.value.getValue("a")
    assertEquals("server", local.content)
    assertEquals(T2, local.lastEditedAt)
    assertTrue(local.synced)
  }

  @Test
  fun `timestamps with different UTC offsets compare by instant`() = runTest {
    // 09:30-02:00 is 11:30Z, so the local edit is newer although it sorts first as text.
    localNotes.put(
      localNote(uuid = "a", lastEditedAt = "2025-07-01T09:30:00-02:00", synced = false)
    )
    server.notes["a"] = remoteNote(uuid = "a", lastEditedAt = "2025-07-01T10:00:00Z")

    syncer.sync()

    assertEquals(listOf("update a"), server.calls)
    assertTrue(localNotes.notes.value.getValue("a").synced)
  }

  @Test
  fun `server note is downloaded as synced`() = runTest {
    server.notes["b"] = remoteNote(uuid = "b", lastEditedAt = T1)

    syncer.sync()

    assertTrue(localNotes.notes.value.getValue("b").synced)
  }

  @Test
  fun `synced note missing from the server is deleted locally`() = runTest {
    localNotes.put(localNote(uuid = "a", lastEditedAt = T1, synced = true))

    syncer.sync()

    assertNull(localNotes.notes.value["a"])
  }

  @Test
  fun `deleted note that never reached the server is removed without a remote call`() = runTest {
    localNotes.put(localNote(uuid = "a", lastEditedAt = T1, synced = false, markAsDeleted = true))

    assertEquals(SyncOutcome.Success, syncer.sync())

    assertTrue(server.calls.isEmpty())
    assertNull(localNotes.notes.value["a"])
  }

  @Test
  fun `deleted note on the server is deleted remotely then locally`() = runTest {
    localNotes.put(localNote(uuid = "a", lastEditedAt = T1, synced = true, markAsDeleted = true))
    server.notes["a"] = remoteNote(uuid = "a", lastEditedAt = T1)

    syncer.sync()

    assertEquals(listOf("delete a"), server.calls)
    assertNull(localNotes.notes.value["a"])
    assertNull(server.notes["a"])
  }

  @Test
  fun `network failure retries and leaves the sync times unchanged`() = runTest {
    server.fetchFailure = IOException("offline")

    assertEquals(SyncOutcome.Retry, syncer.sync())

    assertEquals("", syncRepository.lastUploadedTime)
    assertEquals("", syncRepository.lastDownloadedTime)
  }

  @Test
  fun `failed upload retries and leaves the note unsynced`() = runTest {
    localNotes.put(localNote(uuid = "a", lastEditedAt = T1, synced = false))
    server.failUploads = true

    assertEquals(SyncOutcome.Retry, syncer.sync())

    assertFalse(localNotes.notes.value.getValue("a").synced)
    assertEquals("", syncRepository.lastUploadedTime)
  }

  @Test
  fun `authentication failure logs the user out without retrying`() = runTest {
    server.fetchFailure = AuthenticationException(message = "expired")

    assertEquals(SyncOutcome.Failure, syncer.sync())

    assertTrue(userRepository.deleted)
  }
}

private const val T1 = "2025-07-01T10:00:00Z"
private const val T2 = "2025-07-01T11:00:00Z"

private fun localNote(
  uuid: String,
  lastEditedAt: String,
  synced: Boolean,
  markAsDeleted: Boolean = false,
) =
  NoteEntity(
    id = 0,
    uuid = uuid,
    title = "title",
    content = "local",
    createdAt = T1,
    lastEditedAt = lastEditedAt,
    synced = synced,
    markAsDeleted = markAsDeleted,
  )

private fun remoteNote(
  uuid: String,
  lastEditedAt: String,
  content: String = "remote",
) =
  Note(
    uuid = uuid,
    title = "title",
    content = content,
    createdAt = T1,
    lastEditedAt = lastEditedAt,
  )

/** The notes table in memory. Guarded writes follow the same rules as the SQL queries. */
private class InMemoryLocalDataSource : NoteMarkLocalDataSource {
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

/** The server in memory. */
private class InMemoryApiDataSource : NoteMarkApiDataSource {
  val notes = mutableMapOf<String, Note>()
  val calls = mutableListOf<String>()
  var fetchFailure: Throwable? = null
  var failUploads = false
  var onUpload: (NoteEntity) -> Unit = {}

  override suspend fun getAllNotes(page: Int, size: Int): Result<NoteResponse> =
    fetchFailure?.let { throwable -> Result.failure(throwable) }
      ?: Result.success(NoteResponse(notes = notes.values.toList(), total = notes.size))

  override suspend fun createNote(noteEntity: NoteEntity): Result<Note> =
    upload(call = "create", noteEntity = noteEntity)

  override suspend fun updateNote(
    title: String,
    content: String,
    lastEditedAt: String,
    noteEntity: NoteEntity,
  ): Result<Note> =
    upload(
      call = "update",
      noteEntity = noteEntity.copy(title = title, content = content, lastEditedAt = lastEditedAt),
    )

  private fun upload(call: String, noteEntity: NoteEntity): Result<Note> {
    calls += "$call ${noteEntity.uuid}"
    if (failUploads) return Result.failure(IOException("upload failed"))
    val note = noteEntity.toNote()
    notes[note.uuid] = note
    onUpload(noteEntity)
    return Result.success(note)
  }

  override suspend fun deleteNote(noteEntity: NoteEntity): Result<Unit> {
    calls += "delete ${noteEntity.uuid}"
    return if (notes.remove(noteEntity.uuid) != null) Result.success(Unit)
    else Result.failure(IOException("not found"))
  }

  override suspend fun logout(request: RefreshRequest): Result<Unit> = error("Not used")
}

private class RecordingSyncRepository : SyncRepository {
  var lastUploadedTime = ""
  var lastDownloadedTime = ""

  override fun getSync(): Flow<Sync> = emptyFlow()

  override suspend fun saveSyncing(isSyncing: Boolean) = Unit

  override suspend fun saveSyncDuration(syncDuration: Sync.SyncDuration) = Unit

  override suspend fun saveLastDownloadedTime(downLoadedTime: String) {
    lastDownloadedTime = downLoadedTime
  }

  override suspend fun saveLastUploadedTime(uploadedTime: String) {
    lastUploadedTime = uploadedTime
  }

  override suspend fun saveDeleteLocalNotesOnLogout(deleteLocalNotesOnLogout: Boolean) = Unit

  override suspend fun reset() = Unit
}

private class RecordingUserRepository(
  private val delegate: UserRepository = FakeSuccessfulUserRepository()
) : UserRepository by delegate {
  var deleted = false

  override suspend fun deleteUser() {
    deleted = true
  }
}

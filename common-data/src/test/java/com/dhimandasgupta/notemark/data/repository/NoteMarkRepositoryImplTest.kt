package com.dhimandasgupta.notemark.data.repository

import com.dhimandasgupta.notemark.data.InMemoryNoteRepository
import com.dhimandasgupta.notemark.data.note
import com.dhimandasgupta.notemark.data.toLocal
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

class NoteMarkRepositoryImplTest {
  private val repository = InMemoryNoteRepository()

  @Test
  fun `server only note is inserted as synced`() = runTest {
    repository.mergeRemoteNotes(remoteNotes = listOf(note(uuid = "a", lastEditedAt = T1)))

    assertTrue(repository.local.getValue("a").synced)
  }

  @Test
  fun `newer server edit replaces the local note`() = runTest {
    repository.putLocal(note(uuid = "a", lastEditedAt = T1).toLocal(synced = true))

    repository.mergeRemoteNotes(
      remoteNotes = listOf(note(uuid = "a", lastEditedAt = T2, content = "server"))
    )

    assertEquals("server", repository.local.getValue("a").content)
    assertEquals(T2, repository.local.getValue("a").lastEditedAt)
  }

  @Test
  fun `older server edit keeps the unsynced local edit`() = runTest {
    repository.putLocal(
      note(uuid = "a", lastEditedAt = T2, content = "local").toLocal(synced = false)
    )

    repository.mergeRemoteNotes(
      remoteNotes = listOf(note(uuid = "a", lastEditedAt = T1, content = "server"))
    )

    val local = repository.local.getValue("a")
    assertEquals("local", local.content)
    assertFalse(local.synced)
  }

  @Test
  fun `synced note gone from the server is deleted`() = runTest {
    repository.putLocal(note(uuid = "a", lastEditedAt = T1).toLocal(synced = true))

    repository.mergeRemoteNotes(remoteNotes = emptyList())

    assertNull(repository.local["a"])
  }

  @Test
  fun `unsynced note missing on the server is kept for upload`() = runTest {
    repository.putLocal(note(uuid = "a", lastEditedAt = T1).toLocal(synced = false))

    repository.mergeRemoteNotes(remoteNotes = emptyList())

    assertFalse(repository.local.getValue("a").synced)
  }

  @Test
  fun `note marked as deleted is left for the delete step`() = runTest {
    repository.putLocal(
      note(uuid = "a", lastEditedAt = T1).toLocal(synced = true, markAsDeleted = true)
    )

    repository.mergeRemoteNotes(
      remoteNotes = listOf(note(uuid = "a", lastEditedAt = T2, content = "server"))
    )

    val local = repository.local.getValue("a")
    assertTrue(local.markAsDeleted)
    assertEquals(T1, local.lastEditedAt)
  }

  private companion object {
    const val T1 = "2025-07-01T10:00:00Z"
    const val T2 = "2025-07-01T11:00:00Z"
  }
}

package com.dhimandasgupta.notemark.data.repository

import com.dhimandasgupta.notemark.data.FakeFailureUserRepository
import com.dhimandasgupta.notemark.data.FakeSuccessfulUserRepository
import com.dhimandasgupta.notemark.data.InMemoryNoteRepository
import com.dhimandasgupta.notemark.data.note
import com.dhimandasgupta.notemark.data.toLocal
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

class NoteRefreshRepositoryImplTest {
  private val noteRepository = InMemoryNoteRepository()

  private fun refreshRepository(userRepository: UserRepository = FakeSuccessfulUserRepository()) =
    NoteRefreshRepositoryImpl(
      noteMarkRepository = lazyOf(noteRepository),
      userRepository = lazyOf(userRepository),
    )

  @Test
  fun `refresh merges the server notes into the local table`() = runTest {
    noteRepository.remote["a"] = note(uuid = "a", lastEditedAt = T1)
    noteRepository.putLocal(note(uuid = "b", lastEditedAt = T1).toLocal(synced = false))

    assertTrue(refreshRepository().refreshNotes())

    assertEquals(setOf("a", "b"), noteRepository.local.keys)
    assertTrue(noteRepository.local.getValue("a").synced)
    assertFalse(noteRepository.local.getValue("b").synced)
  }

  @Test
  fun `refresh reports a failed fetch and leaves the table alone`() = runTest {
    noteRepository.remoteFailure = IOException("offline")
    noteRepository.putLocal(note(uuid = "b", lastEditedAt = T1).toLocal(synced = true))

    assertFalse(refreshRepository().refreshNotes())

    assertEquals(setOf("b"), noteRepository.local.keys)
  }

  @Test
  fun `refresh after logout does not write server notes`() = runTest {
    noteRepository.remote["a"] = note(uuid = "a", lastEditedAt = T1)

    refreshRepository(userRepository = FakeFailureUserRepository()).refreshNotes()

    assertTrue(noteRepository.local.isEmpty())
  }

  @Test
  fun `every refresh fetches from the server`() = runTest {
    val repository = refreshRepository()

    repository.refreshNotes()
    repository.refreshNotes()

    assertEquals(2, noteRepository.remoteFetches)
  }

  private companion object {
    const val T1 = "2025-07-01T10:00:00Z"
  }
}

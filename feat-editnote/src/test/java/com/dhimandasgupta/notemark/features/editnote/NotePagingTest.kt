package com.dhimandasgupta.notemark.features.editnote

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.dhimandasgupta.notemark.data.repository.NoteMarkRepository
import com.dhimandasgupta.notemark.database.NoteEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotePagingTest {
  private val noteA = noteEntity(id = 2, uuid = "a")
  private val noteB = noteEntity(id = 1, uuid = "b")
  private val repository = TwoNotesRepository(notes = listOf(noteA, noteB))

  @Test
  fun `opening the open note keeps the draft and changes the mode`() = runTest {
    val stateMachine = stateMachine()
    stateMachine.state.test {
      awaitState { state -> state.noteEntity == noteA }
      stateMachine.dispatch(EditNoteAction.UpdateTitle(title = "draft"))
      awaitState { state -> state.title == "draft" }

      stateMachine.dispatch(EditNoteAction.OpenNote(uuid = "a", mode = Mode.EditMode))

      assertEquals("draft", awaitState { state -> state.mode == Mode.EditMode }.title)
    }
  }

  @Test
  fun `opening another note loads it together with the mode`() = runTest {
    val stateMachine = stateMachine()
    stateMachine.state.test {
      awaitState { state -> state.noteEntity == noteA }
      stateMachine.dispatch(EditNoteAction.UpdateTitle(title = "draft"))
      awaitState { state -> state.title == "draft" }

      stateMachine.dispatch(EditNoteAction.OpenNote(uuid = "b", mode = Mode.ReaderMode))

      // The very next state is complete: the mode never applies to the previous note.
      assertEquals(
        EditNoteState(
          title = noteB.title,
          content = noteB.content,
          noteEntity = noteB,
          mode = Mode.ReaderMode,
        ),
        awaitItem(),
      )
    }
  }

  @Test
  fun `opening an unknown note changes nothing`() = runTest {
    val stateMachine = stateMachine()
    stateMachine.state.test {
      awaitState { state -> state.noteEntity == noteA }

      stateMachine.dispatch(EditNoteAction.OpenNote(uuid = "gone", mode = Mode.EditMode))
      stateMachine.dispatch(EditNoteAction.UpdateTitle(title = "still a"))

      val state = awaitState { state -> state.title == "still a" }
      assertEquals(noteA, state.noteEntity)
      assertEquals(Mode.ViewMode, state.mode)
      expectNoEvents()
    }
  }

  @Test
  fun `a note opened from the pager is the one that is saved`() = runTest {
    val stateMachine = stateMachine()
    stateMachine.state.test {
      awaitState { state -> state.noteEntity == noteA }
      stateMachine.dispatch(EditNoteAction.OpenNote(uuid = "b", mode = Mode.EditMode))
      awaitState { state -> state.noteEntity == noteB }
      stateMachine.dispatch(EditNoteAction.UpdateTitle(title = "edited"))
      awaitState { state -> state.title == "edited" }
      stateMachine.dispatch(EditNoteAction.Save)

      awaitState { state -> state.saved == true }
      assertEquals(listOf("b" to "edited"), repository.updates)
    }
  }

  @Test
  fun `note pages keep the list order`() = runTest {
    assertEquals(listOf("a", "b"), presenter(repository).notePages.first().map { it.uuid })
  }

  @Test
  fun `note pages are empty when loading fails`() = runTest {
    val failing =
      object : NoteMarkRepository by repository {
        override fun getAllNotes(): Flow<List<NoteEntity>> = flow { error("Some exception") }
      }

    assertTrue(presenter(failing).notePages.first().isEmpty())
  }

  private fun TestScope.stateMachine() =
    EditNoteStateMachineFactory(noteMarkRepository = repository, noteId = "a")
      .launchIn(backgroundScope)

  private fun presenter(repository: NoteMarkRepository) =
    EditNotePresenter(
      noteId = "a",
      editNoteStateMachineFactoryBuilder =
        object : EditNoteStateMachineFactoryBuilder {
          override fun create(noteId: String) =
            EditNoteStateMachineFactory(noteMarkRepository = repository, noteId = noteId)
        },
    )

  private suspend fun ReceiveTurbine<EditNoteState>.awaitState(
    predicate: (EditNoteState) -> Boolean
  ): EditNoteState {
    while (true) {
      val state = awaitItem()
      if (predicate(state)) return state
    }
  }
}

private class TwoNotesRepository(
  private val notes: List<NoteEntity>,
  private val delegate: NoteMarkRepository = FakeSuccessfulNoteRepository(),
) : NoteMarkRepository by delegate {
  val updates = mutableListOf<Pair<String, String>>()

  override fun getAllNotes(): Flow<List<NoteEntity>> = flowOf(value = notes)

  override suspend fun getNoteByUUID(uuid: String): NoteEntity? = notes.firstOrNull { note ->
    note.uuid == uuid
  }

  override suspend fun updateLocalNote(
    title: String,
    content: String,
    lastEditedAt: String,
    noteEntity: NoteEntity,
  ): NoteEntity {
    updates += noteEntity.uuid to title
    return noteEntity.copy(title = title, content = content, lastEditedAt = lastEditedAt)
  }
}

private fun noteEntity(id: Long, uuid: String) =
  NoteEntity(
    id = id,
    uuid = uuid,
    title = "Title $uuid",
    content = "Content $uuid",
    createdAt = "2025-06-29T19:18:24.369Z",
    lastEditedAt = "2025-06-29T19:18:24.369Z",
    synced = true,
    markAsDeleted = false,
  )

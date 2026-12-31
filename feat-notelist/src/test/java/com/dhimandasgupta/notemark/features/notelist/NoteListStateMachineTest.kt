package com.dhimandasgupta.notemark.features.notelist

import com.dhimandasgupta.notemark.features.notelist.NoteListState.NoteListStateWithNoNotes
import com.dhimandasgupta.notemark.features.notelist.NoteListState.NoteListStateWithNotes
import com.dhimandasgupta.notemark.features.notelist.NoteListState.NoteListStateWithSearch
import com.dhimandasgupta.notemark.proto.User
import com.freeletics.flowredux2.FlowReduxStateMachine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NoteListStateMachineTest {
  private val user = User.newBuilder().setUserName("Some User name").build()
  private val userRepository = FakeUserRepository(user = user)
  private val noteMarkRepository = FakeNoteListRepository()
  private val noteRefreshRepository = FakeNoteRefreshRepository()

  @Before
  fun setUp() {
    // PagedNotes presents its pages on the main dispatcher; runTest shares this scheduler.
    Dispatchers.setMain(StandardTestDispatcher())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `default state is loading without notes`() {
    assertEquals(
      NoteListStateWithNoNotes(userName = null, loading = true),
      NoteListStateMachineFactory.defaultNoteListState,
    )
  }

  @Test
  fun `stops loading with no notes when the repository is empty`() = runTest {
    val stateMachine = launchStateMachine()

    assertEquals(
      NoteListStateWithNoNotes(userName = "Some User name", loading = false),
      stateMachine.state.value,
    )
  }

  @Test
  fun `uses an empty user name when no user is stored`() = runTest {
    userRepository.user.value = null
    val stateMachine = launchStateMachine()

    assertEquals("", stateMachine.state.value.userName)
  }

  @Test
  fun `moves to the notes state once notes are paged in`() = runTest {
    val notes = listOf(noteEntity(id = 1), noteEntity(id = 2))
    noteMarkRepository.notes.value = notes
    val stateMachine = launchStateMachine()

    assertEquals(
      NoteListStateWithNotes(userName = "Some User name", loading = false, notes = notes),
      stateMachine.state.value,
    )
  }

  @Test
  fun `follows notes added after launch`() = runTest {
    val stateMachine = launchStateMachine()

    noteMarkRepository.notes.value = listOf(noteEntity(id = 1))
    runCurrent()

    assertEquals(
      listOf(noteEntity(id = 1)),
      (stateMachine.state.value as NoteListStateWithNotes).notes,
    )
  }

  @Test
  fun `returns to the no notes state when the last note goes away`() = runTest {
    noteMarkRepository.notes.value = listOf(noteEntity(id = 1))
    val stateMachine = launchStateMachine()

    noteMarkRepository.notes.value = emptyList()
    runCurrent()

    assertEquals(
      NoteListStateWithNoNotes(userName = "Some User name", loading = false),
      stateMachine.state.value,
    )
  }

  @Test
  fun `updates the user name while showing notes`() = runTest {
    noteMarkRepository.notes.value = listOf(noteEntity(id = 1))
    val stateMachine = launchStateMachine()

    userRepository.user.value = user.toBuilder().setUserName("Another name").build()
    runCurrent()

    assertEquals("Another name", stateMachine.state.value.userName)
  }

  @Test
  fun `NoteDelete marks the note as deleted`() = runTest {
    noteMarkRepository.notes.value = listOf(noteEntity(id = 1), noteEntity(id = 2))
    val stateMachine = launchStateMachine()

    dispatchAndRun(
      stateMachine = stateMachine,
      action = NoteListAction.NoteDelete(uuid = "uuid-1"),
    )

    assertEquals(listOf(noteEntity(id = 1)), noteMarkRepository.markedAsDeleted)
    assertEquals(
      listOf(noteEntity(id = 2)),
      (stateMachine.state.value as NoteListStateWithNotes).notes,
    )
  }

  @Test
  fun `NoteDelete with an unknown uuid deletes nothing`() = runTest {
    noteMarkRepository.notes.value = listOf(noteEntity(id = 1))
    val stateMachine = launchStateMachine()

    dispatchAndRun(
      stateMachine = stateMachine,
      action = NoteListAction.NoteDelete(uuid = "unknown"),
    )

    assertTrue(noteMarkRepository.markedAsDeleted.isEmpty())
    assertEquals(
      listOf(noteEntity(id = 1)),
      (stateMachine.state.value as NoteListStateWithNotes).notes,
    )
  }

  @Test
  fun `LoadNextNotes keeps the notes when everything is loaded`() = runTest {
    val notes = listOf(noteEntity(id = 1), noteEntity(id = 2))
    noteMarkRepository.notes.value = notes
    val stateMachine = launchStateMachine()

    dispatchAndRun(
      stateMachine = stateMachine,
      action = NoteListAction.LoadNextNotes,
    )

    assertEquals(
      NoteListStateWithNotes(userName = "Some User name", loading = false, notes = notes),
      stateMachine.state.value,
    )
  }

  @Test
  fun `refreshes from the server once on launch`() = runTest {
    noteMarkRepository.notes.value = listOf(noteEntity(id = 1))
    launchStateMachine()

    // Moving from no notes to notes does not count as entering again.
    assertEquals(1, noteRefreshRepository.refreshCount)
  }

  @Test
  fun `Refresh shows refreshing until the refresh finishes`() = runTest {
    noteMarkRepository.notes.value = listOf(noteEntity(id = 1))
    val stateMachine = launchStateMachine()
    val gate = CompletableDeferred<Unit>()
    noteRefreshRepository.gate = gate

    dispatchAndRun(stateMachine = stateMachine, action = NoteListAction.Refresh)

    assertTrue(stateMachine.state.value.refreshing)
    assertEquals(2, noteRefreshRepository.refreshCount)

    gate.complete(Unit)
    runCurrent()

    assertFalse(stateMachine.state.value.refreshing)
  }

  @Test
  fun `Refresh while refreshing does not start another one`() = runTest {
    val stateMachine = launchStateMachine()
    noteRefreshRepository.gate = CompletableDeferred()

    dispatchAndRun(stateMachine = stateMachine, action = NoteListAction.Refresh)
    dispatchAndRun(stateMachine = stateMachine, action = NoteListAction.Refresh)

    assertEquals(2, noteRefreshRepository.refreshCount)
  }

  @Test
  fun `Refresh works on an empty board and survives notes arriving`() = runTest {
    val stateMachine = launchStateMachine()
    val gate = CompletableDeferred<Unit>()
    noteRefreshRepository.gate = gate

    dispatchAndRun(stateMachine = stateMachine, action = NoteListAction.Refresh)
    noteMarkRepository.notes.value = listOf(noteEntity(id = 1))
    runCurrent()

    val refreshingState = stateMachine.state.value
    assertTrue(refreshingState is NoteListStateWithNotes)
    assertTrue(refreshingState.refreshing)

    gate.complete(Unit)
    runCurrent()

    assertEquals(
      NoteListStateWithNotes(
        userName = "Some User name",
        loading = false,
        notes = listOf(noteEntity(id = 1)),
      ),
      stateMachine.state.value,
    )
  }

  @Test
  fun `Search moves to the search state with the matching notes`() = runTest {
    val notes = listOf(noteEntity(id = 1), noteEntity(id = 2))
    noteMarkRepository.notes.value = notes
    val stateMachine = launchStateMachine()

    dispatchAndRun(stateMachine = stateMachine, action = NoteListAction.Search(query = " title 2 "))

    assertEquals(
      NoteListStateWithSearch(
        userName = "Some User name",
        loading = false,
        notes = notes,
        query = "title 2",
        results = NoteSearchResults(query = "title 2", notes = notes.drop(1)),
      ),
      stateMachine.state.value,
    )
  }

  @Test
  fun `a blank Search does not leave the list`() = runTest {
    noteMarkRepository.notes.value = listOf(noteEntity(id = 1))
    val stateMachine = launchStateMachine()

    dispatchAndRun(stateMachine = stateMachine, action = NoteListAction.Search(query = "  "))

    assertTrue(stateMachine.state.value is NoteListStateWithNotes)
    assertTrue(noteMarkRepository.searches.isEmpty())
  }

  @Test
  fun `a blank Search goes back to the current notes`() = runTest {
    noteMarkRepository.notes.value = listOf(noteEntity(id = 1), noteEntity(id = 2))
    val stateMachine = launchStateMachine()
    dispatchAndRun(stateMachine = stateMachine, action = NoteListAction.Search(query = "title"))
    dispatchAndRun(
      stateMachine = stateMachine,
      action = NoteListAction.NoteDelete(uuid = "uuid-1"),
    )
    assertEquals(
      listOf(noteEntity(id = 2)),
      (stateMachine.state.value as NoteListStateWithSearch).results?.notes,
    )

    dispatchAndRun(stateMachine = stateMachine, action = NoteListAction.Search(query = ""))

    assertEquals(
      NoteListStateWithNotes(
        userName = "Some User name",
        loading = false,
        notes = listOf(noteEntity(id = 2)),
      ),
      stateMachine.state.value,
    )
  }

  @Test
  fun `searching an empty board finds nothing and returns to it`() = runTest {
    val stateMachine = launchStateMachine()

    dispatchAndRun(stateMachine = stateMachine, action = NoteListAction.Search(query = "a"))
    assertEquals(
      NoteSearchResults(query = "a", notes = emptyList()),
      (stateMachine.state.value as NoteListStateWithSearch).results,
    )

    dispatchAndRun(stateMachine = stateMachine, action = NoteListAction.Search(query = ""))
    assertEquals(
      NoteListStateWithNoNotes(userName = "Some User name", loading = false),
      stateMachine.state.value,
    )
  }

  @Test
  fun `later queries wait for a pause in typing and keep the previous results`() = runTest {
    noteMarkRepository.notes.value = listOf(noteEntity(id = 1), noteEntity(id = 2))
    val stateMachine = launchStateMachine()
    dispatchAndRun(stateMachine = stateMachine, action = NoteListAction.Search(query = "t"))

    dispatchAndRun(stateMachine = stateMachine, action = NoteListAction.Search(query = "title"))
    advanceTimeBy(delayTime = SearchDebounce / 2)
    dispatchAndRun(stateMachine = stateMachine, action = NoteListAction.Search(query = "title 2"))
    advanceTimeBy(delayTime = SearchDebounce / 2)
    runCurrent()
    assertEquals("t", (stateMachine.state.value as NoteListStateWithSearch).results?.query)

    advanceTimeBy(delayTime = SearchDebounce)
    runCurrent()

    assertEquals(
      NoteSearchResults(query = "title 2", notes = listOf(noteEntity(id = 2))),
      (stateMachine.state.value as NoteListStateWithSearch).results,
    )
    assertEquals(listOf("t", "title 2"), noteMarkRepository.searches)
  }

  private fun TestScope.launchStateMachine():
    FlowReduxStateMachine<StateFlow<NoteListState>, NoteListAction> {
    val stateMachine =
      NoteListStateMachineFactory(
          userRepository = userRepository,
          noteMarkRepository = noteMarkRepository,
          noteRefreshRepository = noteRefreshRepository,
          pagedNotes =
            PagedNotes(
              noteMarkRepository = noteMarkRepository,
              userRepository = userRepository,
              scope = backgroundScope,
            ),
        )
        .launchIn(scope = backgroundScope)
    // The state is shared lazily, so the machine only runs while something collects it.
    backgroundScope.launch { stateMachine.state.collect() }
    runCurrent()
    return stateMachine
  }

  private suspend fun TestScope.dispatchAndRun(
    stateMachine: FlowReduxStateMachine<StateFlow<NoteListState>, NoteListAction>,
    action: NoteListAction,
  ) {
    stateMachine.dispatch(action = action)
    runCurrent()
  }
}

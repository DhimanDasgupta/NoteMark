package com.dhimandasgupta.notemark.features.notelist

import app.cash.molecule.RecompositionMode
import app.cash.molecule.moleculeFlow
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.dhimandasgupta.notemark.common.android.ConnectionState
import com.dhimandasgupta.notemark.common.state.impl.AppEvent
import com.dhimandasgupta.notemark.common.state.impl.AppEventConsumed
import com.dhimandasgupta.notemark.common.state.impl.AppStateMachineFactory
import com.dhimandasgupta.notemark.common.state.impl.AppStateStore
import com.dhimandasgupta.notemark.database.NoteEntity
import com.dhimandasgupta.notemark.proto.User
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NoteListPresenterTest {
  private val user = User.newBuilder().setUserName("Some User name").build()
  private val notes = listOf(noteEntity(id = 1), noteEntity(id = 2))

  private val connectivity = MutableStateFlow<ConnectionState>(value = ConnectionState.Available)
  private val userRepository = FakeUserRepository(user = user)
  private val syncRepository = FakeSyncRepository()
  private val noteListRepository = FakeNoteListRepository(notes = notes)

  // Created on first use, after setUp, so the test scope shares the main dispatcher's scheduler
  private val testScope by lazy { TestScope() }

  private val presenter by lazy {
    NoteListPresenter(
      appStateStore =
        AppStateStore(
          appStateMachineFactory =
            AppStateMachineFactory(
              applicationContext = fakeApplication(versionName = "1.2.3"),
              userRepository = userRepository,
              syncRepository = syncRepository,
              noteMarkRepository = FakeNoteMarkRepository(logoutResult = Result.success(Unit)),
              syncScheduler = FakeSyncScheduler(),
              appShortcuts = FakeAppShortcuts(),
              connectivityObserver = { connectivity },
            ),
          scope = testScope.backgroundScope,
        ),
      noteListStateMachineFactory =
        NoteListStateMachineFactory(
          userRepository = userRepository,
          noteMarkRepository = noteListRepository,
          noteRefreshRepository = FakeNoteRefreshRepository(),
          pagedNotes =
            PagedNotes(
              noteMarkRepository = noteListRepository,
              userRepository = userRepository,
              scope = testScope.backgroundScope,
            ),
        ),
    )
  }

  private val uiModels = moleculeFlow(mode = RecompositionMode.Immediate) { presenter.uiModel() }

  private val loadedUiModel =
    NoteListUiModel(
      userName = "Some User name",
      loading = false,
      noteEntities = persistentListOf(notes[0].toUiModel(), notes[1].toUiModel()),
      isConnected = true,
    )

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
  fun `starts with the default ui model`() = testScope.runTest {
    uiModels.test {
      assertEquals(NoteListUiModel.defaultOrEmpty, awaitItem())
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `keeps the restored notes until the notes are loaded`() = testScope.runTest {
    val restored = loadedUiModel.copy(noteEntities = persistentListOf(notes[0].toUiModel()))

    moleculeFlow(mode = RecompositionMode.Immediate) { presenter.uiModel(initial = restored) }
      .test {
        assertEquals(restored, awaitItem())
        awaitUiModel { model ->
          assertTrue(model.noteEntities.isNotEmpty())
          assertFalse(model.loading)
          model == loadedUiModel
        }
        cancelAndIgnoreRemainingEvents()
      }
  }

  @Test
  fun `shows the logged in user's notes`() = testScope.runTest {
    uiModels.test {
      awaitUiModel { model -> model == loadedUiModel }
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `losing connectivity shows a network event`() = testScope.runTest {
    uiModels.test {
      awaitUiModel { model -> model == loadedUiModel }

      connectivity.value = ConnectionState.Unavailable

      val offline = awaitUiModel { model -> !model.isConnected }
      assertTrue(offline.appEvent is AppEvent.NetworkUnAvailable)
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `dispatchAppAction consumes the network event`() = testScope.runTest {
    uiModels.test {
      awaitUiModel { model -> model == loadedUiModel }
      connectivity.value = ConnectionState.Unavailable
      val event = awaitUiModel { model -> model.appEvent != null }.appEvent!!

      presenter.dispatchAppAction(action = AppEventConsumed(appEvent = event))

      assertNull(awaitUiModel { model -> model.appEvent == null }.appEvent)
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `a logout is shown ahead of pending network events`() = testScope.runTest {
    uiModels.test {
      awaitUiModel { model -> model == loadedUiModel }
      connectivity.value = ConnectionState.Unavailable
      awaitUiModel { model -> model.appEvent is AppEvent.NetworkUnAvailable }

      userRepository.user.value = null

      awaitUiModel { model -> model.appEvent is AppEvent.Logout }
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `shows sync progress while syncing`() = testScope.runTest {
    uiModels.test {
      awaitUiModel { model -> model == loadedUiModel }

      syncRepository.saveSyncing(isSyncing = true)

      awaitUiModel { model -> model == loadedUiModel.copy(showSyncProgress = true) }
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `dispatchAction deletes the note`() = testScope.runTest {
    uiModels.test {
      awaitUiModel { model -> model == loadedUiModel }

      presenter.dispatchAction(action = NoteListAction.NoteDelete(uuid = "uuid-1"))

      awaitUiModel { model ->
        model == loadedUiModel.copy(noteEntities = persistentListOf(notes[1].toUiModel()))
      }
      assertEquals(listOf(notes[0]), noteListRepository.markedAsDeleted)
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `search adds the matching notes and keeps the list`() = testScope.runTest {
    uiModels.test {
      awaitUiModel { model -> model == loadedUiModel }

      presenter.dispatchAction(action = NoteListAction.Search(query = "title 2"))

      awaitUiModel { model ->
        model ==
          loadedUiModel.copy(
            searchQuery = "title 2",
            searchResults =
              NoteSearchResultsUiModel(
                query = "title 2",
                notes = persistentListOf(notes[1].toUiModel()),
              ),
          )
      }

      presenter.dispatchAction(action = NoteListAction.Search(query = ""))

      awaitUiModel { model -> model == loadedUiModel }
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `continues the search it is restored with`() = testScope.runTest {
    val restored = loadedUiModel.copy(searchQuery = "title 2")

    moleculeFlow(mode = RecompositionMode.Immediate) { presenter.uiModel(initial = restored) }
      .test {
        awaitUiModel { model ->
          model.searchResults?.notes == persistentListOf(notes[1].toUiModel())
        }
        cancelAndIgnoreRemainingEvents()
      }
  }

  @Test
  fun `deleting a search result removes it from the results`() = testScope.runTest {
    uiModels.test {
      awaitUiModel { model -> model == loadedUiModel }
      presenter.dispatchAction(action = NoteListAction.Search(query = "title"))
      awaitUiModel { model -> model.searchResults?.notes?.size == 2 }

      presenter.dispatchAction(action = NoteListAction.NoteDelete(uuid = "uuid-1"))

      awaitUiModel { model ->
        model.searchResults?.notes == persistentListOf(notes[1].toUiModel())
      }
      cancelAndIgnoreRemainingEvents()
    }
  }

  /**
   * The presenter combines both state machines on [Dispatchers.Default], so intermediate ui models
   * can be skipped or repeated. Waits for the first one matching [predicate].
   */
  private suspend fun ReceiveTurbine<NoteListUiModel>.awaitUiModel(
    predicate: (NoteListUiModel) -> Boolean
  ): NoteListUiModel {
    while (true) {
      val model = awaitItem()
      if (predicate(model)) return model
    }
  }

  private fun NoteEntity.toUiModel() =
    NoteEntityUiModel(
      id = id,
      title = title,
      content = content,
      createdAt = createdAt,
      lastEditedAt = lastEditedAt,
      uuid = uuid,
      synced = synced,
      markAsDeleted = markAsDeleted,
    )
}

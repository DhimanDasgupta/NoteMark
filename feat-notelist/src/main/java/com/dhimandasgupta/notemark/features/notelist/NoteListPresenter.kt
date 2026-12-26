package com.dhimandasgupta.notemark.features.notelist

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dhimandasgupta.notemark.common.android.ConnectionState
import com.dhimandasgupta.notemark.common.extensions.kotlinx.ImmutableListSerializer
import com.dhimandasgupta.notemark.common.state.AppAction
import com.dhimandasgupta.notemark.common.state.impl.AppEvent
import com.dhimandasgupta.notemark.common.state.impl.AppStateStore
import com.dhimandasgupta.notemark.common.state.impl.LoggedIn
import com.dhimandasgupta.notemark.database.NoteEntity
import dev.zacsweers.metro.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.cancellable
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

private object NoteEntityUiModelImmutableListSerializer :
  ImmutableListSerializer<NoteEntityUiModel>(elementSerializer = NoteEntityUiModel.serializer())

@Serializable
@Immutable
data class NoteListUiModel(
  val userName: String? = null,
  val loading: Boolean = true,
  val refreshing: Boolean = false,
  @Serializable(with = NoteEntityUiModelImmutableListSerializer::class)
  val noteEntities: ImmutableList<NoteEntityUiModel>,
  val noteLongClickedUuid: String = "",
  val showSyncProgress: Boolean = false,
  val isConnected: Boolean = false,
  // Events are only meaningful to the running state machine, so they are not saved with the model
  @Transient val appEvent: AppEvent? = null,
  // Saved, so coming back to an open search continues it
  val searchQuery: String = "",
  // Null until the current search has results. Searched again rather than saved, as it can be large
  @Transient val searchResults: NoteSearchResultsUiModel? = null,
) {
  companion object {
    val defaultOrEmpty = defaultNoteListUiModel
  }
}

@Immutable
data class NoteSearchResultsUiModel(
  val query: String,
  val notes: ImmutableList<NoteEntityUiModel>,
)

@Serializable
@Immutable
data class NoteEntityUiModel(
  val id: Long,
  val title: String,
  val content: String,
  val createdAt: String,
  val lastEditedAt: String,
  val uuid: String,
  val synced: Boolean,
  val markAsDeleted: Boolean,
)

private val defaultNoteListUiModel = NoteListUiModel(noteEntities = persistentListOf())

@Inject
@Stable
class NoteListPresenter(
  private val appStateStore: AppStateStore,
  private val noteListStateMachineFactory: NoteListStateMachineFactory,
) {
  private val appActions = MutableSharedFlow<AppAction>(extraBufferCapacity = 10)
  private val actions = MutableSharedFlow<NoteListAction>(extraBufferCapacity = 10)

  /**
   * Starts with [initial], keeps its notes on screen until the first notes are loaded and continues
   * its search.
   */
  @Composable
  fun uiModel(initial: NoteListUiModel = NoteListUiModel.defaultOrEmpty): NoteListUiModel {
    var noteListUiModel by remember { mutableStateOf(value = initial) }

    // Receives the State from the StateMachine
    LaunchedEffect(key1 = Unit) {
      val noteListStateMachine = noteListStateMachineFactory.launchIn(this)

      launch {
        combine(
            flow = appStateStore.state.filterIsInstance<LoggedIn>(),
            flow2 = noteListStateMachine.state,
          ) { appState, noteListState ->
            mapToNoteListUiModel(
              loggedIn = appState,
              noteListState = noteListState,
            )
          }
          .cancellable()
          .catch { throwable ->
            if (throwable is CancellationException) throw throwable
            // else can be something like page level error etc.
          }
          .flowOn(context = Dispatchers.Default)
          .collectLatest { mappedNoteListUiModel ->
            noteListUiModel =
              if (mappedNoteListUiModel.loading && mappedNoteListUiModel.noteEntities.isEmpty()) {
                mappedNoteListUiModel.copy(
                  loading = noteListUiModel.loading,
                  noteEntities = noteListUiModel.noteEntities,
                )
              } else {
                mappedNoteListUiModel
              }
          }
      }

      launch {
        if (initial.searchQuery.isNotEmpty()) {
          noteListStateMachine.dispatch(NoteListAction.Search(query = initial.searchQuery))
        }
      }

      launch {
        appActions.collect { appAction ->
          appStateStore.dispatch(action = appAction)
        }
      }

      launch {
        actions.collect { noteListAction ->
          noteListStateMachine.dispatch(noteListAction)
        }
      }
    }

    return noteListUiModel
  }

  fun dispatchAction(action: NoteListAction) {
    actions.tryEmit(value = action)
  }

  fun dispatchAppAction(action: AppAction) {
    appActions.tryEmit(value = action)
  }
}

private fun mapToNoteListUiModel(
  loggedIn: LoggedIn,
  noteListState: NoteListState,
) =
  NoteListUiModel(
    userName = loggedIn.user.userName,
    loading = noteListState.loading,
    refreshing = noteListState.refreshing,
    noteEntities =
      when (noteListState) {
        is NoteListState.NoteListStateWithNoNotes -> persistentListOf()
        is NoteListState.NoteListStateWithNotes -> noteListState.notes.toNoteEntityUiModels()
        is NoteListState.NoteListStateWithSearch -> noteListState.notes.toNoteEntityUiModels()
      },
    // A logout goes first, so it is not held back by network snackbars that are still pending
    appEvent =
      loggedIn.appEvents.firstOrNull { appEvent -> appEvent is AppEvent.Logout }
        ?: loggedIn.appEvents.firstOrNull { appEvent ->
          appEvent is AppEvent.NetworkAvailable || appEvent is AppEvent.NetworkUnAvailable
        },
    noteLongClickedUuid =
      if (noteListState is NoteListState.NoteListStateWithNotes) {
        noteListState.longClickedNoteUuid
      } else {
        ""
      },
    showSyncProgress = loggedIn.sync?.syncing ?: false,
    isConnected = loggedIn.connectionState == ConnectionState.Available,
    searchQuery =
      if (noteListState is NoteListState.NoteListStateWithSearch) {
        noteListState.query
      } else {
        ""
      },
    searchResults =
      if (noteListState is NoteListState.NoteListStateWithSearch) {
        noteListState.results?.let { results ->
          NoteSearchResultsUiModel(
            query = results.query,
            notes = results.notes.toNoteEntityUiModels(),
          )
        }
      } else {
        null
      },
  )

private fun List<NoteEntity>.toNoteEntityUiModels(): ImmutableList<NoteEntityUiModel> =
  map { note ->
      NoteEntityUiModel(
        id = note.id,
        title = note.title,
        content = note.content,
        createdAt = note.createdAt,
        lastEditedAt = note.lastEditedAt,
        uuid = note.uuid,
        synced = note.synced,
        markAsDeleted = note.markAsDeleted,
      )
    }
    .toPersistentList()

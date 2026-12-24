package com.dhimandasgupta.notemark.features.notelist

import androidx.compose.runtime.Immutable
import com.dhimandasgupta.notemark.data.repository.NoteMarkRepository
import com.dhimandasgupta.notemark.data.repository.NoteRefreshRepository
import com.dhimandasgupta.notemark.data.repository.UserRepository
import com.dhimandasgupta.notemark.database.NoteEntity
import com.dhimandasgupta.notemark.features.notelist.NoteListState.NoteListStateWithNoNotes
import com.dhimandasgupta.notemark.features.notelist.NoteListState.NoteListStateWithNotes
import com.freeletics.flowredux2.FlowReduxStateMachineFactory as StateMachineFactory
import com.freeletics.flowredux2.initializeWith
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged

@Immutable
sealed interface NoteListState {
  val userName: String?
  val loading: Boolean

  /** A refresh the user asked for (pull to refresh) is running. */
  val refreshing: Boolean

  data class NoteListStateWithNoNotes(
    override val userName: String? = null,
    override val loading: Boolean = true,
    override val refreshing: Boolean = false,
  ) : NoteListState

  data class NoteListStateWithNotes(
    override val userName: String?,
    override val loading: Boolean = true,
    val notes: List<NoteEntity>,
    val longClickedNoteUuid: String = "",
    override val refreshing: Boolean = false,
  ) : NoteListState
}

private fun NoteListState.withRefreshing(refreshing: Boolean): NoteListState =
  when (this) {
    is NoteListStateWithNoNotes -> copy(refreshing = refreshing)
    is NoteListStateWithNotes -> copy(refreshing = refreshing)
  }

sealed interface NoteListAction {
  data object LoadNextNotes : NoteListAction

  data class NoteDelete(val uuid: String) : NoteListAction

  /** Pull to refresh: fetch the server's notes now. */
  data object Refresh : NoteListAction
}

@OptIn(ExperimentalCoroutinesApi::class)
@Inject
class NoteListStateMachineFactory(
  private val userRepository: UserRepository,
  private val noteMarkRepository: NoteMarkRepository,
  private val noteRefreshRepository: NoteRefreshRepository,
  private val pagedNotes: PagedNotes,
) : StateMachineFactory<NoteListState, NoteListAction>() {
  init {
    spec {
      initializeWith { defaultNoteListState }

      // Covers both states, so moving between them neither repeats the refresh on entering nor
      // cancels a running one.
      inState<NoteListState> {
        // A quiet refresh per visit; whatever it writes reaches the list through Paging.
        onEnterEffect { noteRefreshRepository.refreshNotes() }
        on<NoteListAction.Refresh> { _ ->
          if (snapshot.refreshing) noChange() else override { withRefreshing(refreshing = true) }
        }
        condition({ state -> state.refreshing }) {
          onEnter {
            noteRefreshRepository.refreshNotes()
            // Applies to whichever of the two states the notes moved the machine to meanwhile.
            override { withRefreshing(refreshing = false) }
          }
        }
      }

      inState<NoteListStateWithNoNotes> {
        collectWhileInState(flow = pagedNotes.snapshots) { notes ->
          if (notes.isEmpty()) {
            mutate { copy(loading = false) }
          } else {
            override {
              NoteListStateWithNotes(
                userName = userName,
                loading = false,
                notes = notes,
                refreshing = refreshing,
              )
            }
          }
        }
        collectWhileInState(flow = userRepository.getUser().distinctUntilChanged()) { user ->
          mutate {
            copy(userName = user?.userName ?: "")
          }
        }
      }

      inState<NoteListStateWithNotes> {
        collectWhileInState(flow = pagedNotes.snapshots) { notes ->
          if (notes.isNotEmpty()) {
            mutate {
              copy(
                loading = false,
                notes = notes,
              )
            }
          } else {
            override {
              NoteListStateWithNoNotes(
                userName = userName,
                loading = false,
                refreshing = refreshing,
              )
            }
          }
        }
        collectWhileInState(flow = userRepository.getUser().distinctUntilChanged()) { user ->
          mutate {
            copy(userName = user?.userName ?: "")
          }
        }
        on<NoteListAction.NoteDelete> { action ->
          noteMarkRepository.getNoteByUUID(uuid = action.uuid)?.let { noteEntity ->
            noteMarkRepository.markAsDeleted(noteEntity = noteEntity)
          }
          noChange()
        }
        on<NoteListAction.LoadNextNotes> { _ ->
          pagedNotes.loadMore()
          noChange()
        }
      }
    }
  }

  companion object Companion {
    val defaultNoteListState =
      NoteListStateWithNoNotes(
        userName = null,
        loading = true,
      )
  }
}

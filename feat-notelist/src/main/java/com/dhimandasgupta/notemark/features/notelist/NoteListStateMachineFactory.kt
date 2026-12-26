package com.dhimandasgupta.notemark.features.notelist

import androidx.compose.runtime.Immutable
import com.dhimandasgupta.notemark.data.repository.NoteMarkRepository
import com.dhimandasgupta.notemark.data.repository.NoteRefreshRepository
import com.dhimandasgupta.notemark.data.repository.UserRepository
import com.dhimandasgupta.notemark.database.NoteEntity
import com.dhimandasgupta.notemark.features.notelist.NoteListState.NoteListStateWithNoNotes
import com.dhimandasgupta.notemark.features.notelist.NoteListState.NoteListStateWithNotes
import com.dhimandasgupta.notemark.features.notelist.NoteListState.NoteListStateWithSearch
import com.freeletics.flowredux2.FlowReduxStateMachineFactory as StateMachineFactory
import com.freeletics.flowredux2.initializeWith
import dev.zacsweers.metro.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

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

  /** The user is searching. [notes] still follows the list, which is shown again afterwards. */
  data class NoteListStateWithSearch(
    override val userName: String?,
    override val loading: Boolean = true,
    val notes: List<NoteEntity>,
    /** What to search for: never blank, and without surrounding whitespace. */
    val query: String,
    /** Null until the first search is done. Results of the previous query stay until then. */
    val results: NoteSearchResults? = null,
    override val refreshing: Boolean = false,
  ) : NoteListState
}

/** The notes matching [query]. */
@Immutable data class NoteSearchResults(val query: String, val notes: List<NoteEntity>)

/** How long typing has to pause before results on screen are replaced. */
internal val SearchDebounce = 250.milliseconds

private fun NoteListState.withRefreshing(refreshing: Boolean): NoteListState =
  when (this) {
    is NoteListStateWithNoNotes -> copy(refreshing = refreshing)
    is NoteListStateWithNotes -> copy(refreshing = refreshing)
    is NoteListStateWithSearch -> copy(refreshing = refreshing)
  }

/** Starts a search, changes its [query], or goes back to the list when it is empty. */
private fun NoteListState.withSearch(query: String): NoteListState =
  when (this) {
    is NoteListStateWithNoNotes ->
      if (query.isEmpty()) {
        this
      } else {
        NoteListStateWithSearch(
          userName = userName,
          loading = loading,
          notes = emptyList(),
          query = query,
          refreshing = refreshing,
        )
      }
    is NoteListStateWithNotes ->
      if (query.isEmpty()) {
        this
      } else {
        NoteListStateWithSearch(
          userName = userName,
          loading = loading,
          notes = notes,
          query = query,
          refreshing = refreshing,
        )
      }
    is NoteListStateWithSearch ->
      when {
        query.isNotEmpty() -> copy(query = query)
        notes.isEmpty() ->
          NoteListStateWithNoNotes(
            userName = userName,
            loading = loading,
            refreshing = refreshing,
          )
        else ->
          NoteListStateWithNotes(
            userName = userName,
            loading = loading,
            notes = notes,
            refreshing = refreshing,
          )
      }
  }

sealed interface NoteListAction {
  data object LoadNextNotes : NoteListAction

  data class NoteDelete(val uuid: String) : NoteListAction

  /** Pull to refresh: fetch the server's notes now. */
  data object Refresh : NoteListAction

  /** Searches the notes for [query]. A blank one ends the search. */
  data class Search(val query: String) : NoteListAction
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

      // Covers all states, so moving between them neither repeats the refresh on entering, nor
      // cancels a running one, nor loses a search started at that moment.
      inState<NoteListState> {
        // A quiet refresh per visit; whatever it writes reaches the list through Paging.
        onEnterEffect { noteRefreshRepository.refreshNotes() }
        on<NoteListAction.Refresh> { _ ->
          if (snapshot.refreshing) noChange() else override { withRefreshing(refreshing = true) }
        }
        on<NoteListAction.Search> { action ->
          override { withSearch(query = action.query.trim()) }
        }
        condition({ state -> state.refreshing }) {
          onEnter {
            noteRefreshRepository.refreshNotes()
            // Applies to whichever state the notes or a search moved the machine to meanwhile.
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

      inState<NoteListStateWithSearch> {
        // The list is shown again after the search, so its notes are kept up to date.
        collectWhileInState(flow = pagedNotes.snapshots) { notes ->
          mutate {
            copy(
              loading = false,
              notes = notes,
            )
          }
        }
        collectWhileInState(flow = userRepository.getUser().distinctUntilChanged()) { user ->
          mutate {
            copy(userName = user?.userName ?: "")
          }
        }
        // A new query cancels the search for the previous one.
        untilIdentityChanges({ state -> state.query }) {
          collectWhileInState(flowBuilder = { state -> searchResults(state = state) }) { results ->
            mutate { copy(results = results) }
          }
        }
        on<NoteListAction.NoteDelete> { action ->
          noteMarkRepository.getNoteByUUID(uuid = action.uuid)?.let { noteEntity ->
            noteMarkRepository.markAsDeleted(noteEntity = noteEntity)
          }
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

  /** The first search runs right away, as there is nothing to show until it is done. */
  private fun searchResults(state: NoteListStateWithSearch): Flow<NoteSearchResults> = flow {
    if (state.results != null) delay(duration = SearchDebounce)
    emitAll(
      flow =
        noteMarkRepository.searchNotes(query = state.query).map { notes ->
          NoteSearchResults(query = state.query, notes = notes)
        }
    )
  }
}

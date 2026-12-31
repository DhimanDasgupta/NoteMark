package com.dhimandasgupta.notemark.features.notelist

import androidx.paging.PagingDataEvent
import androidx.paging.PagingDataPresenter
import com.dhimandasgupta.notemark.core.di.AppBackgroundScope
import com.dhimandasgupta.notemark.data.repository.NoteMarkRepository
import com.dhimandasgupta.notemark.data.repository.UserRepository
import com.dhimandasgupta.notemark.database.NoteEntity
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Presents the repository's `Flow<PagingData<NoteEntity>>` as plain lists, so the note list state
 * machine can keep a `List<NoteEntity>` in [NoteListState.NoteListStateWithNotes] instead of
 * handing a `PagingData` to the UI.
 *
 * Paging fetches the next page only when something reads an item near the end of what is already
 * loaded — a RecyclerView adapter or `LazyPagingItems` does that as the user scrolls. Nothing reads
 * items that way here, so [loadMore] is what advances the window; without it the pager would settle
 * after its initial load and never append.
 *
 * The notes are kept between visits to the list, until the user is logged out.
 */
@Inject
@SingleIn(AppScope::class)
class PagedNotes(
  private val noteMarkRepository: NoteMarkRepository,
  userRepository: UserRepository,
  @AppBackgroundScope scope: CoroutineScope,
) {
  @Volatile private var presenter = NoteSnapshotPresenter()

  init {
    // Every kind of logout clears the stored user. The presenter is replaced rather than emptied,
    // so
    // a list that is still on its way out cannot fill it with the old notes again.
    scope.launch {
      userRepository
        .getUser()
        .map { user -> user == null }
        .distinctUntilChanged()
        .filter { loggedOut -> loggedOut }
        .collect { presenter = NoteSnapshotPresenter() }
    }
  }

  /**
   * Every note paged in so far, re-emitted as pages load. A refresh is only emitted once it has
   * loaded as many notes as before, or all there are, so the list does not shrink under the user's
   * scroll position. Cold: collecting it starts the pager, and the pager stops with the collector.
   */
  val snapshots: Flow<List<NoteEntity>> = channelFlow {
    val presenter = presenter
    launch {
      presenter.snapshots.filterNotNull().collect { snapshot -> send(element = snapshot) }
    }
    noteMarkRepository.getPagedNotes().collectLatest { pagingData ->
      presenter.collectFrom(pagingData = pagingData)
    }
  }

  /** Asks Paging for the next page. Safe to call when everything is already loaded. */
  suspend fun loadMore() = presenter.loadMore()
}

private class NoteSnapshotPresenter :
  PagingDataPresenter<NoteEntity>(mainContext = Dispatchers.Main) {
  /** Null until the first page is loaded, which tells "not loaded yet" from "no notes". */
  val snapshots = MutableStateFlow<List<NoteEntity>?>(value = null)

  /** How many notes the screen has asked for. 0 means "whatever the initial load brings". */
  private var desiredCount = 0

  /** Size of the window when the last page was requested, so the same window is not asked twice. */
  private var requestedAtSize = -1

  override suspend fun presentPagingDataEvent(event: PagingDataEvent<NoteEntity>) {
    // A refresh rebuilds the window from the initial page, so a request made against the previous
    // window no longer counts against the new one.
    if (event is PagingDataEvent.Refresh) requestedAtSize = -1

    val snapshot = snapshot()
    val items = snapshot.items
    val shownCount = snapshots.value?.size ?: 0
    val catchingUp = items.size < shownCount && snapshot.placeholdersAfter > 0
    if (!catchingUp) snapshots.value = items

    // Every write to the notes table invalidates the paging source, and Paging then refreshes back
    // to the initial page alone. A scrolling list would re-read its visible items and pull the rest
    // back in on its own; nothing here does, so climb back to what had already been paged in.
    if (catchingUp || items.size < desiredCount) requestNextPage()
  }

  suspend fun loadMore() =
    withContext(context = Dispatchers.Main) {
      desiredCount = size + 1
      requestNextPage()
    }

  /**
   * Reads the last loaded note, which is what sends Paging the access hint that triggers an append.
   * The [requestedAtSize] guard keeps a window that cannot grow any further — the end of the table
   * — from being asked over and over.
   */
  private fun requestNextPage() {
    val loaded = size
    if (loaded == 0 || loaded == requestedAtSize) return
    requestedAtSize = loaded
    get(index = loaded - 1)
  }
}

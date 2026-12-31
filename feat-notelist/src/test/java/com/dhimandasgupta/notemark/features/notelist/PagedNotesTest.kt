package com.dhimandasgupta.notemark.features.notelist

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.dhimandasgupta.notemark.data.repository.NoteMarkRepository
import com.dhimandasgupta.notemark.database.NoteEntity
import com.dhimandasgupta.notemark.proto.User
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock

@OptIn(ExperimentalCoroutinesApi::class)
class PagedNotesTest {
  private val table = NotesTable(notes = notes(count = 50))
  private val user = User.newBuilder().setUserName("Some User name").build()
  private val userRepository = FakeUserRepository(user = user)
  private val scope = CoroutineScope(context = Dispatchers.Unconfined)
  private val pagedNotes by lazy {
    PagedNotes(noteMarkRepository = table, userRepository = userRepository, scope = scope)
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(StandardTestDispatcher())
  }

  @After
  fun tearDown() {
    scope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `starts with the initial pages`() = runTest {
    assertEquals(listOf(20), collectSizes())
  }

  @Test
  fun `an empty table emits an empty list`() = runTest {
    table.write(notes = emptyList())

    assertEquals(listOf(0), collectSizes())
  }

  @Test
  fun `collecting again never emits fewer notes than were loaded`() = runTest {
    loadEverything()

    assertEquals(setOf(50), collectSizes().toSet())
  }

  @Test
  fun `a write does not shrink the list while it reloads`() = runTest {
    loadEverything()

    val edited = notes(count = 50).map { note -> note.copy(title = "edited") }
    val emitted = collect { table.write(notes = edited) }

    assertEquals(setOf(50), emitted.map { notes -> notes.size }.toSet())
    assertEquals(edited, emitted.last())
  }

  @Test
  fun `deleted notes leave the list`() = runTest {
    loadEverything()

    val remaining = notes(count = 50).drop(n = 1)
    assertEquals(remaining, collect { table.write(notes = remaining) }.last())
    assertEquals(emptyList<NoteEntity>(), collect { table.write(notes = emptyList()) }.last())
  }

  @Test
  fun `added notes reach the list`() = runTest {
    loadEverything()

    val more = notes(count = 75)
    assertEquals(more, collect { table.write(notes = more) }.last())
    // The list now holds more notes than were asked for; a reload still has to catch up.
    val edited = more.map { note -> note.copy(title = "edited") }
    assertEquals(edited, collect { table.write(notes = edited) }.last())
  }

  @Test
  fun `a logout forgets the loaded notes`() = runTest {
    loadEverything()

    userRepository.reset()
    val nextUsersNotes = listOf(noteEntity(id = 100))
    table.write(notes = nextUsersNotes)
    userRepository.saveUser(user = user)

    assertEquals(listOf(nextUsersNotes), collect {})
  }

  @Test
  fun `a list still open during a logout does not bring its notes back`() = runTest {
    val nextUsersNotes = listOf(noteEntity(id = 100))
    collect {
      userRepository.reset()
      table.write(notes = notes(count = 30))
    }
    table.write(notes = nextUsersNotes)

    assertEquals(listOf(nextUsersNotes), collect {})
  }

  @Test
  fun `new tokens for the user keep the loaded notes`() = runTest {
    loadEverything()

    userRepository.saveUser(user = user.toBuilder().setAccessToken("new").build())

    assertEquals(setOf(50), collectSizes().toSet())
  }

  private suspend fun TestScope.loadEverything() {
    val loaded = collect { repeat(times = 5) { loadMoreAndWait() } }
    assertEquals(50, loaded.last().size)
  }

  private suspend fun TestScope.loadMoreAndWait() {
    pagedNotes.loadMore()
    advanceUntilIdle()
  }

  private suspend fun TestScope.collectSizes() = collect {}.map { notes -> notes.size }

  /** Everything emitted by one visit to the screen, during which [action] runs. */
  private suspend fun TestScope.collect(action: suspend () -> Unit): List<List<NoteEntity>> {
    val emitted = mutableListOf<List<NoteEntity>>()
    val job = launch { pagedNotes.snapshots.collect { notes -> emitted += notes } }
    advanceUntilIdle()
    action()
    advanceUntilIdle()
    job.cancel()
    advanceUntilIdle()
    return emitted
  }
}

private fun notes(count: Int) = List(size = count) { index -> noteEntity(id = index + 1L) }

/** Pages through [notes] the way the database does: placeholders on, invalidated by each write. */
private class NotesTable(private var notes: List<NoteEntity>) :
  NoteMarkRepository by mock<NoteMarkRepository>() {
  private var source: Source? = null

  fun write(notes: List<NoteEntity>) {
    this.notes = notes
    source?.invalidate()
  }

  override fun getPagedNotes(pageSize: Int): Flow<PagingData<NoteEntity>> =
    Pager(
        config =
          PagingConfig(
            pageSize = pageSize,
            enablePlaceholders = true,
            initialLoadSize = pageSize * 2,
          ),
        pagingSourceFactory = { Source(notes = notes).also { created -> source = created } },
      )
      .flow

  private class Source(private val notes: List<NoteEntity>) : PagingSource<Int, NoteEntity>() {
    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, NoteEntity> {
      val start = params.key ?: 0
      val end = minOf(start + params.loadSize, notes.size)
      return LoadResult.Page(
        data = notes.subList(start, end),
        prevKey = null,
        nextKey = end.takeIf { it < notes.size },
        itemsBefore = start,
        itemsAfter = notes.size - end,
      )
    }

    override fun getRefreshKey(state: PagingState<Int, NoteEntity>): Int? = null
  }
}

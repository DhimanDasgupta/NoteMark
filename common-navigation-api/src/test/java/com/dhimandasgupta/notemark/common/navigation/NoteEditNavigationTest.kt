package com.dhimandasgupta.notemark.common.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.Test

class NoteEditNavigationTest {
  private val backStack = NavBackStack<NavKey>(NoteListNavKey)

  private val openKey: NoteEditNavKey
    get() = backStack.filterIsInstance<NoteEditNavKey>().single()

  @Test
  fun `swiping to another note keeps the screen`() {
    backStack.openNoteEdit(uuid = "a")
    val opened = openKey

    backStack.noteEditShows(navKey = opened, uuid = "c")

    assertEquals("c", openKey.shownNoteId)
    assertEquals(opened.contentKey, openKey.contentKey)
  }

  @Test
  fun `opening the shown note keeps the screen`() {
    backStack.openNoteEdit(uuid = "a")
    backStack.noteEditShows(navKey = openKey, uuid = "c")
    val shown = openKey

    backStack.openNoteEdit(uuid = "c")

    assertEquals(listOf(NoteListNavKey, shown), backStack.toList())
  }

  @Test
  fun `opening the first note again after swiping away opens a new screen`() {
    backStack.openNoteEdit(uuid = "a")
    val opened = openKey
    backStack.noteEditShows(navKey = opened, uuid = "c")

    backStack.openNoteEdit(uuid = "a")

    assertEquals("a", openKey.shownNoteId)
    assertNotEquals(opened.contentKey, openKey.contentKey)
  }

  @Test
  fun `opening a note without swiping locks it, and opening another unlocks`() {
    backStack.openNoteEdit(uuid = "a", swipeEnabled = false)
    assertEquals(false, openKey.swipeEnabled)

    backStack.openNoteEdit(uuid = "b")
    assertEquals(true, openKey.swipeEnabled)
  }

  @Test
  fun `opening the shown note without swiping locks it and keeps the screen`() {
    backStack.openNoteEdit(uuid = "a")
    backStack.noteEditShows(navKey = openKey, uuid = "c")
    val shown = openKey

    backStack.openNoteEdit(uuid = "c", swipeEnabled = false)

    assertEquals(shown.copy(swipeEnabled = false), openKey)
    assertEquals(shown.contentKey, openKey.contentKey)
  }

  @Test
  fun `a closed screen does not come back when it reports its note`() {
    backStack.openNoteEdit(uuid = "a")
    val closed = openKey
    backStack.clearNoteEditNavKeys()

    backStack.noteEditShows(navKey = closed, uuid = "c")

    assertEquals(listOf<NavKey>(NoteListNavKey), backStack.toList())
  }
}

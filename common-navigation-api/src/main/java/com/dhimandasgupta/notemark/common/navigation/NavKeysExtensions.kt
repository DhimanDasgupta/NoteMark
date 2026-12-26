package com.dhimandasgupta.notemark.common.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey

private fun NavBackStack<NavKey>.clearPreLoginKeys(): Boolean = removeAll { navKey ->
  navKey is PreLoginNavKey
}

private fun NavBackStack<NavKey>.clearPostLoginNavKeys(): Boolean = removeAll { navKey ->
  navKey is PostLoginNavKey
}

fun NavBackStack<NavKey>.clearNoteEditNavKeys(): Boolean = removeAll { navKey ->
  navKey is NoteEditNavKey
}

/**
 * Opens the note [uuid], replacing the open one. The screen is kept if it already shows [uuid].
 * Without [swipeEnabled] the user can't swipe from it to other notes.
 */
fun NavBackStack<NavKey>.openNoteEdit(uuid: String, swipeEnabled: Boolean = true) {
  val current = filterIsInstance<NoteEditNavKey>().lastOrNull()
  clearNoteEditNavKeys()
  add(
    when {
      current == null -> NoteEditNavKey(noteId = uuid, swipeEnabled = swipeEnabled)
      current.shownNoteId == uuid -> current.copy(swipeEnabled = swipeEnabled)
      else ->
        NoteEditNavKey(
          noteId = uuid,
          openId = current.openId + 1,
          swipeEnabled = swipeEnabled,
        )
    }
  )
}

/** Records that the edit note screen opened as [navKey] now shows the note [uuid]. */
fun NavBackStack<NavKey>.noteEditShows(navKey: NoteEditNavKey, uuid: String) {
  val index = indexOfLast { key ->
    key is NoteEditNavKey && key.contentKey == navKey.contentKey
  }
  if (index == -1) return
  val current = this[index] as NoteEditNavKey
  if (current.shownNoteId != uuid) this[index] = current.copy(shownNoteId = uuid)
}

fun NavBackStack<NavKey>.isSettingsOpen(): Boolean = last() == SettingsNavKey

fun NavBackStack<NavKey>.removeSettingsKey(): Boolean = removeIf { navKey ->
  navKey == SettingsNavKey
}

/** Replaces the pre-login screens with the note list once the user is logged in. */
fun NavBackStack<NavKey>.goToNoteListAfterLogin() {
  clearPreLoginKeys()
  add(NoteListNavKey)
}

/**
 * Replaces the logged-in screens with the launcher after a logout. The note list and settings can
 * both handle the same logout, so only the first one to clear the logged-in screens adds the
 * launcher.
 */
fun NavBackStack<NavKey>.resetToLauncherAfterLogout() {
  if (clearPostLoginNavKeys()) {
    add(LauncherNavKey)
  }
}

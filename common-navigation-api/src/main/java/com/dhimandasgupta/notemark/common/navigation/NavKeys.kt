package com.dhimandasgupta.notemark.common.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

interface PreLoginNavKey : NavKey

interface PostLoginNavKey : NavKey

@Serializable data object LauncherNavKey : PreLoginNavKey

@Serializable data object LoginNavKey : PreLoginNavKey

@Serializable data object RegistrationNavKey : PreLoginNavKey

@Serializable data object NoteListNavKey : PostLoginNavKey

@Serializable data object NoteCreateNavKey : PostLoginNavKey

/**
 * The edit note screen, opened on [noteId].
 *
 * The user can swipe to other notes there; [shownNoteId] follows along. It is left out of
 * [contentKey], so following it does not rebuild the screen. [openId] tells apart opening the same
 * note again after swiping away from it. [swipeEnabled] is false for a note opened from the search,
 * which stays on that note.
 */
@Serializable
data class NoteEditNavKey(
  val noteId: String,
  val shownNoteId: String = noteId,
  val openId: Int = 0,
  val swipeEnabled: Boolean = true,
) : PostLoginNavKey {
  val contentKey: String
    get() = "NoteEditNavKey:$noteId:$openId"
}

@Serializable data object SettingsNavKey : PostLoginNavKey

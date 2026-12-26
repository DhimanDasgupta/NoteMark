package com.dhimandasgupta.notemark.features.editnote

import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.runtime.retain.retain
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.dhimandasgupta.notemark.common.navigation.EntryInstaller
import com.dhimandasgupta.notemark.common.navigation.NoteEditNavKey
import com.dhimandasgupta.notemark.common.navigation.clearNoteEditNavKeys
import com.dhimandasgupta.notemark.common.navigation.noteEditShows
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject

@ContributesIntoSet(AppScope::class)
@Inject
class EditNoteEntryInstaller(private val editNotePresenterFactory: EditNotePresenter.Factory) :
  EntryInstaller {
  @OptIn(ExperimentalMaterial3AdaptiveApi::class)
  override fun EntryProviderScope<NavKey>.install(backStack: NavBackStack<NavKey>) {
    entry<NoteEditNavKey>(
      clazzContentKey = { noteEditNavKey -> noteEditNavKey.contentKey },
      metadata = ListDetailSceneStrategy.detailPane(),
    ) { noteEditNavKey ->
      // Created once per opened screen; the presenter follows the shown note from there.
      val presenter: EditNotePresenter = retain {
        editNotePresenterFactory.create(noteEditNavKey.shownNoteId)
      }

      EditNoteEntry(
        editNotePresenter = presenter,
        swipeEnabled = noteEditNavKey.swipeEnabled,
        onNoteShown = { uuid -> backStack.noteEditShows(navKey = noteEditNavKey, uuid = uuid) },
        navigateUp = { backStack.clearNoteEditNavKeys() },
      )
    }
  }
}

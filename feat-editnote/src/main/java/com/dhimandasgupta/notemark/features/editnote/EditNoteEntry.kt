package com.dhimandasgupta.notemark.features.editnote

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.style.Style
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import app.cash.molecule.RecompositionMode
import app.cash.molecule.launchMolecule
import com.dhimandasgupta.notemark.common.android.lockToLandscape
import com.dhimandasgupta.notemark.common.android.setDarkStatusBarIcons
import com.dhimandasgupta.notemark.common.android.turnOffImmersiveMode
import com.dhimandasgupta.notemark.common.android.turnOnImmersiveMode
import com.dhimandasgupta.notemark.common.android.unlockOrientation
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun EditNoteEntry(
  modifier: Modifier = Modifier,
  style: Style = Style,
  editNotePresenter: EditNotePresenter,
  swipeEnabled: Boolean,
  onNoteShown: (String) -> Unit,
  navigateUp: () -> Unit,
) {
  val activity = LocalActivity.current ?: return
  SideEffect { activity.setDarkStatusBarIcons(true) }

  var editNoteUiModel by rememberSerializable {
    mutableStateOf(value = EditNoteUiModel.defaultOrEmpty)
  }
  val notePages by
    remember(key1 = editNotePresenter) { editNotePresenter.notePages }
      .collectAsState(initial = persistentListOf())
  val editNoteAction by rememberUpdatedState(newValue = editNotePresenter::dispatchAction)

  LaunchedEffect(key1 = Unit) {
    launchMolecule(mode = RecompositionMode.Immediate) {
        editNotePresenter.uiModel()
      }
      .collectLatest { model ->
        editNoteUiModel = model
      }
  }

  LaunchedEffect(key1 = Unit) {
    snapshotFlow { editNoteUiModel.isReaderMode }
      .collect { isReaderMode ->
        when (isReaderMode) {
          true -> {
            activity.turnOnImmersiveMode()
            activity.lockToLandscape()
          }

          false -> {
            activity.turnOffImmersiveMode()
            activity.unlockOrientation()
          }
        }
      }
  }

  // UI data, actions, navigation and events passing to UI
  EditNotePane(
    modifier = modifier,
    style = style,
    editNoteUiModel = { editNoteUiModel },
    notePages = notePages,
    swipeEnabled = swipeEnabled,
    editNoteAction = { action -> editNoteAction(action) },
    onNoteShown = onNoteShown,
    onCloseClicked = { navigateUp() },
  )
}

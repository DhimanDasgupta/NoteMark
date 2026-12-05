package com.dhimandasgupta.notemark.features.notelist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.style.Style
import androidx.compose.foundation.style.styleable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.dhimandasgupta.notemark.ui.designsystem.NoteMarkTheme
import com.dhimandasgupta.notemark.ui.designsystem.compose.DeviceLayoutType
import com.dhimandasgupta.notemark.ui.designsystem.compose.WindowSizePreviews
import com.dhimandasgupta.notemark.ui.designsystem.compose.getDeviceLayoutType
import com.dhimandasgupta.notemark.ui.designsystem.compose.lifecycleAwareDebouncedClickable

@Composable
fun NoteDeletePane(
  modifier: Modifier = Modifier,
  style: Style = Style,
  noteId: String,
  onDelete: (String) -> Unit = {},
  onDismiss: () -> Unit = {},
) {
  when (getDeviceLayoutType()) {
    DeviceLayoutType.TABLET_LAYOUT,
    DeviceLayoutType.PHONE_LANDSCAPE ->
      NoteDeleteBottomSheet(
        modifier = modifier,
        style = style,
        noteId = noteId,
        onDelete = onDelete,
        onDismiss = onDismiss,
      )
    DeviceLayoutType.PHONE_PORTRAIT ->
      NoteDeleteCenteredDialog(
        modifier = modifier,
        style = style,
        noteId = noteId,
        onDelete = onDelete,
        onDismiss = onDismiss,
      )
  }
}

@Composable
private fun NoteDeleteCenteredDialog(
  modifier: Modifier,
  style: Style,
  noteId: String,
  onDelete: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  Dialog(
    onDismissRequest = { onDismiss() },
    properties =
      DialogProperties(
        usePlatformDefaultWidth = true,
        securePolicy = SecureFlagPolicy.SecureOn,
      ),
  ) {
    NoteDeleteContent(
      modifier =
        modifier
          .padding(all = 16.dp)
          .wrapContentSize()
          .styleable(null, NoteMarkTheme.styles.dialogStyle, style),
      onKeepEditing = { onDismiss() },
      onDiscard = { onDelete(noteId) },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteDeleteBottomSheet(
  modifier: Modifier,
  style: Style,
  noteId: String,
  onDelete: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
  var pendingAction by remember { mutableStateOf<(() -> Unit)?>(value = null) }

  LaunchedEffect(key1 = pendingAction) {
    val action = pendingAction ?: return@LaunchedEffect
    sheetState.hide()
    action()
  }

  ModalBottomSheet(
    onDismissRequest = { onDismiss() },
    sheetState = sheetState,
    containerColor = colorScheme.surface,
    tonalElevation = 6.dp,
    properties = ModalBottomSheetProperties(securePolicy = SecureFlagPolicy.SecureOn),
  ) {
    NoteDeleteContent(
      modifier =
        modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp).styleable(null, style),
      onKeepEditing = { pendingAction = { onDismiss() } },
      onDiscard = { pendingAction = { onDelete(noteId) } },
    )
  }
}

@Composable
private fun NoteDeleteContent(
  modifier: Modifier,
  onKeepEditing: () -> Unit,
  onDiscard: () -> Unit,
) {
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Text(
      modifier = Modifier.fillMaxWidth(),
      text = "Are you sure you want to delete this note?",
      textAlign = TextAlign.Start,
      style = typography.titleMedium,
      color = colorScheme.onSurface,
    )

    Spacer(modifier = Modifier.height(height = 16.dp))

    Text(
      modifier = Modifier.fillMaxWidth(),
      text = "Click Discard to delete your note, else click Cancel to keep editing.",
      textAlign = TextAlign.Start,
      style = typography.bodyLarge,
      color = colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(height = 32.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.End,
    ) {
      Text(
        text = "Keep Editing",
        style = typography.bodyMedium,
        color = colorScheme.primary,
        modifier = Modifier.lifecycleAwareDebouncedClickable { onKeepEditing() },
      )

      Spacer(modifier = Modifier.width(width = 32.dp))

      Text(
        text = "Discard",
        style = typography.bodyMedium,
        color = colorScheme.error,
        modifier = Modifier.lifecycleAwareDebouncedClickable { onDiscard() },
      )
    }
  }
}

@WindowSizePreviews
@Composable
private fun NoteDeletePanePreview() {
  NoteMarkTheme {
    NoteDeletePane(noteId = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d")
  }
}

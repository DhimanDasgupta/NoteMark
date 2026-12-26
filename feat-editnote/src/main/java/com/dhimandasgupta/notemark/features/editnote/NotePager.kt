package com.dhimandasgupta.notemark.features.editnote

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.dhimandasgupta.notemark.ui.designsystem.compose.NoteMarkDivider
import com.dhimandasgupta.notemark.ui.designsystem.compose.alignToSafeDrawing
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.filterNotNull

/**
 * Swipes through [notePages], starting at [openedNote]. Only for view mode: swiping just changes
 * what is displayed, and [onOpen] is what loads a note to edit or read it. Without [swipeEnabled]
 * it stays on the opened note.
 *
 * Every page scrolls as a whole: its toolbar is part of the content, like in the note list. The
 * note itself takes [contentWidthFraction] of the width.
 */
@Composable
internal fun NotePager(
  modifier: Modifier = Modifier,
  contentWidthFraction: Float,
  notePages: ImmutableList<NoteEntityUi>,
  swipeEnabled: Boolean,
  openedNote: () -> EditNoteUiModel,
  openedScroll: Int,
  onNoteShown: (uuid: String) -> Unit,
  onOpen: (uuid: String, mode: Mode, scroll: Int) -> Unit,
  onCloseClicked: () -> Unit,
) {
  val opened = openedNote()
  val currentNotePages by rememberUpdatedState(newValue = notePages)
  val currentOnNoteShown by rememberUpdatedState(newValue = onNoteShown)
  val pagerState =
    rememberPagerState(
      initialPage =
        notePages
          .indexOfFirst { note -> note.uuid == opened.noteEntity?.uuid }
          .coerceAtLeast(minimumValue = 0),
      pageCount = { currentNotePages.size },
    )

  LaunchedEffect(key1 = pagerState) {
    snapshotFlow { currentNotePages.getOrNull(index = pagerState.settledPage)?.uuid }
      .filterNotNull()
      .collect { uuid -> currentOnNoteShown(uuid) }
  }

  HorizontalPager(
    modifier = modifier,
    state = pagerState,
    pageSpacing = 16.dp,
    userScrollEnabled = swipeEnabled,
    // Stays on the same note when a sync adds, removes or reorders notes.
    key = { page -> notePages[page].uuid },
  ) { page ->
    val note = notePages[page]
    val isOpened = note.uuid == opened.noteEntity?.uuid

    NotePage(
      contentWidthFraction = contentWidthFraction,
      // The opened note may hold a draft that is not saved yet.
      title = if (isOpened) opened.title else note.title,
      content = if (isOpened) opened.content else note.content,
      createdAt = note.createdAt,
      lastEditedAt = note.lastEditedAt,
      initialScroll = if (isOpened) openedScroll else 0,
      onOpen = { mode, scroll -> onOpen(note.uuid, mode, scroll) },
      onCloseClicked = onCloseClicked,
    )
  }
}

/**
 * One note with its toolbar, scrolling as a whole. The note is laid out like the body used for
 * editing, where the toolbar stays fixed instead.
 */
@Composable
private fun NotePage(
  contentWidthFraction: Float,
  title: String,
  content: String,
  createdAt: String,
  lastEditedAt: String,
  initialScroll: Int,
  onOpen: (mode: Mode, scroll: Int) -> Unit,
  onCloseClicked: () -> Unit,
) {
  val scrollState = rememberScrollState(initial = initialScroll)
  var modeBarHeight by remember { mutableIntStateOf(value = 0) }
  val showModeBar by
    remember(key1 = scrollState) {
      derivedStateOf {
        !scrollState.isScrollInProgress && scrollState.value >= scrollState.maxValue * 0.8f
      }
    }
  val bottomInsets = WindowInsets.navigationBars.union(insets = WindowInsets.displayCutout)

  Box(modifier = Modifier.fillMaxSize()) {
    Column(
      modifier = Modifier.fillMaxSize().verticalScroll(state = scrollState),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Its own padding keeps it clear of the status bar and the display cutout.
      ViewNoteToolbar(onCloseClicked = onCloseClicked)

      Column(
        modifier = Modifier.fillMaxWidth(fraction = contentWidthFraction),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        ReadOnlyTextField(text = title, textStyle = typography.titleLarge)
        NoteMarkDivider()
        NoteDateTime(dateCreated = createdAt, lastEdited = lastEditedAt)
        NoteMarkDivider()
        ReadOnlyTextField(text = content, textStyle = typography.bodyLarge)
        // Room for the mode bar, so it does not cover the end of the note.
        Spacer(
          modifier = Modifier.height(height = with(LocalDensity.current) { modeBarHeight.toDp() })
        )
        NoteMarkDivider()
      }

      Spacer(modifier = Modifier.height(height = 16.dp))
      Spacer(modifier = Modifier.windowInsetsBottomHeight(insets = bottomInsets))
    }

    AnimatedVisibility(
      modifier =
        Modifier.align(alignment = Alignment.BottomCenter)
          .padding(bottom = bottomInsets.asPaddingValues().calculateBottomPadding() + 16.dp)
          .onSizeChanged { intSize -> modeBarHeight = intSize.height },
      visible = showModeBar,
      enter = fadeIn() + slideInVertically(initialOffsetY = { value -> value / 2 }),
      exit = fadeOut() + slideOutVertically(targetOffsetY = { value -> value / 2 }),
    ) {
      EditAndViewMode(
        onEditClicked = { onOpen(Mode.EditMode, scrollState.value) },
        onViewClicked = { onOpen(Mode.ReaderMode, scrollState.value) },
      )
    }
  }
}

/** A disabled text field rather than a text, to match the metrics of the editable one. */
@Composable
private fun ReadOnlyTextField(
  text: String,
  textStyle: TextStyle,
) {
  TextField(
    enabled = false,
    value = text,
    onValueChange = {},
    textStyle = textStyle,
    modifier = Modifier.fillMaxWidth().alignToSafeDrawing(),
    colors =
      OutlinedTextFieldDefaults.colors()
        .copy(
          disabledIndicatorColor = Color.Transparent,
          disabledTextColor = colorScheme.onSurface,
        ),
  )
}

package com.dhimandasgupta.notemark.features.editnote

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.style.Style
import androidx.compose.foundation.style.styleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.dhimandasgupta.notemark.common.compose.R as ComposeR
import com.dhimandasgupta.notemark.common.extensions.kotlin.convertIsoToRelativeTimeFormat
import com.dhimandasgupta.notemark.ui.designsystem.NoteMarkTheme
import com.dhimandasgupta.notemark.ui.designsystem.compose.DeviceLayoutType
import com.dhimandasgupta.notemark.ui.designsystem.compose.NoteMarkDivider
import com.dhimandasgupta.notemark.ui.designsystem.compose.SafeIconButton
import com.dhimandasgupta.notemark.ui.designsystem.compose.ThreeBouncingDots
import com.dhimandasgupta.notemark.ui.designsystem.compose.WindowSizePreviews
import com.dhimandasgupta.notemark.ui.designsystem.compose.alignToSafeDrawing
import com.dhimandasgupta.notemark.ui.designsystem.compose.getDeviceLayoutType
import com.dhimandasgupta.notemark.ui.designsystem.compose.lifecycleAwareDebouncedClickable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

@Composable
internal fun EditNotePane(
  modifier: Modifier = Modifier,
  style: Style = Style,
  editNoteUiModel: () -> EditNoteUiModel,
  notePages: ImmutableList<NoteEntityUi> = persistentListOf(),
  swipeEnabled: Boolean = true,
  editNoteAction: (EditNoteAction) -> Unit = {},
  onNoteShown: (String) -> Unit = {},
  onCloseClicked: () -> Unit = {},
) {
  val updatedEditNoteUiModel by rememberUpdatedState(newValue = editNoteUiModel)

  val keyboardController = LocalSoftwareKeyboardController.current
  val focusManager = LocalFocusManager.current

  val updatedOnCloseClicked by rememberUpdatedState(newValue = onCloseClicked)

  // The model is observed from effects and derived state rather than read in the body, so the
  // debounced title/content echo from the presenter does not recompose this pane on every edit.
  LaunchedEffect(key1 = Unit) {
    snapshotFlow { updatedEditNoteUiModel().saved }
      .filter { saved -> saved == true }
      .collect { _ ->
        focusManager.clearFocus()
        keyboardController?.hide()
        updatedOnCloseClicked()
      }
  }

  val editEnabled by remember { derivedStateOf { updatedEditNoteUiModel().editEnable } }
  val isViewMode by remember {
    derivedStateOf {
      !updatedEditNoteUiModel().editEnable && !updatedEditNoteUiModel().isReaderMode
    }
  }
  // Where the note was scrolled to when it was opened from the pager.
  var openedScroll by rememberSaveable { mutableIntStateOf(value = 0) }
  val showLoading by remember {
    derivedStateOf {
      updatedEditNoteUiModel().content.isEmpty() && updatedEditNoteUiModel().title.isEmpty()
    }
  }

  val bodyWidthFraction =
    when (getDeviceLayoutType()) {
      DeviceLayoutType.PHONE_PORTRAIT -> 1f
      DeviceLayoutType.PHONE_LANDSCAPE -> 0.9f
      else -> 0.85f
    }

  Column(
    modifier =
      modifier
        .styleable(null, NoteMarkTheme.styles.screenStyle, style)
        .fillMaxWidth()
        .wrapContentHeight(align = Alignment.Top)
        .padding(horizontal = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // Swapped without an animation: a body that lingers while fading out could still send its
    // debounced title and content after another note was opened.
    if (isViewMode && !showLoading && notePages.isNotEmpty()) {
      // Each page scrolls as a whole, toolbar included.
      NotePager(
        modifier = Modifier.fillMaxSize(),
        contentWidthFraction = bodyWidthFraction,
        notePages = notePages,
        swipeEnabled = swipeEnabled,
        openedNote = updatedEditNoteUiModel,
        openedScroll = openedScroll,
        onNoteShown = onNoteShown,
        onOpen = { uuid, mode, scroll ->
          openedScroll = scroll
          editNoteAction(EditNoteAction.OpenNote(uuid = uuid, mode = mode))
        },
        onCloseClicked = onCloseClicked,
      )
      return@Column
    }

    EditNoteToolbar(
      modifier = Modifier.wrapContentHeight(align = Alignment.Top),
      editEnabled = editEnabled,
      onCloseClicked = onCloseClicked,
      onCrossClicked = { editNoteAction(EditNoteAction.ModeChange(Mode.ViewMode)) },
      onSaveClicked = {
        focusManager.clearFocus()
        keyboardController?.hide()
        editNoteAction(EditNoteAction.Save)
      },
    )

    AnimatedVisibility(
      visible = showLoading,
      enter = scaleIn() + fadeIn(),
      exit = scaleOut() + fadeOut(),
    ) {
      Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        ThreeBouncingDots(modifier = Modifier.padding(all = 16.dp).wrapContentSize())
      }
    }

    AnimatedVisibility(
      visible = !showLoading,
      enter = fadeIn() + slideInVertically(initialOffsetY = { value -> value / 2 }),
      exit = fadeOut() + slideOutVertically(targetOffsetY = { value -> value / 2 }),
    ) {
      EditNoteBody(
        modifier =
          Modifier.fillMaxWidth(fraction = bodyWidthFraction)
            .fillMaxHeight(fraction = 1f)
            .lifecycleAwareDebouncedClickable(
              onClick = {
                if (updatedEditNoteUiModel().isReaderMode) {
                  editNoteAction(EditNoteAction.ModeChange(Mode.ViewMode))
                }
              }
            ),
        initialScroll = openedScroll,
        editNoteUiModel = updatedEditNoteUiModel,
        editNoteAction = editNoteAction,
      )
    }
  }
}

@Composable
private fun EditNoteToolbar(
  modifier: Modifier = Modifier,
  style: Style = Style,
  editEnabled: Boolean = false,
  onCloseClicked: () -> Unit = {},
  onCrossClicked: () -> Unit = {},
  onSaveClicked: () -> Unit = {},
) {
  AnimatedVisibility(
    visible = editEnabled,
    enter = expandVertically(),
    exit = shrinkVertically(),
  ) {
    Row(
      modifier =
        modifier
          .styleable(null, NoteMarkTheme.styles.toolbarStyle, style)
          .fillMaxWidth()
          .padding(
            start =
              WindowInsets.systemBars
                .union(insets = WindowInsets.displayCutout)
                .asPaddingValues()
                .calculateLeftPadding(LayoutDirection.Ltr) + 0.dp,
            top =
              WindowInsets.systemBars
                .union(insets = WindowInsets.displayCutout)
                .asPaddingValues()
                .calculateTopPadding() + 16.dp,
            end =
              WindowInsets.systemBars
                .union(insets = WindowInsets.displayCutout)
                .asPaddingValues()
                .calculateEndPadding(LayoutDirection.Ltr) + 16.dp,
          ),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SafeIconButton(onClick = onCrossClicked) {
        Icon(
          painter = painterResource(id = R.drawable.ic_x),
          contentDescription = "Close Note",
          tint = colorScheme.onSurfaceVariant,
          modifier = Modifier,
        )
      }

      Text(
        text = "Save Note".uppercase(),
        style = typography.titleSmall,
        color = colorScheme.primary,
        modifier = Modifier.lifecycleAwareDebouncedClickable { onSaveClicked() },
      )
    }
  }

  AnimatedVisibility(
    visible = !editEnabled,
    enter = expandVertically(),
    exit = shrinkVertically(),
  ) {
    ViewNoteToolbar(
      modifier = modifier,
      style = style,
      onCloseClicked = onCloseClicked,
    )
  }
}

/** The toolbar shown while the note is not being edited. */
@Composable
internal fun ViewNoteToolbar(
  modifier: Modifier = Modifier,
  style: Style = Style,
  onCloseClicked: () -> Unit,
) {
  Row(
    modifier =
      modifier
        .styleable(null, NoteMarkTheme.styles.toolbarStyle, style)
        .fillMaxWidth()
        .padding(
          start =
            WindowInsets.systemBars
              .union(insets = WindowInsets.displayCutout)
              .asPaddingValues()
              .calculateLeftPadding(LayoutDirection.Ltr) + 0.dp,
          top =
            WindowInsets.systemBars
              .union(insets = WindowInsets.displayCutout)
              .asPaddingValues()
              .calculateTopPadding(),
          end =
            WindowInsets.systemBars
              .union(insets = WindowInsets.displayCutout)
              .asPaddingValues()
              .calculateEndPadding(LayoutDirection.Ltr) + 16.dp,
        ),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.lifecycleAwareDebouncedClickable { onCloseClicked() },
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        painter = painterResource(id = ComposeR.drawable.ic_back_arrow),
        contentDescription = "Settings",
        tint = colorScheme.primary,
        modifier = Modifier.requiredSize(size = 32.dp),
      )

      Text(
        text = "All Notes".uppercase(),
        style = typography.titleSmall,
        color = colorScheme.primary,
      )
    }
  }
}

@OptIn(FlowPreview::class)
@Composable
private fun EditNoteBody(
  modifier: Modifier = Modifier,
  style: Style = Style,
  initialScroll: Int = 0,
  editNoteUiModel: () -> EditNoteUiModel,
  editNoteAction: (EditNoteAction) -> Unit = {},
) {
  val focusManager = LocalFocusManager.current
  val scrollState = rememberScrollState(initial = initialScroll)

  LaunchedEffect(key1 = Unit) { focusManager.clearFocus() }

  val updatedEditNoteAction by rememberUpdatedState(editNoteAction)

  var title by remember { mutableStateOf(editNoteUiModel().title) }
  var body by remember { mutableStateOf(editNoteUiModel().content) }
  var bodyBottomPadding by remember { mutableIntStateOf(value = 0) }

  val isMaxScrollReached by remember {
    derivedStateOf {
      // value reaches maxValue at the very bottom
      !scrollState.isScrollInProgress &&
        scrollState.value >= scrollState.maxValue * 0.8f /*&& scrollState.maxValue >= 0*/
    }
  }

  // Only the fields this body displays are derived, so the title/content echo coming back from
  // the presenter after each debounced edit does not invalidate the body.
  val editEnabled by remember(editNoteUiModel) { derivedStateOf { editNoteUiModel().editEnable } }
  val noteEntity by remember(editNoteUiModel) { derivedStateOf { editNoteUiModel().noteEntity } }

  LaunchedEffect(key1 = editNoteUiModel) {
    launch {
      snapshotFlow { editNoteUiModel().title }
        .collect { modelTitle ->
          if (title != modelTitle) title = modelTitle
        }
    }

    launch {
      snapshotFlow { editNoteUiModel().content }
        .collect { modelContent ->
          if (body != modelContent) body = modelContent
        }
    }
  }

  LaunchedEffect(key1 = Unit) {
    launch {
      snapshotFlow { title }
        .debounce(timeoutMillis = 100)
        .collectLatest { debouncedTitle ->
          updatedEditNoteAction(EditNoteAction.UpdateTitle(title = debouncedTitle))
        }
    }

    launch {
      snapshotFlow { body }
        .debounce(timeoutMillis = 100)
        .collectLatest { debouncedContent ->
          updatedEditNoteAction(EditNoteAction.UpdateContent(content = debouncedContent))
        }
    }
  }

  Box(
    modifier = modifier.styleable(null, style).fillMaxSize(),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .verticalScroll(scrollState)
          .windowInsetsPadding(insets = WindowInsets.ime)
          .padding(
            bottom =
              WindowInsets.navigationBars
                .union(insets = WindowInsets.displayCutout)
                .asPaddingValues()
                .calculateBottomPadding() + 16.dp
          ),
      verticalArrangement = Arrangement.Top,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      TextField(
        enabled = editEnabled,
        value = title,
        onValueChange = { value -> title = value },
        textStyle = typography.titleLarge,
        modifier =
          Modifier.fillMaxWidth().wrapContentHeight(align = Alignment.Top).alignToSafeDrawing(),
        placeholder = { Text(text = "Note title", style = typography.titleLarge) },
        colors =
          OutlinedTextFieldDefaults.colors()
            .copy(
              focusedTextColor = colorScheme.onSurface,
              unfocusedTextColor = colorScheme.onSurface,
              focusedContainerColor = colorScheme.surfaceContainerLowest,
              unfocusedContainerColor = colorScheme.surfaceContainerLowest,
              focusedIndicatorColor = Color.Transparent,
              unfocusedIndicatorColor = Color.Transparent,
              disabledIndicatorColor = Color.Transparent,
              disabledTextColor = colorScheme.onSurface,
              errorIndicatorColor = Color.Transparent,
            ),
        keyboardOptions =
          KeyboardOptions(
            keyboardType = KeyboardType.Unspecified,
            imeAction = ImeAction.Next,
          ),
        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }),
      )

      NoteMarkDivider()

      AnimatedVisibility(visible = !editEnabled) {
        NoteDateTime(
          modifier = Modifier,
          dateCreated = noteEntity?.createdAt ?: "",
          lastEdited = noteEntity?.lastEditedAt ?: "",
        )
      }

      NoteMarkDivider()

      TextField(
        enabled = editEnabled,
        value = body,
        onValueChange = { value -> body = value },
        textStyle = typography.bodyLarge,
        modifier =
          Modifier.layout { measurable, constraints ->
              // The bar height is written from its layout pass and consumed here in ours, so the
              // reserved space changes without recomposing the body.
              val bottomPadding = bodyBottomPadding
              val placeable = measurable.measure(constraints.offset(vertical = -bottomPadding))
              layout(
                width = placeable.width,
                height = constraints.constrainHeight(height = placeable.height + bottomPadding),
              ) {
                placeable.place(x = 0, y = 0)
              }
            }
            .fillMaxWidth()
            .wrapContentHeight(align = Alignment.Top)
            .alignToSafeDrawing(),
        placeholder = {
          Text(
            text = "Tap to enter note content",
            style = typography.bodyLarge,
          )
        },
        colors =
          OutlinedTextFieldDefaults.colors()
            .copy(
              focusedTextColor = colorScheme.onSurface,
              unfocusedTextColor = colorScheme.onSurface,
              focusedContainerColor = colorScheme.surfaceContainerLowest,
              unfocusedContainerColor = colorScheme.surfaceContainerLowest,
              focusedIndicatorColor = Color.Transparent,
              unfocusedIndicatorColor = Color.Transparent,
              disabledIndicatorColor = Color.Transparent,
              disabledTextColor = colorScheme.onSurface,
              errorIndicatorColor = Color.Transparent,
            ),
        keyboardOptions =
          KeyboardOptions(
            keyboardType = KeyboardType.Unspecified,
            imeAction = ImeAction.Unspecified,
          ),
      )

      NoteMarkDivider()
    }

    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(
            bottom =
              WindowInsets.navigationBars
                .union(insets = WindowInsets.displayCutout)
                .asPaddingValues()
                .calculateBottomPadding() + 16.dp
          ),
      contentAlignment = Alignment.BottomCenter,
    ) {
      AnimatedVisibility(
        modifier =
          Modifier.onSizeChanged { intSize ->
            bodyBottomPadding = intSize.height
          },
        visible = isMaxScrollReached,
        enter = fadeIn() + slideInVertically(initialOffsetY = { value -> value / 2 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { value -> value / 2 }),
      ) {
        EditAndViewMode(
          modifier = Modifier.align(Alignment.BottomCenter),
          onEditClicked = { editNoteAction(EditNoteAction.ModeChange(Mode.EditMode)) },
          onViewClicked = { editNoteAction(EditNoteAction.ModeChange(Mode.ReaderMode)) },
        )
      }
    }
  }
}

@Composable
internal fun NoteDateTime(
  modifier: Modifier = Modifier,
  style: Style = Style,
  dateCreated: String,
  lastEdited: String,
) {
  val configuration = LocalConfiguration.current
  val locale =
    remember(key1 = configuration) {
      configuration.locales.getFirstMatch(arrayOf("en")) ?: configuration.locales.get(0)
    }

  Row(
    modifier =
      modifier.styleable(null, style).fillMaxWidth().padding(vertical = 8.dp, horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(space = 16.dp),
  ) {
    Column(modifier = Modifier.weight(weight = 1f)) {
      Text(
        text = "Date Created",
        color = colorScheme.onSurfaceVariant,
        style = typography.bodyMedium,
      )
      Text(
        text =
          convertIsoToRelativeTimeFormat(
            locale = locale,
            isoOffsetDateTimeString = dateCreated,
          ),
        style = typography.titleSmall,
      )
    }

    Column(modifier = Modifier.weight(weight = 1f)) {
      Text(
        text = "Last Edited",
        color = colorScheme.onSurfaceVariant,
        style = typography.bodyMedium,
      )
      Text(
        text =
          convertIsoToRelativeTimeFormat(
            locale = locale,
            isoOffsetDateTimeString = lastEdited,
          ),
        style = typography.titleSmall,
      )
    }
  }
}

@Composable
internal fun EditAndViewMode(
  modifier: Modifier = Modifier,
  style: Style = Style,
  onEditClicked: () -> Unit,
  onViewClicked: () -> Unit,
) {
  Row(
    modifier = modifier.styleable(null, NoteMarkTheme.styles.segmentedControlStyle, style),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    SafeIconButton(
      onClick = onEditClicked,
      style = NoteMarkTheme.styles.segmentedControlButtonStyle,
    ) {
      Icon(
        painter = painterResource(id = R.drawable.ic_edit),
        contentDescription = "Edit",
        tint = colorScheme.onSurfaceVariant,
      )
    }

    SafeIconButton(
      onClick = onViewClicked,
      style = NoteMarkTheme.styles.segmentedControlButtonStyle,
    ) {
      Icon(
        painter = painterResource(id = R.drawable.ic_view),
        contentDescription = "Edit",
        tint = colorScheme.onSurfaceVariant,
      )
    }
  }
}

@WindowSizePreviews
@Composable
private fun EditNotePanePreview(
  @PreviewParameter(provider = EditNoteUiModelPreviewProvider::class)
  defaultEditNoteUiModel: EditNoteUiModel
) {
  NoteMarkTheme {
    EditNotePane(
      modifier = Modifier,
      editNoteUiModel = { defaultEditNoteUiModel },
    )
  }
}

private class EditNoteUiModelPreviewProvider : PreviewParameterProvider<EditNoteUiModel> {
  override val values: Sequence<EditNoteUiModel>
    get() =
      sequenceOf(
        element =
          EditNoteUiModel(
            title = "Hello there, this is a the title of the Note",
            content =
              "Lorem Ipsum is simply dummy text of the printing and typesetting industry. Lorem Ipsum has been the industry's standard dummy text ever since the 1500s, when an unknown printer took a galley of type and scrambled it to make a type specimen book. It has survived not only five centuries, but also the leap into electronic typesetting, remaining essentially unchanged. It was popularised in the 1960s with the release of Letraset sheets containing Lorem Ipsum passages, and more recently with desktop publishing software like Aldus PageMaker including versions of Lorem Ipsum.",
            noteEntity =
              NoteEntityUi(
                id = 1,
                title = "Hello there, this is a the title of the Note",
                content =
                  "Lorem Ipsum is simply dummy text of the printing and typesetting industry. Lorem Ipsum has been the industry's standard dummy text ever since the 1500s, when an unknown printer took a galley of type and scrambled it to make a type specimen book. It has survived not only five centuries, but also the leap into electronic typesetting, remaining essentially unchanged. It was popularised in the 1960s with the release of Letraset sheets containing Lorem Ipsum passages, and more recently with desktop publishing software like Aldus PageMaker including versions of Lorem Ipsum.",
                createdAt = "2025-06-29T19:18:24.369Z",
                lastEditedAt = "2025-06-30T21:58:37.634Z",
                uuid = "123e4567-e89b-12d3-a456-426614174000",
                synced = true,
                markAsDeleted = false,
              ),
          )
      )
}

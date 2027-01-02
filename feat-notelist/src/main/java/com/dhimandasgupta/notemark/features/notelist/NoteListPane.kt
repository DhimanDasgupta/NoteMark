package com.dhimandasgupta.notemark.features.notelist

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.style.MutableStyleState
import androidx.compose.foundation.style.Style
import androidx.compose.foundation.style.styleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.dhimandasgupta.notemark.common.compose.R as ComposeR
import com.dhimandasgupta.notemark.common.extensions.kotlin.convertIsoToRelativeYearFormat
import com.dhimandasgupta.notemark.common.extensions.kotlin.formatUserName
import com.dhimandasgupta.notemark.common.state.AppAction
import com.dhimandasgupta.notemark.common.state.impl.AppEvent
import com.dhimandasgupta.notemark.common.state.impl.AppEventConsumed
import com.dhimandasgupta.notemark.ui.designsystem.NoteMarkTheme
import com.dhimandasgupta.notemark.ui.designsystem.compose.DateScrollbar
import com.dhimandasgupta.notemark.ui.designsystem.compose.LimitedText
import com.dhimandasgupta.notemark.ui.designsystem.compose.NoteMarkFAB
import com.dhimandasgupta.notemark.ui.designsystem.compose.NoteMarkToolbarButton
import com.dhimandasgupta.notemark.ui.designsystem.compose.SafeIconButton
import com.dhimandasgupta.notemark.ui.designsystem.compose.ThreeBouncingDots
import com.dhimandasgupta.notemark.ui.designsystem.compose.WindowSizePreviews
import com.dhimandasgupta.notemark.ui.designsystem.compose.bleedHorizontally
import java.util.Locale
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter

@Composable
internal fun NoteListPane(
  modifier: Modifier = Modifier,
  style: Style = Style,
  noteListUiModel: () -> NoteListUiModel,
  noteListAction: (NoteListAction) -> Unit = {},
  appAction: (AppAction) -> Unit = {},
  navigateToLauncherIfLoggedOut: () -> Unit = {},
  onNoteClicked: (uuid: String, isSearching: Boolean) -> Unit = { _, _ -> },
  onFabClicked: () -> Unit = {},
  onSettingsClicked: () -> Unit = {},
  onProfileClicked: () -> Unit = {},
) {
  val updateNoteListUiModel by rememberUpdatedState(newValue = noteListUiModel)
  var noteDeleteId by rememberSaveable { mutableStateOf<String?>(value = null) }

  val userName by remember { derivedStateOf { updateNoteListUiModel().userName } }

  val appEvent by remember { derivedStateOf { updateNoteListUiModel().appEvent } }
  val snackbarHostState = remember { SnackbarHostState() }
  val networkAvailableMessage = stringResource(id = R.string.network_available)
  val networkUnavailableMessage = stringResource(id = R.string.network_unavailable)

  LaunchedEffect(key1 = appEvent?.id) {
    val event = appEvent ?: return@LaunchedEffect
    val message =
      when (event) {
        is AppEvent.NetworkAvailable -> networkAvailableMessage
        is AppEvent.NetworkUnAvailable -> networkUnavailableMessage
        is AppEvent.Logout -> {
          // Consuming the logout moves the app to NotLoggedIn, so the list is left for the launcher
          appAction(AppEventConsumed(appEvent = event))
          navigateToLauncherIfLoggedOut()
          return@LaunchedEffect
        }
      }
    snackbarHostState.currentSnackbarData?.dismiss()
    snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Long)
    // Make sure to mark the event as consumed. Otherwise, the same event will be fired again
    appAction(AppEventConsumed(appEvent = event))
  }

  var isSearching by rememberSaveable {
    mutableStateOf(value = noteListUiModel().searchQuery.isNotEmpty())
  }
  // Not saved: coming back to an open search should not bring the keyboard up again.
  var focusSearch by remember { mutableStateOf(value = false) }
  val searchText = rememberTextFieldState(initialText = noteListUiModel().searchQuery)
  val hasQuery by remember { derivedStateOf { isSearching && searchText.text.isNotBlank() } }
  val currentNoteListAction by rememberUpdatedState(newValue = noteListAction)

  LaunchedEffect(key1 = searchText) {
    snapshotFlow { if (isSearching) searchText.text.toString() else "" }
      .collect { query -> currentNoteListAction(NoteListAction.Search(query = query)) }
  }

  val openSearch = {
    focusSearch = true
    isSearching = true
  }
  val closeSearch = {
    isSearching = false
    searchText.clearText()
  }
  BackHandler(enabled = isSearching, onBack = closeSearch)

  // Keeps the list's scroll position while search results take its place.
  val listStateHolder = rememberSaveableStateHolder()

  Box(
    modifier =
      modifier.styleable(null, NoteMarkTheme.styles.noteListScreenStyle, style).fillMaxSize(),
    contentAlignment = Alignment.Center,
  ) {
    if (hasQuery) {
      NoteSearchResultsPane(
        // Null while the first results load
        results = updateNoteListUiModel().searchResults,
        onNoteClicked = { uuid -> onNoteClicked(uuid, isSearching) },
        onNoteLongClicked = { id -> noteDeleteId = id },
      )
    } else {
      listStateHolder.SaveableStateProvider(key = "notes") {
        PullToRefreshBox(
          isRefreshing = updateNoteListUiModel().refreshing,
          onRefresh = { noteListAction(NoteListAction.Refresh) },
          modifier = Modifier.fillMaxSize(),
          // Offline the fetch can only fail; the network snackbar already says why.
          enabled = updateNoteListUiModel().isConnected && !isSearching,
        ) {
          NoteListValidPane(
            modifier = Modifier,
            userName = userName?.formatUserName() ?: "",
            isSearching = isSearching,
            noteListUiModel = updateNoteListUiModel,
            onNoteClicked = { uuid -> onNoteClicked(uuid, isSearching) },
            loadNotes = { noteListAction(NoteListAction.LoadNextNotes) },
            onNoteLongClicked = { id ->
              noteDeleteId = id
            },
            onFabClicked = onFabClicked,
            onSearchClicked = openSearch,
            onSettingsClicked = onSettingsClicked,
            onProfileClicked = onProfileClicked,
          )
        }
      }
    }

    AnimatedVisibility(
      visible = isSearching,
      modifier = Modifier.align(alignment = Alignment.TopEnd),
      enter = expandHorizontally(expandFrom = Alignment.End) + fadeIn(),
      exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut(),
    ) {
      NoteSearchToolbar(
        searchText = searchText,
        requestFocus = focusSearch,
        onCloseClicked = closeSearch,
      )
    }

    // Dialog check
    if (!noteDeleteId.isNullOrEmpty()) {
      NoteDeletePane(
        modifier = Modifier,
        noteId = updateNoteListUiModel().noteLongClickedUuid,
        onDelete = { _ ->
          noteDeleteId?.let { id ->
            noteListAction(NoteListAction.NoteDelete(uuid = id))
          }
          noteDeleteId = null
        },
        onDismiss = {
          noteDeleteId = null
        },
      )
    }

    SnackbarHost(
      hostState = snackbarHostState,
      modifier =
        Modifier.align(alignment = Alignment.BottomCenter)
          .windowInsetsPadding(
            insets = WindowInsets.navigationBars.union(insets = WindowInsets.displayCutout)
          )
          // Keep clear of the FAB
          .padding(bottom = 88.dp),
    )
  }
}

@Composable
private fun NoteListValidPane(
  modifier: Modifier = Modifier,
  style: Style = Style,
  userName: String,
  isSearching: Boolean,
  noteListUiModel: () -> NoteListUiModel,
  loadNotes: () -> Unit,
  onNoteClicked: (String) -> Unit = {},
  onNoteLongClicked: (String) -> Unit = {},
  onFabClicked: () -> Unit = {},
  onSearchClicked: () -> Unit = {},
  onSettingsClicked: () -> Unit = {},
  onProfileClicked: () -> Unit = {},
) {
  // Kept above the branches, so the position survives the list being empty for a moment.
  val scrollState = rememberLazyStaggeredGridState()

  when (noteListUiModel().noteEntities.isEmpty()) {
    true ->
      NoteListWithEmptyNotes(
        modifier = modifier,
        style = style,
        userName = userName,
        isSearching = isSearching,
        loading = noteListUiModel().loading,
        isConnected = noteListUiModel().isConnected,
        onFabClicked = onFabClicked,
        showSyncProgress = noteListUiModel().showSyncProgress,
        onSearchClicked = onSearchClicked,
        onSettingsClicked = onSettingsClicked,
        onProfileClicked = onProfileClicked,
      )

    else ->
      NoteListWithNotes(
        modifier = Modifier,
        userName = userName,
        isSearching = isSearching,
        loading = noteListUiModel().loading,
        scrollState = scrollState,
        noteListState = noteListUiModel,
        loadNotes = loadNotes,
        onNoteClicked = onNoteClicked,
        onNoteLongClicked = onNoteLongClicked,
        onFabClicked = onFabClicked,
        onSearchClicked = onSearchClicked,
        onSettingsClicked = onSettingsClicked,
        onProfileClicked = onProfileClicked,
      )
  }
}

@Composable
private fun NoteListWithEmptyNotes(
  modifier: Modifier = Modifier,
  style: Style = Style,
  userName: String,
  isSearching: Boolean,
  loading: Boolean,
  isConnected: Boolean,
  showSyncProgress: Boolean,
  onFabClicked: () -> Unit,
  onSearchClicked: () -> Unit,
  onSettingsClicked: () -> Unit,
  onProfileClicked: () -> Unit,
) {
  NoNotes(
    modifier = modifier,
    style = style,
    userName = userName,
    isSearching = isSearching,
    loading = loading,
    isConnected = isConnected,
    showSyncProgress = showSyncProgress,
    onFabClicked = onFabClicked,
    onSearchClicked = onSearchClicked,
    onSettingsClicked = onSettingsClicked,
    onProfileClicked = onProfileClicked,
  )
}

@Composable
private fun NoteListWithNotes(
  modifier: Modifier = Modifier,
  style: Style = Style,
  userName: String,
  isSearching: Boolean,
  loading: Boolean,
  scrollState: LazyStaggeredGridState,
  noteListState: () -> NoteListUiModel,
  loadNotes: () -> Unit,
  onNoteClicked: (String) -> Unit = {},
  onNoteLongClicked: (String) -> Unit = {},
  onFabClicked: () -> Unit = {},
  onSearchClicked: () -> Unit = {},
  onSettingsClicked: () -> Unit = {},
  onProfileClicked: () -> Unit = {},
) {
  LoadingPane(
    modifier = Modifier,
    showLoading = loading,
  )
  if (loading) return

  val currentLoadNotes by rememberUpdatedState(newValue = loadNotes)
  LaunchedEffect(key1 = scrollState) {
    snapshotFlow {
        val layoutInfo = scrollState.layoutInfo
        layoutInfo.visibleItemsInfo.lastOrNull()?.index == layoutInfo.totalItemsCount - 1
      }
      .filter { reachedBottom -> reachedBottom }
      .collect { currentLoadNotes() }
  }

  Box(modifier = modifier.styleable(null, style).fillMaxSize()) {
    NoteGrid(
      modifier = Modifier.fillMaxSize(),
      state = scrollState,
      notes = { noteListState().noteEntities },
      onNoteClicked = onNoteClicked,
      onNoteLongClicked = onNoteLongClicked,
    ) { startPadding, endPadding ->
      item(
        span = StaggeredGridItemSpan.FullLine,
        key = "toolbar",
        contentType = "toolbar",
      ) {
        NoteListPaneToolbar(
          modifier = Modifier.bleedHorizontally(start = startPadding, end = endPadding),
          toolbarTitle = "NoteMark",
          userName = userName,
          isSearching = isSearching,
          isConnected = noteListState().isConnected,
          onSearchClicked = onSearchClicked,
          onSettingsClicked = onSettingsClicked,
          onProfileClicked = onProfileClicked,
        )
      }

      if (noteListState().showSyncProgress) {
        item(
          span = StaggeredGridItemSpan.FullLine,
          key = "sync_progress",
          contentType = "sync_progress",
        ) {
          ThreeBouncingDots(modifier = Modifier.padding(all = 16.dp).wrapContentSize())
        }
      }
    }

    if (!isSearching) {
      NoteListFab(
        scrollState = scrollState,
        onFabClicked = onFabClicked,
      )
      // Above the FAB, which takes touches even while faded out.
      NoteListScrollbar(
        modifier = Modifier.align(alignment = Alignment.TopEnd),
        scrollState = scrollState,
        notes = noteListState().noteEntities,
      )
    }
  }
}

@Composable
private fun NoteListScrollbar(
  modifier: Modifier = Modifier,
  scrollState: LazyStaggeredGridState,
  notes: ImmutableList<NoteEntityUiModel>,
) {
  val locale = rememberNoteDateLocale()
  val isoDates = remember(notes) { notes.map { note -> note.lastEditedAt }.toImmutableList() }
  val insets =
    WindowInsets.navigationBars.union(insets = WindowInsets.displayCutout).asPaddingValues()

  DateScrollbar(
    state = scrollState,
    isoDates = isoDates,
    formatDate = { isoDate -> convertIsoToRelativeYearFormat(locale, isoDate) },
    modifier =
      modifier.padding(
        // Starts below the toolbar, so it never blocks the buttons there.
        top = toolbarPadding().calculateTopPadding() + ToolbarMinHeight,
        end = insets.calculateEndPadding(LayoutDirection.Ltr) + 2.dp,
        bottom = insets.calculateBottomPadding(),
      ),
  )
}

/** Locale the note dates are formatted in. */
@Composable
private fun rememberNoteDateLocale(): Locale {
  val configuration = LocalConfiguration.current
  return remember(key1 = configuration) {
    configuration.locales.getFirstMatch(arrayOf("en")) ?: configuration.locales.get(0)
  }
}

@Composable
private fun NoteListFab(
  scrollState: LazyStaggeredGridState,
  onFabClicked: () -> Unit,
) {
  val visibility = remember { Animatable(initialValue = 1f) }

  LaunchedEffect(key1 = scrollState) {
    snapshotFlow { scrollState.firstVisibleItemIndex == 0 && !scrollState.isScrollInProgress }
      .collectLatest { shouldShow ->
        visibility.animateTo(targetValue = if (shouldShow) 1f else 0f)
      }
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .windowInsetsPadding(
          insets = WindowInsets.navigationBars.union(insets = WindowInsets.displayCutout)
        ),
    contentAlignment = Alignment.BottomEnd,
  ) {
    NoteMarkFAB(
      modifier =
        Modifier.padding(all = 16.dp).graphicsLayer {
          val progress = visibility.value
          alpha = progress
          translationY = (1f - progress) * size.height / 2f
        },
      onClick = { if (visibility.targetValue == 1f) onFabClicked() },
    )
  }
}

@Composable
private fun LoadingPane(
  modifier: Modifier = Modifier,
  style: Style = Style,
  showLoading: Boolean,
) {
  AnimatedVisibility(
    visible = showLoading,
    enter = scaleIn() + fadeIn(),
    exit = scaleOut() + fadeOut(),
  ) {
    Box(
      modifier = modifier.styleable(null, style).fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      ThreeBouncingDots(modifier = Modifier.padding(all = 16.dp).wrapContentSize())
    }
  }
}

@Composable
private fun NoteListPaneToolbar(
  modifier: Modifier = Modifier,
  style: Style = Style,
  toolbarTitle: String,
  userName: String,
  isSearching: Boolean,
  isConnected: Boolean,
  onSearchClicked: () -> Unit,
  onSettingsClicked: () -> Unit,
  onProfileClicked: () -> Unit,
) {
  Row(
    modifier =
      modifier
        .styleable(null, NoteMarkTheme.styles.toolbarStyle, style)
        .fillMaxWidth()
        .padding(paddingValues = toolbarPadding())
        .heightIn(min = ToolbarMinHeight)
        // The search toolbar covers this one, so it should not be read out either.
        .then(if (isSearching) Modifier.clearAndSetSemantics {} else Modifier),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = toolbarTitle,
      style = typography.titleMedium,
      modifier = Modifier.weight(weight = 1f),
    )

    SafeIconButton(onClick = onSearchClicked) {
      Icon(
        painter = painterResource(id = R.drawable.ic_search),
        contentDescription = stringResource(id = R.string.search_notes),
        modifier = Modifier.requiredSize(size = 48.dp),
      )
    }

    SafeIconButton(onClick = onSettingsClicked) {
      Icon(
        painter = painterResource(id = R.drawable.ic_settings),
        contentDescription = "Settings",
        modifier = Modifier.requiredSize(size = 48.dp),
      )
    }

    Spacer(modifier = Modifier.width(width = 16.dp))

    NoteMarkToolbarButton(
      title = userName,
      isConnected = isConnected,
      onClick = onProfileClicked,
    )
  }
}

/** Height of a toolbar's content, so the search toolbar covers the one it replaces. */
private val ToolbarMinHeight = 48.dp

@Composable
private fun toolbarPadding(): PaddingValues {
  val topInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
  val sideInsets = WindowInsets.navigationBars.union(WindowInsets.displayCutout).asPaddingValues()
  return PaddingValues(
    top = topInsets.calculateTopPadding(),
    start = sideInsets.calculateLeftPadding(LayoutDirection.Ltr) + 16.dp,
    end = sideInsets.calculateRightPadding(LayoutDirection.Ltr) + 16.dp,
  )
}

/**
 * Takes the place of the list's toolbar while searching. It is drawn over the list instead of being
 * a grid item, because scrolling an item away would drop the focus and close the keyboard.
 */
@Composable
private fun NoteSearchToolbar(
  modifier: Modifier = Modifier,
  style: Style = Style,
  searchText: TextFieldState,
  requestFocus: Boolean,
  onCloseClicked: () -> Unit,
) {
  val focusRequester = remember { FocusRequester() }
  val keyboardController = LocalSoftwareKeyboardController.current
  val searchLabel = stringResource(id = R.string.search_notes)
  val showClear by remember(searchText) { derivedStateOf { searchText.text.isNotEmpty() } }
  val isInspection = LocalInspectionMode.current

  LaunchedEffect(key1 = Unit) {
    if (requestFocus && !isInspection) focusRequester.requestFocus()
  }

  Row(
    modifier =
      modifier
        // Keeps touches from reaching the toolbar underneath.
        .pointerInput(Unit) {}
        .styleable(null, NoteMarkTheme.styles.toolbarStyle, style)
        .fillMaxWidth()
        .padding(paddingValues = toolbarPadding())
        .heightIn(min = ToolbarMinHeight),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    SafeIconButton(onClick = onCloseClicked) {
      Icon(
        painter = painterResource(id = ComposeR.drawable.ic_back_arrow),
        contentDescription = stringResource(id = R.string.close_search),
      )
    }

    if (isInspection) {
      Box(
        modifier =
          Modifier.weight(weight = 1f).padding(horizontal = 8.dp).semantics {
            contentDescription = searchLabel
          },
        contentAlignment = Alignment.CenterStart,
      ) {
        val text = searchText.text.toString()
        if (text.isEmpty()) {
          Text(
            text = searchLabel,
            style = typography.bodyLarge,
            color = colorScheme.onSurfaceVariant,
          )
        } else {
          Text(
            text = text,
            style = typography.bodyLarge,
            color = colorScheme.onSurface,
          )
        }
      }
    } else {
      BasicTextField(
        state = searchText,
        modifier =
          Modifier.weight(weight = 1f)
            .padding(horizontal = 8.dp)
            .focusRequester(focusRequester)
            .semantics { contentDescription = searchLabel },
        textStyle = typography.bodyLarge.copy(color = colorScheme.onSurface),
        cursorBrush = SolidColor(value = colorScheme.primary),
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { keyboardController?.hide() },
        decorator = { innerTextField ->
          Box(contentAlignment = Alignment.CenterStart) {
            if (!showClear) {
              Text(
                text = searchLabel,
                style = typography.bodyLarge,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {},
              )
            }
            innerTextField()
          }
        },
      )
    }

    if (showClear) {
      IconButton(
        onClick = {
          searchText.clearText()
          focusRequester.requestFocus()
        }
      ) {
        Icon(
          painter = painterResource(id = R.drawable.ic_clear),
          contentDescription = stringResource(id = R.string.clear_search),
        )
      }
    }
  }
}

/** The notes matching the search, below the [NoteSearchToolbar]. Empty until [results] load. */
@Composable
private fun NoteSearchResultsPane(
  modifier: Modifier = Modifier,
  results: NoteSearchResultsUiModel?,
  onNoteClicked: (String) -> Unit,
  onNoteLongClicked: (String) -> Unit,
) {
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .padding(top = toolbarPadding().calculateTopPadding() + ToolbarMinHeight)
        .imePadding()
  ) {
    when {
      results == null -> Unit
      results.notes.isEmpty() ->
        Text(
          text = stringResource(id = R.string.no_notes_found),
          style = typography.titleSmall,
          color = colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 32.dp),
        )
      else -> {
        // Every query starts at the top, but coming back to the same one keeps its position.
        val scrollState =
          rememberSaveable(results.query, saver = LazyStaggeredGridState.Saver) {
            LazyStaggeredGridState()
          }
        NoteGrid(
          state = scrollState,
          topPadding = 8.dp,
          notes = { results.notes },
          onNoteClicked = onNoteClicked,
          onNoteLongClicked = onNoteLongClicked,
        )
      }
    }
  }
}

@Composable
private fun NoNotes(
  modifier: Modifier = Modifier,
  style: Style = Style,
  toolbarTitle: String = "NoteMark",
  userName: String = "",
  isSearching: Boolean,
  loading: Boolean,
  isConnected: Boolean,
  showSyncProgress: Boolean,
  onSearchClicked: () -> Unit,
  onSettingsClicked: () -> Unit,
  onProfileClicked: () -> Unit,
  onFabClicked: () -> Unit = {},
) {
  Box(modifier = modifier.styleable(null, style).fillMaxSize()) {
    // The empty board does not scroll, so this layer turns a drag into the nested scroll that pull
    // to refresh listens for.
    Spacer(modifier = Modifier.fillMaxSize().verticalScroll(state = rememberScrollState()))

    NoteListPaneToolbar(
      modifier = Modifier,
      toolbarTitle = toolbarTitle,
      userName = userName,
      isSearching = isSearching,
      isConnected = isConnected,
      onSearchClicked = onSearchClicked,
      onSettingsClicked = onSettingsClicked,
      onProfileClicked = onProfileClicked,
    )

    when (showSyncProgress || loading) {
      true ->
        Box(modifier = Modifier.align(Alignment.Center).wrapContentSize().padding(all = 16.dp)) {
          ThreeBouncingDots(modifier = Modifier.padding(all = 16.dp).wrapContentSize())
        }

      else ->
        Text(
          text = "You’ve got an empty board, \n let’s place your first note on it!",
          style = typography.titleSmall,
          color = colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier =
            Modifier.fillMaxWidth()
              .padding(
                paddingValues =
                  WindowInsets.displayCutout
                    .union(insets = WindowInsets.statusBars)
                    .union(insets = WindowInsets.navigationBars)
                    .asPaddingValues()
              )
              .padding(vertical = 96.dp, horizontal = 32.dp),
        )
    }

    if (!isSearching) {
      NoteMarkFAB(
        modifier = Modifier.padding(all = 16.dp).align(Alignment.BottomEnd),
        onClick = onFabClicked,
      )
    }
  }
}

/** Notes in a staggered grid, after whatever items [header] adds. */
@Composable
private fun NoteGrid(
  modifier: Modifier = Modifier,
  style: Style = Style,
  state: LazyStaggeredGridState,
  topPadding: Dp = 0.dp,
  notes: () -> ImmutableList<NoteEntityUiModel>,
  onNoteClicked: (String) -> Unit = {},
  onNoteLongClicked: (String) -> Unit = {},
  header: LazyStaggeredGridScope.(startPadding: Dp, endPadding: Dp) -> Unit = { _, _ -> },
) {
  val locale = rememberNoteDateLocale()

  val insets =
    WindowInsets.navigationBars.union(insets = WindowInsets.displayCutout).asPaddingValues()
  val startPadding = insets.calculateLeftPadding(LayoutDirection.Ltr) + 8.dp
  val endPadding = insets.calculateEndPadding(LayoutDirection.Ltr) + 8.dp

  // The column count depends on the width this pane actually gets (it may share the window with a
  // detail pane), so it is resolved from the incoming constraints during layout. Deriving it from
  // `onSizeChanged` instead would write measured size back into composition and recompose the whole
  // grid a second time on the first frame and after every size change.
  BoxWithConstraints(modifier = modifier.styleable(null, style).fillMaxSize()) {
    val columnCount =
      when {
        maxWidth < 600.dp -> 2
        maxWidth < 840.dp -> 3
        else -> 4
      }
    val maxLength =
      when {
        maxWidth < 600.dp -> 150
        maxWidth < 840.dp -> 250
        else -> 300
      }

    LazyVerticalStaggeredGrid(
      state = state,
      columns = StaggeredGridCells.Fixed(count = columnCount),
      contentPadding =
        PaddingValues(
          start = startPadding,
          top = topPadding,
          end = endPadding,
          bottom = insets.calculateBottomPadding() + 8.dp,
        ),
      verticalItemSpacing = 8.dp,
      horizontalArrangement = Arrangement.spacedBy(space = 8.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      header(startPadding, endPadding)

      items(
        items = notes(),
        key = { note -> note.id },
        contentType = { "notes" },
      ) { noteEntity ->
        // Lazy layouts keep rememberSaveable state per item key, so a note that scrolls back into
        // view starts fully visible instead of replaying its appear animation.
        var hasAppeared by rememberSaveable { mutableStateOf(false) }
        val appearance = remember { Animatable(initialValue = if (hasAppeared) 1f else 0f) }
        if (!hasAppeared) {
          LaunchedEffect(Unit) {
            appearance.animateTo(targetValue = 1f, animationSpec = NoteItemAppearSpec)
            hasAppeared = true
          }
        }
        NoteItem(
          modifier =
            Modifier.animateItem(
                fadeInSpec = null,
                placementSpec = NoteItemPlacementSpec,
                fadeOutSpec = NoteItemFadeOutSpec,
              )
              .graphicsLayer {
                val progress = appearance.value
                val scale = 0.5f + 0.5f * progress
                scaleX = scale
                scaleY = scale
                translationY = (1f - progress) * NoteItemAppearOffset.toPx()
              },
          note = noteEntity,
          maxLength = maxLength,
          locale = locale,
          onNoteClicked = onNoteClicked,
          onNoteLongClicked = onNoteLongClicked,
        )
      }
    }
  }
}

/** How far below its final position a note starts when it appears in the grid. */
private val NoteItemAppearOffset = 100.dp

// Specs are immutable, so they are shared by every item instead of being rebuilt per composition.
private val NoteItemAppearSpec =
  spring<Float>(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioLowBouncy)
private val NoteItemPlacementSpec =
  spring<IntOffset>(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioLowBouncy)
private val NoteItemFadeOutSpec =
  spring<Float>(stiffness = Spring.StiffnessVeryLow, dampingRatio = Spring.DampingRatioLowBouncy)

@Composable
private fun NoteItem(
  modifier: Modifier = Modifier,
  style: Style = Style,
  note: NoteEntityUiModel,
  maxLength: Int,
  locale: Locale,
  onNoteClicked: (String) -> Unit = {},
  onNoteLongClicked: (String) -> Unit = {},
) {
  val interactionSource = remember { MutableInteractionSource() }
  val styleState = remember(interactionSource) { MutableStyleState(interactionSource) }

  Column(
    modifier =
      modifier
        .combinedClickable(
          interactionSource = interactionSource,
          indication = null,
          onClick = { onNoteClicked(note.uuid) },
          onLongClick = { onNoteLongClicked(note.uuid) },
        )
        .styleable(styleState, NoteMarkTheme.styles.noteCardStyle, style)
  ) {
    val lastEditedLabel =
      remember(key1 = note.lastEditedAt, key2 = locale) {
        convertIsoToRelativeYearFormat(
          locale = locale,
          isoOffsetDateTimeString = note.lastEditedAt,
        )
      }

    Text(
      text = lastEditedLabel,
      style = typography.bodyMedium,
      color = colorScheme.primary,
    )

    Spacer(modifier = Modifier.height(height = 8.dp))

    LimitedText(
      fullText = note.title,
      style = typography.titleMedium,
      color = colorScheme.onSurface,
      targetCharacterCount = maxLength,
    )

    Spacer(modifier = Modifier.height(height = 4.dp))

    LimitedText(
      fullText = note.content,
      style = typography.bodySmall,
      color = colorScheme.onSurfaceVariant,
      targetCharacterCount = maxLength,
    )
  }
}

@WindowSizePreviews
@Composable
private fun NoteSearchToolbarPreview() {
  NoteMarkTheme {
    NoteSearchToolbar(
      searchText = rememberTextFieldState(),
      requestFocus = false,
      onCloseClicked = {},
    )
  }
}

@WindowSizePreviews
@Composable
private fun NoteListPanePreview(
  @PreviewParameter(NoteListUiModelPreviewParameterProvider::class) noteListUiModel: NoteListUiModel
) {
  NoteMarkTheme {
    NoteListPane(
      modifier = Modifier,
      noteListUiModel = { noteListUiModel },
    )
  }
}

private class NoteListUiModelPreviewParameterProvider : PreviewParameterProvider<NoteListUiModel> {
  override val values: Sequence<NoteListUiModel>
    get() =
      sequenceOf(
        NoteListUiModel(
          userName = "Dhiman",
          loading = false,
          noteEntities =
            persistentListOf(
              NoteEntityUiModel(
                id = 0,
                title = "This is a title for the Note\nThis is a title for the Note",
                content = "This is content For the Note\nThis is content For the Note",
                createdAt = "19th Apr",
                lastEditedAt = "20th Apr",
                uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                synced = true,
                markAsDeleted = false,
              ),
              NoteEntityUiModel(
                id = 1,
                title = "This is a title for the Note",
                content = "This is content For the Note",
                createdAt = "19th Apr",
                lastEditedAt = "20th Apr",
                uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                synced = true,
                markAsDeleted = false,
              ),
              NoteEntityUiModel(
                id = 2,
                title = "This is a title for the Note\nThis is a title for the Note",
                content = "This is content For the Note\nThis is content For the Note",
                createdAt = "19th Apr",
                lastEditedAt = "20th Apr",
                uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                synced = true,
                markAsDeleted = false,
              ),
              NoteEntityUiModel(
                id = 3,
                title = "This is a title for the Note",
                content = "This is content For the Note",
                createdAt = "19th Apr",
                lastEditedAt = "20th Apr",
                uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                synced = true,
                markAsDeleted = false,
              ),
              NoteEntityUiModel(
                id = 4,
                title = "This is a title for the Note\nThis is a title for the Note",
                content = "This is content For the Note\nThis is content For the Note",
                createdAt = "19th Apr",
                lastEditedAt = "20th Apr",
                uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                synced = true,
                markAsDeleted = false,
              ),
              NoteEntityUiModel(
                id = 5,
                title = "This is a title for the Note",
                content = "This is content For the Note",
                createdAt = "19th Apr",
                lastEditedAt = "20th Apr",
                uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                synced = true,
                markAsDeleted = false,
              ),
            ),
        ),
        NoteListUiModel(
          userName = "Dhiman",
          loading = false,
          noteEntities = persistentListOf(),
        ),
        NoteListUiModel(
          userName = "Dhiman",
          loading = true,
          isConnected = true,
          noteEntities =
            persistentListOf(
              NoteEntityUiModel(
                id = 0,
                title = "This is a title for the Note\nThis is a title for the Note",
                content = "This is content For the Note\nThis is content For the Note",
                createdAt = "19th Apr",
                lastEditedAt = "20th Apr",
                uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                synced = true,
                markAsDeleted = false,
              ),
              NoteEntityUiModel(
                id = 1,
                title = "This is a title for the Note",
                content = "This is content For the Note",
                createdAt = "19th Apr",
                lastEditedAt = "20th Apr",
                uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                synced = true,
                markAsDeleted = false,
              ),
              NoteEntityUiModel(
                id = 2,
                title = "This is a title for the Note\nThis is a title for the Note",
                content = "This is content For the Note\nThis is content For the Note",
                createdAt = "19th Apr",
                lastEditedAt = "20th Apr",
                uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                synced = true,
                markAsDeleted = false,
              ),
              NoteEntityUiModel(
                id = 3,
                title = "This is a title for the Note",
                content = "This is content For the Note",
                createdAt = "19th Apr",
                lastEditedAt = "20th Apr",
                uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                synced = true,
                markAsDeleted = false,
              ),
              NoteEntityUiModel(
                id = 4,
                title = "This is a title for the Note\nThis is a title for the Note",
                content = "This is content For the Note\nThis is content For the Note",
                createdAt = "19th Apr",
                lastEditedAt = "20th Apr",
                uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                synced = true,
                markAsDeleted = false,
              ),
              NoteEntityUiModel(
                id = 5,
                title = "This is a title for the Note",
                content = "This is content For the Note",
                createdAt = "19th Apr",
                lastEditedAt = "20th Apr",
                uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                synced = true,
                markAsDeleted = false,
              ),
            ),
        ),
        // Search with results
        NoteListUiModel(
          userName = "Dhiman",
          loading = false,
          isConnected = true,
          noteEntities = persistentListOf(),
          searchQuery = "title",
          searchResults =
            NoteSearchResultsUiModel(
              query = "title",
              notes =
                persistentListOf(
                  NoteEntityUiModel(
                    id = 0,
                    title = "This is a title for the Note\nThis is a title for the Note",
                    content = "This is content For the Note\nThis is content For the Note",
                    createdAt = "19th Apr",
                    lastEditedAt = "20th Apr",
                    uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                    synced = true,
                    markAsDeleted = false,
                  ),
                  NoteEntityUiModel(
                    id = 1,
                    title = "This is a title for the Note",
                    content = "This is content For the Note",
                    createdAt = "19th Apr",
                    lastEditedAt = "20th Apr",
                    uuid = "e1ed931c-5cd1-4c87-8b13-83ab25f1307d",
                    synced = true,
                    markAsDeleted = false,
                  ),
                ),
            ),
        ),
        // Search without results
        NoteListUiModel(
          userName = "Dhiman",
          loading = false,
          isConnected = true,
          noteEntities = persistentListOf(),
          searchQuery = "missing",
          searchResults =
            NoteSearchResultsUiModel(
              query = "missing",
              notes = persistentListOf(),
            ),
        ),
      )
}

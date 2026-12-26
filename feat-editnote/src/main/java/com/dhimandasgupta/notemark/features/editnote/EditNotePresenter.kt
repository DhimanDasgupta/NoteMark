package com.dhimandasgupta.notemark.features.editnote

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dhimandasgupta.notemark.database.NoteEntity
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.cancellable
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
@Immutable
data class EditNoteUiModel(
  val title: String,
  val content: String,
  val noteEntity: NoteEntityUi? = null,
  val saved: Boolean? = null,
  val editEnable: Boolean = false,
  val isReaderMode: Boolean = false,
) {
  companion object {
    val defaultOrEmpty =
      EditNoteUiModel(
        title = "",
        content = "",
        noteEntity = null,
        editEnable = false,
        isReaderMode = false,
      )
  }
}

@Serializable
@Immutable
data class NoteEntityUi(
  val id: Long,
  val title: String,
  val content: String,
  val createdAt: String,
  val lastEditedAt: String,
  val uuid: String,
  val synced: Boolean,
  val markAsDeleted: Boolean,
)

@AssistedInject
@Stable
class EditNotePresenter(
  @Assisted private val noteId: String,
  editNoteStateMachineFactoryBuilder: EditNoteStateMachineFactoryBuilder,
) {
  @AssistedFactory
  fun interface Factory {
    fun create(noteId: String): EditNotePresenter
  }

  private val editNoteStateMachineFactory = editNoteStateMachineFactoryBuilder.create(noteId)
  private val actions = MutableSharedFlow<EditNoteAction>(extraBufferCapacity = 10)

  /**
   * Every note in list order, for swiping between them. Kept out of [EditNoteUiModel], which is
   * written to the saved instance state. If loading fails, only the open note is shown.
   */
  val notePages: Flow<ImmutableList<NoteEntityUi>> =
    editNoteStateMachineFactory.noteMarkRepository
      .getAllNotes()
      .map { notes -> notes.map { note -> note.toNoteEntityUi() }.toImmutableList() }
      .catch { emit(value = persistentListOf()) }
      .flowOn(context = Dispatchers.Default)

  @OptIn(ExperimentalCoroutinesApi::class)
  @Composable
  fun uiModel(): EditNoteUiModel {
    var editNoteUiModel by
      remember(key1 = Unit) { mutableStateOf(value = EditNoteUiModel.defaultOrEmpty) }

    // Receives the State from the StateMachine
    LaunchedEffect(key1 = Unit) {
      val editNoteStateMachine = editNoteStateMachineFactory.launchIn(this)

      launch {
        editNoteStateMachine.state
          .onStart { emit(value = EditNoteStateMachineFactory.defaultEditNoteState) }
          .filter { editNoteState ->
            editNoteState.noteEntity != null &&
              editNoteState.title.isNotEmpty() &&
              editNoteState.content.isNotEmpty()
          }
          .mapLatest { editNoteState -> editNoteState.toEditNoteUiModel() }
          .cancellable()
          .distinctUntilChanged()
          .catch { throwable ->
            if (throwable is CancellationException) throw throwable
            // else can can be something like page level error etc.
          }
          .flowOn(context = Dispatchers.Default)
          // Not in flowOn's context: writing Compose state there can deadlock with a recomposition
          .collectLatest { mappedEditNoteUiModel ->
            editNoteUiModel = mappedEditNoteUiModel
          }
      }

      // Send the Events to the State Machine through Actions
      launch {
        actions.collect { editNoteAction ->
          editNoteStateMachine.dispatch(editNoteAction)
        }
      }
    }

    return editNoteUiModel
  }

  fun dispatchAction(action: EditNoteAction) {
    actions.tryEmit(value = action)
  }
}

private fun EditNoteState.toEditNoteUiModel() =
  EditNoteUiModel(
    title = title,
    content = content,
    noteEntity = noteEntity?.toNoteEntityUi(),
    saved = saved,
    editEnable = mode == Mode.EditMode,
    isReaderMode = mode == Mode.ReaderMode,
  )

private fun NoteEntity.toNoteEntityUi() =
  NoteEntityUi(
    id = id,
    title = title,
    content = content,
    createdAt = createdAt,
    lastEditedAt = lastEditedAt,
    uuid = uuid,
    synced = synced,
    markAsDeleted = markAsDeleted,
  )

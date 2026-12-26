package com.dhimandasgupta.notemark.features.addnote

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.cancellable
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
@Immutable
data class AddNoteUiModel(
  val title: String,
  val content: String,
  val saved: Boolean? = null,
) {
  companion object {
    val defaultOrEmpty =
      AddNoteUiModel(
        title = "",
        content = "",
        saved = null,
      )
  }
}

@Inject
@Stable
class AddNotePresenter(private val addNoteStateMachineFactory: AddNoteStateMachineFactory) {
  private val actions = MutableSharedFlow<AddNoteAction>(extraBufferCapacity = 10)

  @OptIn(ExperimentalCoroutinesApi::class)
  @Composable
  fun uiModel(): AddNoteUiModel {
    var addNoteUiModel by
      remember(key1 = Unit) { mutableStateOf(value = AddNoteUiModel.defaultOrEmpty) }

    // Receives the State from the StateMachine
    LaunchedEffect(key1 = Unit) {
      val addNoteStateMachine = addNoteStateMachineFactory.launchIn(this)

      launch {
        addNoteStateMachine.state
          .onStart { emit(value = AddNoteStateMachineFactory.defaultAddNoteState) }
          .mapLatest { addNoteState -> addNoteState.toAddNoteUiModel() }
          .cancellable()
          .catch { throwable ->
            if (throwable is CancellationException) throw throwable
            // else can can be something like page level error etc.
          }
          .flowOn(context = Dispatchers.Default)
          // Not in flowOn's context: writing Compose state there can deadlock with a recomposition
          .collectLatest { mappedAddNoteUiModel ->
            addNoteUiModel = mappedAddNoteUiModel
          }
      }

      // Send the Events to the State Machine through Actions
      launch {
        actions.collect { editNoteAction ->
          addNoteStateMachine.dispatch(editNoteAction)
        }
      }
    }

    return addNoteUiModel
  }

  fun dispatchAction(action: AddNoteAction) {
    actions.tryEmit(value = action)
  }
}

private fun AddNoteState.toAddNoteUiModel() =
  AddNoteUiModel(
    title = title,
    content = content,
    saved = saved,
  )

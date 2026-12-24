package com.dhimandasgupta.notemark.features.editnote

import androidx.compose.runtime.Immutable
import com.dhimandasgupta.notemark.common.extensions.kotlin.getCurrentIso8601Timestamp
import com.dhimandasgupta.notemark.data.repository.NoteMarkRepository
import com.dhimandasgupta.notemark.database.NoteEntity
import com.freeletics.flowredux2.FlowReduxStateMachineFactory as StateMachineFactory
import com.freeletics.flowredux2.initializeWith
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import kotlin.uuid.ExperimentalUuidApi
import kotlinx.coroutines.ExperimentalCoroutinesApi

@Immutable
data class EditNoteState(
  val title: String,
  val content: String,
  val noteEntity: NoteEntity? = null,
  val saved: Boolean? = null,
  val mode: Mode = Mode.ViewMode,
)

@Immutable
sealed interface Mode {
  data object ViewMode : Mode

  data object EditMode : Mode

  data object ReaderMode : Mode
}

sealed interface EditNoteAction {
  data class UpdateNote(val noteEntity: NoteEntity) : EditNoteAction

  data class UpdateTitle(val title: String) : EditNoteAction

  data class UpdateContent(val content: String) : EditNoteAction

  data class ModeChange(val mode: Mode) : EditNoteAction

  /** Shows the note [uuid] in [mode], loading it first if another note is open. */
  data class OpenNote(val uuid: String, val mode: Mode) : EditNoteAction

  data object Save : EditNoteAction
}

@AssistedInject
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalUuidApi::class)
class EditNoteStateMachineFactory(
  val noteMarkRepository: NoteMarkRepository,
  @Assisted val noteId: String,
) : StateMachineFactory<EditNoteState, EditNoteAction>() {
  init {
    spec {
      initializeWith { defaultEditNoteState }

      inState<EditNoteState> {
        onEnter {
          noteMarkRepository.getNoteByUUID(uuid = noteId)?.let { noteEntity ->
            mutate {
              copy(
                title = noteEntity.title,
                content = noteEntity.content,
                noteEntity = noteEntity,
              )
            }
          } ?: noChange()
        }
        on<EditNoteAction.UpdateNote> { action ->
          mutate { copy(noteEntity = action.noteEntity) }
        }
        on<EditNoteAction.UpdateTitle> { action ->
          mutate { copy(title = action.title) }
        }
        on<EditNoteAction.UpdateContent> { action ->
          mutate { copy(content = action.content) }
        }
        on<EditNoteAction.Save> { _ ->
          snapshot.noteEntity?.let { noteEntity ->
            if (snapshot.title.trim().isEmpty()) return@on noChange()
            if (snapshot.content.trim().isEmpty()) return@on noChange()

            val updatedNote =
              noteMarkRepository.updateLocalNote(
                title = snapshot.title.trim(),
                content = snapshot.content.trim(),
                lastEditedAt = getCurrentIso8601Timestamp(),
                noteEntity = noteEntity.copy(synced = false),
              )

            updatedNote?.let {
              return@on mutate { copy(saved = true) }
            }
          }

          noChange()
        }
        on<EditNoteAction.ModeChange> { action ->
          mutate { copy(mode = action.mode) }
        }
        on<EditNoteAction.OpenNote> { action ->
          // Only the mode changes for the note that is already open, so an unsaved draft is kept.
          if (snapshot.noteEntity?.uuid == action.uuid) {
            return@on mutate { copy(mode = action.mode) }
          }

          noteMarkRepository.getNoteByUUID(uuid = action.uuid)?.let { noteEntity ->
            mutate {
              copy(
                title = noteEntity.title,
                content = noteEntity.content,
                noteEntity = noteEntity,
                saved = null,
                mode = action.mode,
              )
            }
          } ?: noChange()
        }
      }
    }
  }

  companion object Companion {
    val defaultEditNoteState =
      EditNoteState(
        title = "",
        content = "",
        noteEntity = null,
        saved = null,
        mode = Mode.ViewMode,
      )
  }
}

@AssistedFactory
interface EditNoteStateMachineFactoryBuilder {
  fun create(noteId: String): EditNoteStateMachineFactory
}

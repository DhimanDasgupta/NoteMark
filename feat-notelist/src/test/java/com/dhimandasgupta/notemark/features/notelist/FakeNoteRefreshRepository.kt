package com.dhimandasgupta.notemark.features.notelist

import com.dhimandasgupta.notemark.data.repository.NoteRefreshRepository
import kotlinx.coroutines.CompletableDeferred

/** Counts refreshes. Set [gate] to hold a refresh open until the test completes it. */
class FakeNoteRefreshRepository(private val result: Boolean = true) : NoteRefreshRepository {
  var refreshCount = 0
  var gate: CompletableDeferred<Unit>? = null

  override suspend fun refreshNotes(): Boolean {
    refreshCount++
    gate?.await()
    return result
  }
}

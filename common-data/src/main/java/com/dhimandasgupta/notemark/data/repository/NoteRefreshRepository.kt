package com.dhimandasgupta.notemark.data.repository

/**
 * Pulls the server's notes into the local table on demand, for example when the note list opens or
 * the user pulls to refresh. Local changes are kept and uploading them stays with the sync worker.
 */
interface NoteRefreshRepository {
  /** Returns false when the server could not be reached or the merge failed. */
  suspend fun refreshNotes(): Boolean
}

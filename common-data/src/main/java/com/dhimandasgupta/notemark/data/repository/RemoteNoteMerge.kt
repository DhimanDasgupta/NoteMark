package com.dhimandasgupta.notemark.data.repository

import com.dhimandasgupta.notemark.common.extensions.kotlin.isIsoTimestampAfter
import com.dhimandasgupta.notemark.data.remote.model.Note
import com.dhimandasgupta.notemark.database.NoteEntity

/**
 * Applies new, newer and deleted server notes to the local table, against the [localNotes] snapshot
 * the caller read.
 *
 * Local changes are never lost: a server note only replaces a local one when its `lastEditedAt` is
 * newer, notes marked as deleted are left for the delete step of the sync, and only notes that were
 * synced before are removed when the server no longer has them. Every write also checks that the
 * row's `lastEditedAt` still matches the snapshot, so an edit made meanwhile is kept.
 */
suspend fun NoteMarkRepository.mergeRemoteNotes(
  remoteNotes: Map<String, Note>,
  localNotes: List<NoteEntity>,
) {
  val localNotesByUuid = localNotes.associateBy { note -> note.uuid }

  insertRemoteNotesIfMissing(
    remoteNotes = remoteNotes.values.filter { note -> note.uuid !in localNotesByUuid }
  )

  remoteNotes.values.forEach { remoteNote ->
    val localNote = localNotesByUuid[remoteNote.uuid] ?: return@forEach
    if (localNote.markAsDeleted) return@forEach
    if (isIsoTimestampAfter(first = remoteNote.lastEditedAt, second = localNote.lastEditedAt)) {
      replaceWithRemoteNote(
        remoteNote = remoteNote,
        expectedLastEditedAt = localNote.lastEditedAt,
      )
    }
  }

  // A note that was synced before but is gone from the server was deleted on another device.
  localNotes
    .asSequence()
    .filter { note -> note.synced && !note.markAsDeleted && note.uuid !in remoteNotes }
    .forEach { note ->
      deleteSyncedNoteIfUnchanged(
        uuid = note.uuid,
        lastEditedAt = note.lastEditedAt,
      )
    }
}

/** [mergeRemoteNotes] against a fresh snapshot of every local note. */
suspend fun NoteMarkRepository.mergeRemoteNotes(remoteNotes: List<Note>) =
  mergeRemoteNotes(
    remoteNotes = remoteNotes.associateBy { note -> note.uuid },
    localNotes = getAllNotesForSync(),
  )

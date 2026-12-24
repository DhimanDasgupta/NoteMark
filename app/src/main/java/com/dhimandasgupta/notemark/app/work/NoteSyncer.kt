package com.dhimandasgupta.notemark.app.work

import com.dhimandasgupta.notemark.common.extensions.kotlin.getCurrentIso8601Timestamp
import com.dhimandasgupta.notemark.data.remote.api.AuthenticationException
import com.dhimandasgupta.notemark.data.repository.NoteMarkRepository
import com.dhimandasgupta.notemark.data.repository.SyncRepository
import com.dhimandasgupta.notemark.data.repository.UserRepository
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex

enum class SyncOutcome {
  /** Everything synced, or another sync was already running. */
  Success,

  /** Something failed that may succeed later, such as the network or a single note. */
  Retry,

  /** The user is no longer authenticated; retrying won't help. */
  Failure,
}

/**
 * Two-way sync of the notes table with the server.
 *
 * The sync reads the server list and a snapshot of every local row once, then works from those. The
 * local writes it makes only apply while the row's `lastEditedAt` still matches the snapshot, so a
 * note edited while the sync runs keeps the edit and stays unsynced for the next run. When a note
 * was changed on both sides, the newer `lastEditedAt` wins.
 */
@Inject
class NoteSyncer(
  private val noteMarkRepository: NoteMarkRepository,
  private val syncRepository: SyncRepository,
  private val userRepository: UserRepository,
) {
  private val syncMutex = Mutex()

  suspend fun sync(): SyncOutcome {
    // The one-time and periodic workers are separate WorkManager jobs; only one may sync at a time.
    if (!syncMutex.tryLock()) return SyncOutcome.Success
    syncRepository.saveSyncing(true)
    return try {
      syncLocked()
    } catch (_: Exception) {
      currentCoroutineContext().ensureActive()
      SyncOutcome.Retry
    } finally {
      syncRepository.saveSyncing(false)
      syncMutex.unlock()
    }
  }

  private suspend fun syncLocked(): SyncOutcome {
    val remoteNotes =
      noteMarkRepository
        .getRemoteNotes()
        .getOrElse { throwable ->
          currentCoroutineContext().ensureActive()
          if (throwable is AuthenticationException) {
            userRepository.deleteUser()
            return SyncOutcome.Failure
          }
          return SyncOutcome.Retry
        }
        .notes
        .associateBy { note -> note.uuid }
    val localNotes = noteMarkRepository.getAllNotesForSync()

    val deletesSucceeded =
      noteMarkRepository.pushDeletes(localNotes = localNotes, remoteNotes = remoteNotes)
    val uploadsSucceeded =
      noteMarkRepository.pushChanges(localNotes = localNotes, remoteNotes = remoteNotes)
    noteMarkRepository.mergeRemoteNotes(remoteNotes = remoteNotes, localNotes = localNotes)

    if (!deletesSucceeded || !uploadsSucceeded) return SyncOutcome.Retry

    val syncedAt = getCurrentIso8601Timestamp()
    syncRepository.saveLastUploadedTime(uploadedTime = syncedAt)
    syncRepository.saveLastDownloadedTime(downLoadedTime = syncedAt)
    return SyncOutcome.Success
  }
}

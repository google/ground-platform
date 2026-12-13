/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.openforis.collectone.app.data.sync

import co.touchlab.kermit.Logger
import com.squareup.wire.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.openforis.collectone.app.data.datasource.local.store.LocalStore
import org.openforis.collectone.app.data.datasource.local.store.LocalStoreTransaction
import org.openforis.collectone.app.data.datasource.local.store.OutboxState
import org.openforis.collectone.app.data.datasource.remote.GrpcSyncDataSource
import org.openforis.collectone.app.data.error.toDomainError
import org.openforis.collectone.app.data.mapper.toKotlinInstant
import org.openforis.collectone.app.data.sync.media.MediaUploader
import org.openforis.collectone.app.domain.repository.ConnectivityRepository

private val log = Logger.withTag("SyncCoordinator")

/**
 * Schedules the sync engine (`docs/technical/sync-engine.md`): one single-flight loop that drains
 * the outbox ([OutboxDrainer]) and then pulls remote changes
 * ([GrpcSyncDataSource.pullIncrementalCatchUp] or targeted per-survey scopes), so the client's own
 * writes come back with their authoritative server versions.
 *
 * Syncs run when the outbox gets sendable mutations (after their debounce or backoff), when the
 * device comes back online or the app returns to the foreground (both skip any backoff:
 * [retryNow]), after a failed sync (with capped exponential backoff, [RetryBackoff]), on
 * [requestSync] / [requestScopedSync], and, while [setForeground] is on, on a polling timer
 * ([pollIntervalMillis]: about 10 seconds in collaborative views or while the survey list is open,
 * and 60 seconds otherwise unless [setPushSubscriptionsActive] is enabled on mobile). Nothing runs
 * while offline or while [canSync] is false (signed out).
 *
 * To keep the number of calls proportional to what's on screen:
 * - Polls in a collaborative view with a [setFocusedSurvey] catch up only that survey's data (plus
 *   the cheap account-wide scopes), not the entities and submissions of every survey.
 * - Coming online, returning to the foreground, and idle polls skip the pull when a full pull (or
 *   the initial seed) finished less than [MIN_FULL_PULL_INTERVAL_MS] ago and nothing was sent.
 */
class SyncCoordinator(
  private val store: LocalStore,
  private val syncDataSource: GrpcSyncDataSource,
  private val drainer: OutboxDrainer,
  private val connectivity: ConnectivityRepository,
  private val scope: CoroutineScope,
  private val clock: Clock = Clock.System,
  /** How long to wait before retrying after syncs failed `n` times in a row while online. */
  private val retryBackoff: RetryBackoff = RetryBackoff(),
  /**
   * Whether there is an account to sync for. While false (signed out of a real account), requested
   * syncs wait instead of calling the server without credentials.
   */
  private val canSync: () -> Boolean = { true },
  /**
   * Uploads the media of submissions, started after each drain; null where the device keeps none.
   */
  private val mediaUploader: MediaUploader? = null,
) {
  private val mutex = Mutex()
  private val pendingSync = MutableStateFlow(PendingSyncState())
  private val triggers = Channel<Unit>(Channel.CONFLATED)
  private val foreground = MutableStateFlow(false)
  private val collaborative = MutableStateFlow(false)
  private val surveyListOpen = MutableStateFlow(false)
  private val pushSubscriptionsActive = MutableStateFlow(false)
  private val focusedSurveyId = MutableStateFlow<String?>(null)
  private val mutableActivity = MutableStateFlow(SyncActivity())
  private val activeJobs = MutableStateFlow<List<Job>>(emptyList())
  private val scheduleState = MutableStateFlow(ScheduleState())
  private val mediaUploads = MutableStateFlow<Job?>(null)

  /** Active initial sync deferred shared by concurrent [runInitialSync] callers. */
  private val inFlightInitialSync = MutableStateFlow<CompletableDeferred<Unit>?>(null)

  /** Current sync activity. */
  val activity: StateFlow<SyncActivity> = mutableActivity.asStateFlow()

  /**
   * Poll interval for the current view: shorter while a collaborative view or the survey list is
   * visible.
   */
  fun pollIntervalMillis(): Long =
    if (collaborative.value || surveyListOpen.value) COLLABORATIVE_POLL_MS else IDLE_POLL_MS

  /**
   * Whether foreground timer polling should run right now. When [pushSubscriptionsActive] is true
   * (mobile with FCM topic subscriptions enabled), the 60-second idle foreground poll is suppressed
   * because `survey_<id>_def` and `survey_<id>_entities` topic tickles wake the sync engine
   * directly; collaborative views and the open Download survey catalog continue polling every 10s.
   */
  fun shouldPollInForeground(): Boolean =
    foreground.value &&
      (!pushSubscriptionsActive.value || collaborative.value || surveyListOpen.value)

  /** Starts the sync loop, outbox watcher, connectivity watcher, and foreground polling. */
  fun start() {
    if (activeJobs.value.isNotEmpty()) return
    val launched =
      listOf(
        scope.launch(start = CoroutineStart.LAZY) { for (ignored in triggers) runSync() },
        scope.launch(start = CoroutineStart.LAZY) { watchOutbox() },
        scope.launch(start = CoroutineStart.LAZY) {
          connectivity.observeIsOnline().collectLatest { online -> if (online) retryNow() }
        },
        scope.launch(start = CoroutineStart.LAZY) { pollWhileForeground() },
      )
    if (!activeJobs.compareAndSet(emptyList(), launched)) {
      launched.forEach { it.cancel() }
      return
    }
    launched.forEach { it.start() }
  }

  /**
   * Stops all sync activity and forgets the requested syncs, the retry backoff, and [activity]
   * (including its last error), so nothing of the account that was syncing is reported once it is
   * gone. A sync in flight is cancelled without recording an error. [start] starts it again.
   */
  fun stop() {
    stopJobs()
  }

  /**
   * [stop], then waits for the sync it cancelled to end, so that sync no longer writes to the store
   * once this returns.
   */
  suspend fun stopAndJoin() {
    stopJobs().joinAll()
  }

  private fun stopJobs(): List<Job> {
    // An upload in flight belongs to the previous account; leave its file on the device.
    val stopping =
      activeJobs.getAndUpdate { emptyList() } + listOfNotNull(mediaUploads.getAndUpdate { null })
    stopping.forEach { it.cancel() }
    val previousSchedule = scheduleState.getAndUpdate { current ->
      ScheduleState(
        lifecycleEpoch = current.lifecycleEpoch + 1,
        backoffEpoch = current.backoffEpoch + 1,
      )
    }
    previousSchedule.retryJob?.cancel()
    previousSchedule.nextAttemptJob?.cancel()
    pendingSync.value = PendingSyncState()
    mutableActivity.value = SyncActivity()
    return stopping
  }

  /** Asks for a full incremental sync soon. Requests made while one is running coalesce. */
  fun requestSync() {
    pendingSync.update { it.withFullSync() }
    triggers.trySend(Unit)
  }

  /**
   * Asks for a full incremental sync that is skipped when a full pull finished less than
   * [MIN_FULL_PULL_INTERVAL_MS] ago and the outbox had nothing to send.
   */
  private fun requestCatchUpSync() {
    pendingSync.update { it.withCatchUpSync() }
    triggers.trySend(Unit)
  }

  /** Asks for a poll: only the focused survey's data in a collaborative view, else a catch-up. */
  private fun requestPollSync() {
    val focused = focusedSurveyId.value
    if (collaborative.value && focused != null) {
      pendingSync.update { it.withFocusedSync(focused) }
      triggers.trySend(Unit)
    } else {
      requestCatchUpSync()
    }
  }

  /**
   * Asks for a targeted per-survey sync triggered by an FCM topic tickle (`survey_<id>_def` or
   * `survey_<id>_entities`). Coalesces with other pending requests when a sync is already in
   * flight.
   */
  fun requestScopedSync(
    surveyId: String,
    scope: SurveySyncScope,
    minRecordVersion: Long? = null,
  ) {
    if (surveyId.isBlank()) return
    pendingSync.update { it.withScopedSync(surveyId, scope, minRecordVersion) }
    triggers.trySend(Unit)
  }

  /**
   * Whether FCM push topic subscriptions (`survey_<id>_def`, `survey_<id>_entities`) are active.
   * When true, idle 60-second foreground polling is suppressed outside collaborative views and the
   * survey catalog.
   */
  fun setPushSubscriptionsActive(active: Boolean) {
    pushSubscriptionsActive.value = active
  }

  /** Whether the app is in the foreground; polling only runs in the foreground. */
  fun setForeground(isForeground: Boolean) {
    val wasForeground = foreground.getAndUpdate { isForeground }
    if (isForeground && !wasForeground) retryNow()
  }

  /**
   * Syncs now without waiting out any backoff: mutations whose sends failed become sendable again
   * and earlier sync failures are forgotten. Runs when the device comes back online and when the
   * app returns to the foreground (on the web, when the tab becomes visible), where the server is
   * likely reachable again, and when the user asks to retry. With [fullSync] it always pulls;
   * otherwise the pull is skipped when one finished moments ago and nothing was sent.
   */
  fun retryNow(fullSync: Boolean = false) {
    resetRetryBackoff()
    scope.launch {
      store.transaction { clearSendBackoff() }
      if (fullSync) requestSync() else requestCatchUpSync()
    }
  }

  /**
   * The survey on screen (for example the web dashboard's or survey editor's), or null. Polls in a
   * collaborative view catch up only its data; focusing another survey there catches it up now.
   */
  fun setFocusedSurvey(surveyId: String?) {
    val focused = surveyId?.takeIf { it.isNotBlank() }
    val previous = focusedSurveyId.getAndUpdate { focused }
    if (focused != null && focused != previous && collaborative.value) {
      pendingSync.update { it.withFocusedSync(focused) }
      triggers.trySend(Unit)
    }
  }

  /** Whether a collaborative view (survey editor, live data table) is visible. */
  fun setCollaborativeView(isCollaborative: Boolean) {
    collaborative.value = isCollaborative
  }

  /**
   * Whether the survey list is visible. With a data source that syncs only downloaded surveys, the
   * list is caught up only while it's open, starting with a sync as soon as it opens.
   */
  fun setSurveyListOpen(isOpen: Boolean) {
    val wasOpen = surveyListOpen.getAndUpdate { isOpen }
    syncDataSource.setSurveyListOpen(isOpen)
    if (isOpen && !wasOpen) requestSync()
  }

  /**
   * Runs the initial sync serialized against all coordinator syncs behind [mutex] (single-flight).
   * Concurrent callers invoked while an initial sync is already in flight wait for and share the
   * active sync's outcome instead of issuing duplicate initial pulls.
   */
  suspend fun runInitialSync(initialSync: suspend () -> Unit) {
    val mine = CompletableDeferred<Unit>()
    val existing = inFlightInitialSync.getAndUpdate { current -> current ?: mine }
    if (existing != null) {
      existing.await()
      return
    }
    val result =
      try {
        runCatching { mutex.withLock { initialSync() } }
      } finally {
        inFlightInitialSync.compareAndSet(mine, null)
      }
    val failure = result.exceptionOrNull()
    if (failure != null) {
      if (failure is CancellationException) mine.cancel(failure)
      else mine.completeExceptionally(failure)
      throw failure
    }
    mine.complete(Unit)
  }

  /** Drains the outbox and pulls all remote changes now, unless offline. Single-flight. */
  suspend fun syncNow() {
    pendingSync.update { it.withFullSync() }
    executePendingSync()
  }

  /**
   * Runs a targeted per-survey sync immediately (used by background push workers as well as tests),
   * draining the outbox first and pulling only [scope] for [surveyId] unless a full sync was also
   * queued.
   */
  suspend fun syncScopedNow(
    surveyId: String,
    scope: SurveySyncScope,
    minRecordVersion: Long? = null,
  ) {
    if (surveyId.isBlank()) return
    pendingSync.update { it.withScopedSync(surveyId, scope, minRecordVersion) }
    executePendingSync()
  }

  private suspend fun runSync() {
    executePendingSync()
  }

  private suspend fun executePendingSync() {
    if (!connectivity.isOnline() || !canSync()) return
    mutex.withLock {
      if (!connectivity.isOnline() || !canSync()) return
      val syncEpoch = scheduleState.value.lifecycleEpoch
      val drainedPending = pendingSync.getAndUpdate { PendingSyncState() }
      if (drainedPending == PendingSyncState()) return
      mutableActivity.update { it.copy(isSyncing = true) }
      // Only sends count as saving: a poll or catch-up that finds every mutation waiting
      // (debounced, backing off, or behind one that is) sends nothing, however long its pull
      // takes.
      val markSending = {
        if (scheduleState.value.lifecycleEpoch == syncEpoch) {
          mutableActivity.update { it.copy(isSending = true) }
        }
      }
      try {
        var drained = drainer.drain(onSend = markSending)
        // A stale base is resent after the pull below, so the save isn't over until then.
        if (!drained.needsPull) mutableActivity.update { it.copy(isSending = false) }
        uploadImpactEvents()
        startMediaUploads(syncEpoch)
        pullRemoteChanges(drainedPending, drained)
        if (drained.needsPull) {
          store.transaction { clearSendBackoff() }
          drained = drainer.drain(onSend = markSending)
        }
        completeSyncSuccess(drained, syncEpoch)
      } catch (e: CancellationException) {
        // A sync cancelled mid-send (the engine stopping) must not leave the status indicators on.
        mutableActivity.update { it.copy(isSyncing = false, isSending = false) }
        throw e
      } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // Sync boundary handles heterogeneous KMP transport/storage failures uniformly.
        handleSyncFailure(e, syncEpoch)
      }
    }
  }

  private suspend fun pullRemoteChanges(drainedPending: PendingSyncState, drained: DrainResult) {
    val runFull =
      drainedPending.fullSync ||
        drained.needsPull ||
        drained.sent > 0 ||
        (drainedPending.catchUpSync && !pulledRecently())
    if (runFull) {
      syncDataSource.pullIncrementalCatchUp(store)
      drainer.pullCompleted()
      return
    }
    for ((sid, minVersion) in drainedPending.defSyncs) {
      syncDataSource.pullSurveyDefinitionCatchUp(store, sid, minVersion)
    }
    for (sid in drainedPending.entitySyncs) {
      syncDataSource.pullSurveyEntitiesCatchUp(store, sid)
    }
    for (sid in drainedPending.focusedSyncs) {
      syncDataSource.pullIncrementalCatchUp(store, surveyId = sid)
    }
  }

  private fun completeSyncSuccess(drained: DrainResult, syncEpoch: Long) {
    if (scheduleState.value.lifecycleEpoch != syncEpoch) {
      mutableActivity.update { it.copy(isSyncing = false, isSending = false) }
      return
    }
    scheduleNextAttempt(drained.nextAttemptAt, syncEpoch)
    resetRetryBackoff()
    mutableActivity.value =
      SyncActivity(
        isSyncing = false,
        isSending = false,
        lastError = null,
        lastSyncedAt = clock.now(),
      )
  }

  private suspend fun handleSyncFailure(e: Exception, syncEpoch: Long) {
    mutableActivity.update { it.copy(isSyncing = false, isSending = false) }
    // A sync stopped mid-call ([stop]) can fail with the call's own error: not one to report.
    currentCoroutineContext().ensureActive()
    if (scheduleState.value.lifecycleEpoch != syncEpoch) return
    if (canSync()) {
      log.w { "Sync failed: $e" }
      mutableActivity.update { it.copy(lastError = e.toDomainError()) }
      scheduleRetry(syncEpoch)
    } else {
      // The account went away mid-sync (signing out), so its calls lost their credentials:
      // nothing to report to whoever signs in next, and nothing to retry.
      log.i { "Sync ended by signing out: $e" }
    }
  }

  /** Wakes the loop at [at], replacing the previous wake-up; none when [at] is null. */
  private fun scheduleNextAttempt(at: Instant?, expectedLifecycleEpoch: Long) {
    if (at == null) {
      val previous = scheduleState.getAndUpdate { current ->
        if (current.lifecycleEpoch != expectedLifecycleEpoch) current
        else current.copy(nextAttemptJob = null)
      }
      if (previous.lifecycleEpoch == expectedLifecycleEpoch) {
        previous.nextAttemptJob?.cancel()
      }
      return
    }
    val newJob =
      scope.launch(start = CoroutineStart.LAZY) {
        delay(at.toKotlinInstant() - clock.now())
        requestSync()
      }
    var kept = false
    val previous = scheduleState.getAndUpdate { current ->
      if (current.lifecycleEpoch == expectedLifecycleEpoch) {
        kept = true
        current.copy(nextAttemptJob = newJob)
      } else {
        kept = false
        current
      }
    }
    if (kept) {
      previous.nextAttemptJob?.cancel()
      newJob.start()
    } else {
      newJob.cancel()
    }
  }

  /**
   * Retries after a failed sync with [retryBackoff], so syncs keep failing at a falling rate while
   * the server is unreachable and resume within a minute once it's back. Retries do nothing while
   * offline; coming back online syncs right away instead.
   */
  private fun scheduleRetry(expectedLifecycleEpoch: Long) {
    var failures = 0
    var expectedBackoffEpoch = 0L
    var installed = false
    val previous = scheduleState.getAndUpdate { current ->
      if (current.lifecycleEpoch != expectedLifecycleEpoch) {
        installed = false
        current
      } else {
        installed = true
        failures = current.consecutiveFailures + 1
        expectedBackoffEpoch = current.backoffEpoch
        current.copy(consecutiveFailures = failures, retryJob = null)
      }
    }
    if (!installed) return
    previous.retryJob?.cancel()
    val waitMillis = retryBackoff.delayMillis(failures)
    val newJob =
      scope.launch(start = CoroutineStart.LAZY) {
        delay(waitMillis)
        requestSync()
      }
    var kept = false
    scheduleState.update { current ->
      val sameEpoch =
        current.lifecycleEpoch == expectedLifecycleEpoch &&
          current.backoffEpoch == expectedBackoffEpoch
      val slotOpen = current.consecutiveFailures == failures && current.retryJob == null
      if (sameEpoch && slotOpen) {
        kept = true
        current.copy(retryJob = newJob)
      } else {
        kept = false
        current
      }
    }
    if (kept) newJob.start() else newJob.cancel()
  }

  /** Forgets earlier failures, so the next failure retries after the shortest wait again. */
  private fun resetRetryBackoff() {
    val previous = scheduleState.getAndUpdate { current ->
      current.copy(
        consecutiveFailures = 0,
        backoffEpoch = current.backoffEpoch + 1,
        retryJob = null,
      )
    }
    previous.retryJob?.cancel()
  }

  /**
   * Requests a sync whenever the outbox has sendable mutations, waiting for the earliest scope's
   * debounce or backoff time first.
   */
  private suspend fun watchOutbox() {
    combine(store.observeOutbox(), connectivity.observeIsOnline()) { outbox, online ->
        outbox to online
      }
      .collectLatest { (outbox, online) ->
        if (!online) return@collectLatest
        val sendableScopes =
          outbox
            .filter { it.state != OutboxState.REJECTED }
            .groupBy { it.target.scope }
            .values
            .filter { mutations ->
              mutations.none { it.state == OutboxState.IN_FLIGHT } &&
                mutations.any {
                  it.state == OutboxState.QUEUED || it.state == OutboxState.RETRYING
                }
            }
        if (sendableScopes.isEmpty()) return@collectLatest
        val scopeWaitTimes = sendableScopes.map { mutations ->
          mutations.mapNotNull { it.notBefore }.maxWithOrNull(InstantOrder)
        }
        val earliest =
          if (scopeWaitTimes.any { it == null }) null
          else scopeWaitTimes.filterNotNull().minWithOrNull(InstantOrder)
        val waitMillis =
          earliest?.let { (it.toKotlinInstant() - clock.now()).inWholeMilliseconds }
            ?: ENQUEUE_DELAY_MS
        delay(waitMillis.coerceAtLeast(ENQUEUE_DELAY_MS))
        requestSync()
      }
  }

  private suspend fun pollWhileForeground() {
    combine(
        foreground,
        collaborative,
        surveyListOpen,
        pushSubscriptionsActive,
      ) { isFg, isCollab, isListOpen, isPush ->
        isFg && (!isPush || isCollab || isListOpen)
      }
      .collectLatest { shouldPoll ->
        while (shouldPoll) {
          delay(pollIntervalMillis())
          requestPollSync()
        }
      }
  }

  /**
   * Whether a full pull (or the initial seed) finished less than [MIN_FULL_PULL_INTERVAL_MS] ago.
   */
  private fun pulledRecently(): Boolean =
    syncDataSource.timeSinceLastFullPull()?.let { it < MIN_FULL_PULL_INTERVAL_MS.milliseconds } ==
      true

  /** Makes mutations waiting out a failed send's backoff sendable now (debounces still apply). */
  private fun LocalStoreTransaction.clearSendBackoff() {
    val outbox = outbox()
    if (outbox.any { it.state == OutboxState.RETRYING && it.notBefore != null }) {
      putOutbox(
        outbox.map { if (it.state == OutboxState.RETRYING) it.copy(notBefore = null) else it }
      )
    }
  }

  /**
   * Uploads the media of submissions that is waiting, unless an upload run is already going. It
   * runs beside the sync, not inside it: a long video takes minutes, and edits must keep syncing
   * meanwhile. A run that the app's process doesn't outlive is picked up by the next sync.
   */
  private fun startMediaUploads(syncEpoch: Long) {
    val uploader = mediaUploader ?: return
    val running = mediaUploads.value
    if (running?.isActive == true || scheduleState.value.lifecycleEpoch != syncEpoch) return
    val job = scope.launch(start = CoroutineStart.LAZY) { uploader.uploadPending() }
    if (mediaUploads.compareAndSet(running, job)) job.start() else job.cancel()
  }

  /**
   * Sends impact events recorded on this device, then marks them uploaded. Best effort: when the
   * upload fails, the events stay as they are and the next sync sends them again, so a failure here
   * never keeps the sync from pulling remote changes. An outage or a sign-in problem fails the pull
   * that follows too, which reports it and backs off as usual.
   */
  private suspend fun uploadImpactEvents() {
    val pending = store.transaction { impactEvents().filter { !it.isUploaded } }
    if (pending.isEmpty()) return
    try {
      syncDataSource.pushImpactEvents(pending)
    } catch (e: CancellationException) {
      throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
      // Best-effort telemetry upload; any KMP transport failure retries on the next sync.
      log.w(e) { "Couldn't upload ${pending.size} impact event(s); retrying on the next sync" }
      return
    }
    val ids = pending.map { it.id }.toSet()
    store.transaction {
      putImpactEvents(impactEvents().map { if (it.id in ids) it.copy(isUploaded = true) else it })
    }
  }

  companion object {
    const val COLLABORATIVE_POLL_MS = 10_000L
    const val IDLE_POLL_MS = 60_000L

    /**
     * How recent a full pull must be for coming online, returning to the foreground, or an idle
     * poll to skip pulling again (for example right after the initial seed).
     */
    const val MIN_FULL_PULL_INTERVAL_MS = 5_000L

    /** Short delay after an edit, so a burst of edits is sent together. */
    const val ENQUEUE_DELAY_MS = 300L
  }
}

/** Atomically updated backoff and timer state owned by [SyncCoordinator]. */
private data class ScheduleState(
  /** Syncs that failed in a row since the last one that succeeded. */
  val consecutiveFailures: Int = 0,
  /** Incremented on `stop` so an already-running sync cannot install stale timers or status. */
  val lifecycleEpoch: Long = 0L,
  /** Incremented on `stop` and `resetRetryBackoff` to discard stale retry timers. */
  val backoffEpoch: Long = 0L,
  /** Retries the last failed sync once its backoff expires. */
  val retryJob: Job? = null,
  /** Wakes the loop when the earliest debounced or backing-off mutation becomes sendable. */
  val nextAttemptJob: Job? = null,
)

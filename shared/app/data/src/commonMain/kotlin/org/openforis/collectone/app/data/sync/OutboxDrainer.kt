/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.data.sync

import co.touchlab.kermit.Logger
import com.squareup.wire.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
import org.openforis.collectone.app.client.grpc.GrpcWebException
import org.openforis.collectone.app.client.grpc.GrpcWebTransport
import org.openforis.collectone.app.client.grpc.diagnosticMessage
import org.openforis.collectone.app.data.datasource.local.store.LocalStore
import org.openforis.collectone.app.data.datasource.local.store.LocalStoreTransaction
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.datasource.local.store.OutboxState
import org.openforis.collectone.app.data.datasource.local.store.PendingMutation
import org.openforis.collectone.app.data.datasource.local.store.SurveyBase
import org.openforis.collectone.app.data.error.toDomainError
import org.openforis.collectone.app.data.mapper.toWireInstant
import org.openforis.collectone.app.domain.error.DomainError
import org.openforis.collectone.core.model.EntityPropertyKeys
import org.openforis.collectone.proto.data.GetAppliedMutationsRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.feedback.SubmitFeedbackRequest
import org.openforis.collectone.proto.library.MutateLibraryRequest
import org.openforis.collectone.proto.survey.MutateOrganizationRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest

private val log = Logger.withTag("OutboxDrainer")

/** Why sending a batch failed: [error] for the user, [detail] for logs and debugging. */
private data class OutboxFailure(val error: DomainError, val detail: String)

/**
 * This error as an outbox entry stores it: entries are persisted, so an unknown error keeps only
 * its raw detail ([PendingMutation.lastErrorDetail]), not its cause.
 */
private fun DomainError.withoutCause(): DomainError =
  if (this is DomainError.Unknown) DomainError.Unknown() else this

/** Outcome of one [OutboxDrainer.drain]. */
data class DrainResult(
  /** Number of mutations the server confirmed. */
  val sent: Int = 0,
  /** Number of mutations the server rejected permanently. */
  val rejected: Int = 0,
  /**
   * True when a send failed because a base was stale: pull and rebase, report the pull with
   * [OutboxDrainer.pullCompleted], and drain again.
   */
  val needsPull: Boolean = false,
  /** Earliest time a waiting (debounced or backing off) mutation becomes sendable. */
  val nextAttemptAt: Instant? = null,
)

/**
 * Sends outbox mutations to the user data service (`docs/technical/sync-engine.md`, "Outbox Drain"
 * and "Mutation Semantics"):
 * 1. Confirms mutations the server already applied (`GetAppliedMutations`), e.g. after a lost
 *    response, and drops them.
 * 2. Sends the remaining mutations in `client_seq` order per scope, batching contiguous mutations
 *    for the same RPC target, one batch at a time per scope. A scope whose next mutation is
 *    debounced or backing off waits, so order is preserved.
 * 3. On success, removes the batch and accepts the returned records as new bases ([Rebaser]). On
 *    failure, retries transient errors with exponential backoff, asks for a pull on stale bases,
 *    and rejects mutations the server refuses. A `FAILED_PRECONDITION` gets one pull and one retry:
 *    when it fails the same way after the pull ([pullCompleted]), it's a business rule (for example
 *    a closed survey), and the mutation is rejected as not editable. Other failures in between (an
 *    outage, a cancelled send) don't use up that retry.
 * 4. Gives mutations rejected by another app build one more try ("Rejected Mutations"): they go
 *    back in the queue before step 1, are renumbered above the server's watermark when it has
 *    passed them, and are sent in batches of their own.
 */
class OutboxDrainer(
  private val store: LocalStore,
  private val grpcClient: CollectOneGrpcClient,
  private val clock: Clock = Clock.System,
  private val maxBatchSize: Int = 100,
  /** How long a batch waits after its attempt number `n` failed with a transient error. */
  private val backoff: RetryBackoff = RetryBackoff(),
  /**
   * The running app build. Rejections are stamped with it, and mutations rejected by another build
   * get one automatic retry ([requeueRejectedByOtherBuilds]).
   */
  private val appBuild: String = RUNNING_APP_BUILD,
) {
  /**
   * IDs of mutations whose last send failed with `FAILED_PRECONDITION` and that still wait for a
   * pull. Kept in memory: after a restart, such a mutation gets one more pull and retry.
   */
  private val awaitingPull = mutableSetOf<String>()

  /**
   * IDs of mutations that failed with `FAILED_PRECONDITION` and have had a pull since. The same
   * failure again rejects them.
   */
  private val retryingAfterPull = mutableSetOf<String>()

  /**
   * Tells the drainer that a full pull finished after a drain reported [DrainResult.needsPull]:
   * mutations that failed with `FAILED_PRECONDITION` before it are now on fresh bases, so failing
   * that way again rejects them. Call it under the same lock as [drain].
   */
  fun pullCompleted() {
    retryingAfterPull += awaitingPull
    awaitingPull.clear()
  }

  /**
   * Sends everything sendable now and returns what happened. Mutations left `IN_FLIGHT` by an
   * interrupted drain (app killed mid-send) are made sendable again first; the server's applied-
   * mutation check then keeps them from being applied twice. Stops at the first batch of each scope
   * that can't be sent yet, so a later mutation never overtakes an earlier one. Callers serialize
   * drains (`SyncCoordinator` runs them under its lock).
   *
   * [onSend] runs before each batch is sent, so callers can tell a drain that sends from one that
   * finds nothing ready (every mutation debounced, backing off, or behind one that is).
   */
  suspend fun drain(onSend: () -> Unit = {}): DrainResult {
    resetInterruptedSends()
    retryRejectedByOtherBuilds()
    val watermarksKnown = confirmApplied()
    forgetPreconditionFailuresOfGoneMutations()
    refreshRetryingBaseRevisions()
    var result = DrainResult()
    val blockedScopes = mutableSetOf<String>()
    // Without the watermarks, a requeued mutation can't be told from a replay, and the server
    // would skip it: its scope waits for a drain that gets them.
    if (!watermarksKnown) blockedScopes += scopesAwaitingFirstResend()
    while (true) {
      val batch = nextBatch(blockedScopes) ?: break
      onSend()
      val outcome = send(batch)
      result =
        result.copy(
          sent = result.sent + outcome.sent,
          rejected = result.rejected + outcome.rejected,
          needsPull = result.needsPull || outcome.needsPull,
        )
      if (outcome.blocked) blockedScopes += batch.first().target.scope
    }
    return result.copy(nextAttemptAt = nextAttemptAt())
  }

  /** In-flight mutations left over from an interrupted send are sent again (they're idempotent). */
  private suspend fun resetInterruptedSends() = store.transaction {
    val outbox = outbox()
    if (outbox.any { it.state == OutboxState.IN_FLIGHT }) {
      putOutbox(
        outbox.map {
          if (it.state == OutboxState.IN_FLIGHT) it.copy(state = OutboxState.QUEUED) else it
        }
      )
    }
  }

  /** Puts mutations rejected by another app build back in the queue, once for this build. */
  private suspend fun retryRejectedByOtherBuilds() {
    val requeued = store.transaction { requeueRejectedByOtherBuilds(appBuild) }
    if (requeued.isNotEmpty()) {
      log.i {
        "Retrying ${requeued.size} mutation(s) an earlier app build's request was refused for"
      }
    }
  }

  private suspend fun scopesAwaitingFirstResend(): Set<String> = store.transaction {
    outbox().filter { it.awaitsFirstResend }.map { it.target.scope }.toSet()
  }

  /**
   * Forgets the precondition failures of mutations that are no longer waiting to be sent
   * (confirmed, discarded, or rejected), so a mutation the user retries later starts over.
   */
  private suspend fun forgetPreconditionFailuresOfGoneMutations() {
    if (awaitingPull.isEmpty() && retryingAfterPull.isEmpty()) return
    val waiting = store.transaction {
      outbox().filter { it.state != OutboxState.REJECTED }.map { it.mutationId }.toSet()
    }
    awaitingPull.retainAll(waiting)
    retryingAfterPull.retainAll(waiting)
  }

  /**
   * Ensures whole-record upserts being retried after a pull carry the latest stored base revision,
   * even if the local base was updated outside [Rebaser].
   */
  private suspend fun refreshRetryingBaseRevisions() {
    if (retryingAfterPull.isEmpty()) return
    store.transaction {
      val outbox = outbox()
      var changed = false
      val updated = outbox.map { m ->
        if (m.mutationId !in retryingAfterPull) return@map m
        val currentRevision = currentBaseRevisionOf(m)
        if (m.shouldRefreshBaseRevision(currentRevision)) {
          changed = true
          m.copy(baseRevision = currentRevision)
        } else {
          m
        }
      }
      if (changed) putOutbox(updated)
    }
  }

  private fun LocalStoreTransaction.currentBaseRevisionOf(m: PendingMutation): Long =
    when (val target = m.target) {
      is MutationTarget.Data -> {
        val data = (m.payload as? MutationPayload.Data)?.mutation
        val entityRev =
          data?.entity_mutation?.entity_id?.let { id ->
            entityBase(target.surveyId, id)?.takeUnless { it.is_deleted }?.revision
          }
        val submissionRev =
          data?.submission_mutation?.submission_id?.let { id ->
            submissionBase(target.surveyId, id)?.takeUnless { it.is_deleted }?.revision
          }
        entityRev ?: submissionRev ?: 0L
      }
      is MutationTarget.Organization ->
        organizationBase(target.organizationId)?.takeUnless { it.is_deleted }?.version ?: 0L
      is MutationTarget.Library ->
        libraryBase(target.organizationId)?.takeUnless { it.is_deleted }?.version ?: 0L
      is MutationTarget.Survey -> 0L
      is MutationTarget.Feedback -> 0L
    }

  /**
   * Drops pending mutations the server reports as applied and rebases their records, then renumbers
   * requeued mutations the server's watermark has passed ([renumberRequeued]). Returns false when
   * the watermarks couldn't be fetched.
   */
  private suspend fun confirmApplied(): Boolean {
    val (clientId, scopes) =
      store.transaction {
        syncState().clientId to
          outbox().filter { it.state != OutboxState.REJECTED }.map { it.target.scope }.toSet()
      }
    if (scopes.isEmpty()) return true
    // The server keeps no watermark for mutations sent without a client ID.
    val applied =
      (if (clientId.isBlank()) emptyMap() else fetchApplied(clientId, scopes)) ?: return false
    if (applied.isNotEmpty()) store.transaction { dropConfirmedAndRenumber(applied) }
    return true
  }

  private fun LocalStoreTransaction.dropConfirmedAndRenumber(applied: Map<String, Long>) {
    // A requeued mutation that hasn't been sent again was rejected, not applied, however its
    // sequence compares to the watermark.
    val confirmed =
      outbox().filter { m ->
        m.state != OutboxState.REJECTED &&
          !m.awaitsFirstResend &&
          m.clientSeq <= (applied[m.target.scope] ?: 0L)
      }
    if (confirmed.isNotEmpty()) {
      val ids = confirmed.map { it.mutationId }.toSet()
      putOutbox(outbox().filterNot { it.mutationId in ids })
      rebaseRecords(confirmed)
    }
    renumberRequeued(applied)
  }

  /** The server's applied watermark of each of [scopes], or `null` when the call failed. */
  private suspend fun fetchApplied(clientId: String, scopes: Set<String>): Map<String, Long>? =
    try {
      grpcClient
        .getAppliedMutations(
          GetAppliedMutationsRequest(client_id = clientId, scopes = scopes.toList())
        )
        .watermarks
        .associate { it.scope to it.client_seq }
    } catch (e: CancellationException) {
      throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
      // Best effort across KMP transport errors: sending again is safe because the server skips
      // replays. Only scopes with requeued mutations have to wait for the watermarks.
      log.d { "Skipping applied-mutation check: $e" }
      null
    }

  /**
   * Gives new sequence numbers to requeued mutations the server would skip as replays: those not
   * sent since they were requeued whose `client_seq` is at or below their scope's watermark in
   * [applied], because later mutations were accepted while they sat rejected. Every waiting
   * mutation after the first of them in its scope is renumbered with it, so the scope keeps its
   * order: a retried edit is still sent before the edits recorded after it. Call it once the
   * mutations [applied] confirms are gone: what's left above the watermark hasn't been applied.
   */
  private fun LocalStoreTransaction.renumberRequeued(applied: Map<String, Long>) {
    val outbox = outbox()
    val moved =
      outbox
        .filter { it.state != OutboxState.REJECTED }
        .groupBy { it.target.scope }
        .flatMap { (scope, waiting) ->
          val watermark = applied[scope] ?: 0L
          val firstSkipped =
            waiting
              .filter { it.awaitsFirstResend && it.clientSeq <= watermark }
              .minOfOrNull { it.clientSeq }
          if (firstSkipped == null) emptyList() else waiting.filter { it.clientSeq >= firstSkipped }
        }
        .sortedBy { it.clientSeq }
    if (moved.isEmpty()) return
    val state = syncState()
    val newSeqById =
      moved.withIndex().associate { (i, m) -> m.mutationId to state.nextClientSeq + i }
    putSyncState(state.copy(nextClientSeq = state.nextClientSeq + moved.size))
    putOutbox(
      outbox
        .map { m -> newSeqById[m.mutationId]?.let { m.copy(clientSeq = it) } ?: m }
        .sortedBy { it.clientSeq }
    )
  }

  /**
   * The next batch to send: the first sendable scope's leading run of ready mutations for one
   * target, or `null` when nothing is ready.
   */
  private suspend fun nextBatch(blockedScopes: Set<String>): List<PendingMutation>? =
    store.transaction {
      val now = clock.now().toWireInstant()
      val batch =
        outbox()
          .filter { it.state != OutboxState.REJECTED }
          .groupBy { it.target.scope }
          .firstNotNullOfOrNull { (scope, mutations) ->
            if (scope in blockedScopes) null else readyBatchForScope(mutations, now)
          } ?: return@transaction null
      val byId = batch.associateBy { it.mutationId }
      putOutbox(outbox().map { byId[it.mutationId] ?: it })
      batch
    }

  private fun readyBatchForScope(
    mutations: List<PendingMutation>,
    now: Instant,
  ): List<PendingMutation>? {
    val ordered = mutations.sortedBy { it.clientSeq }
    // Debounce applies per target: a waiting mutation holds back everything after it.
    val waitUntil = ordered.mapNotNull { it.notBefore }.maxWithOrNull(InstantOrder)
    if (waitUntil != null && waitUntil.isAfter(now)) return null
    val head = ordered.first()
    if (head.state == OutboxState.IN_FLIGHT) return null
    // Requeued mutations go in batches of their own: a batch is accepted or refused as a whole,
    // and one that's refused again mustn't take mutations that were never rejected with it.
    return ordered
      .takeWhile { it.target == head.target && it.requeued == head.requeued }
      .take(maxBatchSize)
      .map { it.copy(state = OutboxState.IN_FLIGHT, attempts = it.attempts + 1) }
  }

  private data class SendOutcome(
    val sent: Int = 0,
    val rejected: Int = 0,
    val needsPull: Boolean = false,
    val blocked: Boolean = false,
  )

  private suspend fun send(batch: List<PendingMutation>): SendOutcome {
    val clientId = store.transaction { syncState().clientId }
    val batchIds = batch.map { it.mutationId }.toSet()
    return try {
      val accept = call(batch, clientId)
      store.transaction {
        putOutbox(outbox().filterNot { it.mutationId in batchIds })
        accept(this)
        rebaseRecords(batch)
      }
      awaitingPull -= batchIds
      retryingAfterPull -= batchIds
      SendOutcome(sent = batch.size)
    } catch (e: CancellationException) {
      // A transaction suspends, and a cancelled coroutine can't: without NonCancellable the batch
      // would stay IN_FLIGHT (and hold back its scope) until the next drain resets it.
      withContext(NonCancellable) {
        store.transaction { markBatch(batch, OutboxState.QUEUED, failure = null, notBefore = null) }
      }
      throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
      // Platform KMP transports throw heterogeneous network/RPC exceptions; map all of them.
      onSendFailed(batch, batchIds, e)
    }
  }

  /**
   * Records why sending [batch] failed with [e]: rejects it for good, asks for a pull on a stale
   * base, or retries it with backoff.
   */
  private suspend fun onSendFailed(
    batch: List<PendingMutation>,
    batchIds: Set<String>,
    e: Exception,
  ): SendOutcome {
    val status = (e as? GrpcWebException)?.status
    log.w { "Couldn't send ${batch.size} outbox mutation(s) to ${batch.first().target}: $e" }
    val isPrecondition = status == GrpcWebTransport.FAILED_PRECONDITION
    // A precondition that still fails after a pull is a business rule (e.g. a closed survey).
    // The batch is sent as one request, so one such mutation fails all of it.
    val isPermanentPrecondition = isPrecondition && batchIds.any { it in retryingAfterPull }
    val error =
      if (isPermanentPrecondition) DomainError.NotEditable else e.toDomainError().withoutCause()
    val failure = OutboxFailure(error = error, detail = e.diagnosticMessage())
    return when {
      status in PERMANENT_STATUSES || isPermanentPrecondition -> {
        val rejectedCount = store.transaction {
          val headTarget = batch.first().target
          val toReject =
            if (headTarget is MutationTarget.Survey && surveyBase(headTarget.surveyId) == null) {
              outbox().filter {
                it.target.scope == headTarget.scope && it.state != OutboxState.REJECTED
              }
            } else {
              batch
            }
          markBatch(toReject, OutboxState.REJECTED, failure = failure, notBefore = null)
          if (headTarget is MutationTarget.Survey && surveyBase(headTarget.surveyId) == null) {
            deleteSurvey(headTarget.surveyId)
          } else {
            rebaseRecords(toReject)
          }
          toReject.size
        }
        awaitingPull -= batchIds
        retryingAfterPull -= batchIds
        SendOutcome(rejected = rejectedCount)
      }
      status in STALE_BASE_STATUSES -> {
        store.transaction {
          markBatch(batch, OutboxState.RETRYING, failure = failure, notBefore = backoff(batch))
        }
        if (isPrecondition) awaitingPull += batchIds
        SendOutcome(needsPull = true, blocked = true)
      }
      else -> {
        store.transaction {
          markBatch(batch, OutboxState.RETRYING, failure = failure, notBefore = backoff(batch))
        }
        SendOutcome(blocked = true)
      }
    }
  }

  /**
   * Sends [batch] with its identity fields stamped and returns how to accept the response into the
   * store.
   */
  private suspend fun call(
    batch: List<PendingMutation>,
    clientId: String,
  ): (LocalStoreTransaction) -> Unit =
    when (val target = batch.first().target) {
      is MutationTarget.Data -> sendData(target, batch, clientId)
      is MutationTarget.Survey -> sendSurvey(target, batch, clientId)
      is MutationTarget.Organization -> sendOrganization(target, batch, clientId)
      is MutationTarget.Library -> sendLibrary(target, batch, clientId)
      is MutationTarget.Feedback -> sendFeedback(batch, clientId)
    }

  /**
   * Checks and stamps every payload in [batch], sends it via [rpc], and returns the transaction
   * callback that accepts the response into the local store.
   */
  private suspend inline fun <reified P : MutationPayload, M, R> sendStamped(
    batch: List<PendingMutation>,
    stamp: (P, PendingMutation) -> M,
    rpc: (List<M>) -> R,
    crossinline accept: LocalStoreTransaction.(Rebaser, R) -> Unit,
  ): (LocalStoreTransaction) -> Unit {
    val response = rpc(batch.map { m -> stamp(m.requirePayload(), m) })
    return { tx -> tx.accept(Rebaser(tx), response) }
  }

  private inline fun <reified P : MutationPayload> PendingMutation.requirePayload(): P =
    checkNotNull(payload as? P) {
      "Expected ${P::class.simpleName} payload for $target, got ${payload::class.simpleName}"
    }

  private suspend fun sendData(
    target: MutationTarget.Data,
    batch: List<PendingMutation>,
    clientId: String,
  ): (LocalStoreTransaction) -> Unit =
    sendStamped<MutationPayload.Data, _, _>(
      batch = batch,
      stamp = { payload, m ->
        val mutation = payload.mutation
        mutation.copy(
          mutation_id = m.mutationId,
          client_id = clientId,
          client_seq = m.clientSeq,
          client_timestamp = m.clientTimestamp,
          // Mutations recorded by earlier versions may write the reserved geometry key, which the
          // server refuses; without it they upload instead of being rejected for good.
          entity_mutation =
            mutation.entity_mutation
              ?.let(EntityPropertyKeys::withoutReservedKeys)
              ?.copy(base_revision = m.baseRevision),
          submission_mutation = mutation.submission_mutation?.copy(base_revision = m.baseRevision),
        )
      },
      rpc = {
        grpcClient.mutateData(MutateDataRequest(survey_id = target.surveyId, mutations = it))
      },
      accept = { rebaser, response ->
        rebaser.acceptData(
          target.surveyId,
          response.results.mapNotNull { it.entity },
          response.results.mapNotNull { it.submission },
        )
      },
    )

  private suspend fun sendSurvey(
    target: MutationTarget.Survey,
    batch: List<PendingMutation>,
    clientId: String,
  ): (LocalStoreTransaction) -> Unit {
    val endsWorkingCopy = batch.any {
      val sm = it.requirePayload<MutationPayload.Survey>().mutation
      sm.save_working_copy == true || sm.discard_working_copy == true
    }
    return sendStamped<MutationPayload.Survey, _, _>(
      batch = batch,
      stamp = { payload, m ->
        payload.mutation.copy(
          mutation_id = m.mutationId,
          client_id = clientId,
          client_seq = m.clientSeq,
          client_timestamp = m.clientTimestamp,
        )
      },
      rpc = {
        grpcClient.mutateSurvey(
          MutateSurveyRequest(
            survey_id = target.surveyId,
            working_copy = target.workingCopy,
            mutations = it,
          )
        )
      },
      accept = { rebaser, response ->
        val storedBase = surveyBase(target.surveyId)
        val stored = storedBase ?: SurveyBase()
        val returned = response.survey
        // A poll may already have stored a newer copy than this response (or this is a replay,
        // which returns the current copy): keep the stored base then.
        val responseVersion =
          maxOf(returned?.record_version ?: 0L, response.acl?.record_version ?: 0L)
        val isStale =
          storedBase != null &&
            !Rebaser.isNewer(responseVersion, Rebaser.recordVersionOf(storedBase))
        val updated =
          when {
            isStale -> stored
            returned == null -> stored.copy(acl = response.acl ?: stored.acl)
            target.workingCopy && !endsWorkingCopy ->
              stored.copy(workingCopy = returned, acl = response.acl ?: stored.acl)
            else ->
              stored.copy(
                saved = returned,
                workingCopy = if (endsWorkingCopy) null else stored.workingCopy,
                acl = response.acl ?: stored.acl,
              )
          }
        putSurveyBase(target.surveyId, updated)
        rebaser.rebaseSurvey(target.surveyId)
      },
    )
  }

  private suspend fun sendOrganization(
    target: MutationTarget.Organization,
    batch: List<PendingMutation>,
    clientId: String,
  ): (LocalStoreTransaction) -> Unit =
    sendStamped<MutationPayload.Organization, _, _>(
      batch = batch,
      stamp = { payload, m ->
        payload.mutation.copy(
          mutation_id = m.mutationId,
          client_id = clientId,
          client_seq = m.clientSeq,
          client_timestamp = m.clientTimestamp,
        )
      },
      rpc = {
        grpcClient.mutateOrganization(
          MutateOrganizationRequest(organization_id = target.organizationId, mutations = it)
        )
      },
      accept = { rebaser, response -> response.organization?.let(rebaser::acceptOrganization) },
    )

  private suspend fun sendLibrary(
    target: MutationTarget.Library,
    batch: List<PendingMutation>,
    clientId: String,
  ): (LocalStoreTransaction) -> Unit =
    sendStamped<MutationPayload.Library, _, _>(
      batch = batch,
      stamp = { payload, m ->
        payload.mutation.copy(
          mutation_id = m.mutationId,
          client_id = clientId,
          client_seq = m.clientSeq,
          client_timestamp = m.clientTimestamp,
        )
      },
      rpc = {
        grpcClient.mutateLibrary(
          MutateLibraryRequest(organization_id = target.organizationId, mutations = it)
        )
      },
      accept = { rebaser, response -> response.library?.let(rebaser::acceptLibrary) },
    )

  private suspend fun sendFeedback(
    batch: List<PendingMutation>,
    clientId: String,
  ): (LocalStoreTransaction) -> Unit =
    sendStamped<MutationPayload.Feedback, _, _>(
      batch = batch,
      stamp = { payload, m ->
        payload.mutation.copy(
          mutation_id = m.mutationId,
          client_id = clientId,
          client_seq = m.clientSeq,
          client_timestamp = m.clientTimestamp,
        )
      },
      rpc = { grpcClient.submitFeedback(SubmitFeedbackRequest(mutations = it)) },
      accept = { _, _ -> },
    )

  private fun LocalStoreTransaction.markBatch(
    batch: List<PendingMutation>,
    state: OutboxState,
    failure: OutboxFailure?,
    notBefore: Instant?,
  ) {
    val ids = batch.map { it.mutationId }.toSet()
    putOutbox(
      outbox().map {
        if (it.mutationId in ids) {
          val rejects = state == OutboxState.REJECTED
          it.copy(
            state = state,
            lastError = failure?.error,
            lastErrorDetail = failure?.detail,
            notBefore = notBefore,
            rejectedByBuild = if (rejects) appBuild else it.rejectedByBuild,
            requeued = it.requeued && !rejects,
          )
        } else {
          it
        }
      }
    )
  }

  /** When [batch] may be sent again: [RetryBackoff] from its attempt count. */
  private fun backoff(batch: List<PendingMutation>): Instant =
    (clock.now() + backoff.delayMillis(batch.maxOf { it.attempts }).milliseconds).toWireInstant()

  private suspend fun nextAttemptAt(): Instant? = store.transaction {
    val now = clock.now().toWireInstant()
    outbox()
      .filter { it.state != OutboxState.REJECTED }
      .groupBy { it.target.scope }
      .values
      .mapNotNull { mutations ->
        mutations
          .mapNotNull { it.notBefore }
          .maxWithOrNull(InstantOrder)
          ?.takeIf { it.isAfter(now) }
      }
      .minWithOrNull(InstantOrder)
  }

  companion object {
    /** gRPC status codes that reject a mutation for good. */
    val PERMANENT_STATUSES =
      setOf(
        GrpcWebTransport.INVALID_ARGUMENT,
        GrpcWebTransport.NOT_FOUND,
        GrpcWebTransport.ALREADY_EXISTS,
        GrpcWebTransport.PERMISSION_DENIED,
        GrpcWebTransport.RESOURCE_EXHAUSTED,
        GrpcWebTransport.UNIMPLEMENTED,
      )

    /** gRPC status codes that mean a base was stale: pull, rebase, and retry. */
    val STALE_BASE_STATUSES = setOf(GrpcWebTransport.FAILED_PRECONDITION, GrpcWebTransport.ABORTED)
  }
}

/** Rebases every record [mutations] touch, so the local copy reflects the outbox. */
internal fun LocalStoreTransaction.rebaseRecords(mutations: List<PendingMutation>) {
  val rebaser = Rebaser(this)
  mutations
    .groupBy { it.target }
    .forEach { (target, forTarget) ->
      when (target) {
        is MutationTarget.Data -> {
          val entityIds = forTarget.mapNotNull {
            (it.payload as? MutationPayload.Data)?.mutation?.entity_mutation?.entity_id
          }
          val submissionIds = forTarget.mapNotNull {
            (it.payload as? MutationPayload.Data)?.mutation?.submission_mutation?.submission_id
          }
          rebaser.rebaseData(target.surveyId, entityIds, submissionIds)
        }
        is MutationTarget.Survey -> rebaser.rebaseSurvey(target.surveyId)
        is MutationTarget.Organization -> rebaser.rebaseOrganization(target.organizationId)
        is MutationTarget.Library -> rebaser.rebaseLibrary(target.organizationId)
        is MutationTarget.Feedback -> Unit
      }
    }
}

/** Chronological order of [Instant]s. */
internal val InstantOrder: Comparator<Instant> =
  compareBy<Instant>({ it.getEpochSecond() }, { it.getNano() })

/** True when [this] is strictly after [other]. */
internal fun Instant.isAfter(other: Instant): Boolean =
  getEpochSecond() > other.getEpochSecond() ||
    (getEpochSecond() == other.getEpochSecond() && getNano() > other.getNano())

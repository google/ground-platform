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
package org.openforis.collectone.server.data

import com.squareup.wire.Instant
import org.openforis.collectone.core.version.MobileClientVersionPolicy
import org.openforis.collectone.proto.data.AppliedMutationWatermark
import org.openforis.collectone.proto.data.AuditRecord
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.ImpactEvent
import org.openforis.collectone.proto.data.MutationLogRecord
import org.openforis.collectone.proto.data.PlaceRecord
import org.openforis.collectone.proto.data.PlotLock
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.feedback.FeedbackReport
import org.openforis.collectone.proto.library.ConceptDef
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.userdata.UserDataSeed

/**
 * [CollectOneStore] wrapper for staged (`--no-traffic`) server revisions sharing a live Spanner
 * database (`SEED_AREA_BACKFILL_ENABLED=false`).
 *
 * Any sample survey in [seed] not yet present in [primary] is served from an in-memory [overlay],
 * and writes targeting those staged seed surveys commit strictly in memory without mutating live
 * Spanner. When every seed survey already exists in [primary], [create] returns [primary] directly.
 */
internal class StagedOverlayDataStore
private constructor(
  private val primary: CollectOneStore,
  private val overlay: InMemoryDataStore,
  private val overlayOrganizationIds: Set<String>,
  private val overlaySurveyIds: Set<String>,
  private val seedLaunchConfigsBySurveyId:
    Map<String, List<org.openforis.collectone.proto.survey.FormLaunchConfig>>,
) : CollectOneStore {

  override val dataEpoch: String
    get() = primary.dataEpoch

  override suspend fun watermark(): Instant = maxInstant(primary.watermark(), overlay.watermark())

  override suspend fun <T> read(block: (CollectOneStoreReader) -> T): T = primary.read { p ->
    overlay.readSync { o -> block(MergedReader(p, o)) }
  }

  override suspend fun <T> write(block: (CollectOneStoreWriter) -> T): Committed<T> {
    val primaryWatermark = primary.watermark()
    overlay.advanceClockAtLeast(primaryWatermark.epochSecond + 1L)

    var requiresPrimaryWrite = false
    primary.read { p ->
      overlay.readSync { o ->
        val probe =
          OverlayRoutingWriter(
            p = p,
            o = o,
            now = maxInstant(p.snapshotTimestamp, o.snapshotTimestamp),
            strategy =
              WriteStrategy(
                overlay = {},
                primary = { requiresPrimaryWrite = true },
                user = {},
              ),
          )
        runCatching { block(probe) }
      }
    }
    if (!requiresPrimaryWrite) {
      return primary.read { p ->
        overlay.writeSync { o ->
          block(
            OverlayRoutingWriter(
              p = p,
              o = o,
              now = o.now,
              strategy = WriteStrategy(overlay = { o.it() }, primary = {}, user = { o.it() }),
            )
          )
        }
      }
    }
    return primary.write { pTx ->
      overlay
        .writeSync { oTx ->
          block(
            OverlayRoutingWriter(
              p = pTx,
              o = oTx,
              now = pTx.now,
              strategy =
                WriteStrategy(
                  overlay = { oTx.it() },
                  primary = { pTx.it() },
                  user = { pTx.it() },
                ),
            )
          )
        }
        .value
    }
  }

  override suspend fun reset() {
    overlay.reset()
  }

  override suspend fun clientVersionPolicy(): MobileClientVersionPolicy? =
    overlay.clientVersionPolicy() ?: primary.clientVersionPolicy()

  override suspend fun saveClientVersionPolicy(policy: MobileClientVersionPolicy) {
    overlay.saveClientVersionPolicy(policy)
  }

  private fun patchUneditedSeedSurvey(survey: SurveyDef?): SurveyDef? {
    if (survey == null || survey.record_version > 1L) return survey
    val seedConfigs = seedLaunchConfigsBySurveyId[survey.survey_id] ?: return survey
    return if (survey.form_launch_configs != seedConfigs) {
      survey.copy(form_launch_configs = seedConfigs)
    } else {
      survey
    }
  }

  private abstract inner class BaseMergedReader(
    protected val p: CollectOneStoreReader,
    protected val o: CollectOneStoreReader,
  ) : CollectOneStoreReader {
    override val snapshotTimestamp: Instant = maxInstant(p.snapshotTimestamp, o.snapshotTimestamp)

    override fun organization(organizationId: String): Organization? =
      if (organizationId in overlayOrganizationIds) o.organization(organizationId)
      else p.organization(organizationId) ?: o.organization(organizationId)

    override fun organizations(): List<Organization> =
      p.organizations() + o.organizations().filter { it.organization_id in overlayOrganizationIds }

    override fun library(organizationId: String): OrganizationLibraryRecord? =
      if (organizationId in overlayOrganizationIds) o.library(organizationId)
      else p.library(organizationId) ?: o.library(organizationId)

    override fun libraries(): List<OrganizationLibraryRecord> =
      p.libraries() + o.libraries().filter { it.organization_id in overlayOrganizationIds }

    override fun searchOrganizations(query: String): List<Organization> =
      p.searchOrganizations(query) +
        o.searchOrganizations(query).filter { it.organization_id in overlayOrganizationIds }

    override fun searchPublicSurveys(query: String): List<SurveyDef> =
      p.searchPublicSurveys(query).mapNotNull(::patchUneditedSeedSurvey) +
        o.searchPublicSurveys(query)

    override fun searchConcepts(organizationIds: List<String>, query: String): List<ConceptDef> =
      p.searchConcepts(organizationIds, query)

    override fun impactEvents(): List<ImpactEvent> = p.impactEvents() + o.impactEvents()

    override fun auditRecords(): List<AuditRecord> = p.auditRecords() + o.auditRecords()

    override fun places(): List<PlaceRecord> = p.places()

    override fun mutationLogs(): List<MutationLogRecord> = p.mutationLogs()

    override fun user(userId: String): UserAccount? = o.user(userId) ?: p.user(userId)

    override fun usersByEmail(email: String): List<UserAccount> =
      (o.usersByEmail(email) + p.usersByEmail(email)).distinctBy { it.userId }

    override fun surveyIdsWithAclEmail(email: String): List<String> =
      (p.surveyIdsWithAclEmail(email) + o.surveyIdsWithAclEmail(email)).distinct()

    override fun organizationIdsWithMemberEmail(email: String): List<String> =
      (p.organizationIdsWithMemberEmail(email) +
          o.organizationIdsWithMemberEmail(email).filter { it in overlayOrganizationIds })
        .distinct()

    override fun surveyIdsWithAclUser(userId: String): List<String> =
      (p.surveyIdsWithAclUser(userId) + o.surveyIdsWithAclUser(userId)).distinct()

    override fun organizationIdsWithMemberUser(userId: String): List<String> =
      (p.organizationIdsWithMemberUser(userId) +
          o.organizationIdsWithMemberUser(userId).filter { it in overlayOrganizationIds })
        .distinct()

    override fun appliedWatermarks(clientId: String): List<AppliedMutationWatermark> {
      val merged = LinkedHashMap<String, AppliedMutationWatermark>()
      for (wm in p.appliedWatermarks(clientId) + o.appliedWatermarks(clientId)) {
        val prev = merged[wm.scope]
        if (prev == null || wm.client_seq > prev.client_seq) {
          merged[wm.scope] = wm
        }
      }
      return merged.values.toList()
    }
  }

  private open inner class MergedReader(
    p: CollectOneStoreReader,
    o: CollectOneStoreReader,
  ) : BaseMergedReader(p, o) {
    override fun survey(surveyId: String): SurveyDef? =
      if (surveyId in overlaySurveyIds) o.survey(surveyId)
      else patchUneditedSeedSurvey(p.survey(surveyId))

    override fun surveyRevision(surveyId: String, version: String): SurveyDef? =
      if (surveyId in overlaySurveyIds) o.surveyRevision(surveyId, version)
      else patchUneditedSeedSurvey(p.surveyRevision(surveyId, version))

    override fun surveys(): List<SurveyDef> =
      p.surveys().mapNotNull(::patchUneditedSeedSurvey) + o.surveys()

    override fun workingCopy(surveyId: String): SurveyDef? =
      if (surveyId in overlaySurveyIds) o.workingCopy(surveyId) else p.workingCopy(surveyId)

    override fun acl(surveyId: String): SurveyAcl? =
      if (surveyId in overlaySurveyIds) o.acl(surveyId) else p.acl(surveyId)

    override fun entity(surveyId: String, entityId: String): EntityRecord? =
      if (surveyId in overlaySurveyIds) o.entity(surveyId, entityId)
      else p.entity(surveyId, entityId)

    override fun entitiesByIds(
      surveyId: String,
      entityIds: Collection<String>,
      includeDeleted: Boolean,
    ): List<EntityRecord> =
      if (surveyId in overlaySurveyIds) o.entitiesByIds(surveyId, entityIds, includeDeleted)
      else p.entitiesByIds(surveyId, entityIds, includeDeleted)

    override fun entities(
      surveyId: String,
      datasetId: String,
      includeDeleted: Boolean,
    ): List<EntityRecord> =
      if (surveyId in overlaySurveyIds) o.entities(surveyId, datasetId, includeDeleted)
      else p.entities(surveyId, datasetId, includeDeleted)

    override fun entitiesChangedAfter(
      surveyId: String,
      after: SyncPosition,
      limit: Int,
    ): List<EntityRecord> =
      if (surveyId in overlaySurveyIds) o.entitiesChangedAfter(surveyId, after, limit)
      else p.entitiesChangedAfter(surveyId, after, limit)

    override fun submission(surveyId: String, submissionId: String): SubmissionRecord? =
      if (surveyId in overlaySurveyIds) o.submission(surveyId, submissionId)
      else p.submission(surveyId, submissionId)

    override fun submissions(
      surveyId: String,
      formId: String,
      includeDeleted: Boolean,
    ): List<SubmissionRecord> =
      if (surveyId in overlaySurveyIds) o.submissions(surveyId, formId, includeDeleted)
      else p.submissions(surveyId, formId, includeDeleted)

    override fun submissionsChangedAfter(
      surveyId: String,
      after: SyncPosition,
      limit: Int,
    ): List<SubmissionRecord> =
      if (surveyId in overlaySurveyIds) o.submissionsChangedAfter(surveyId, after, limit)
      else p.submissionsChangedAfter(surveyId, after, limit)

    override fun plotLock(surveyId: String, entityId: String): PlotLock? =
      if (surveyId in overlaySurveyIds) o.plotLock(surveyId, entityId)
      else p.plotLock(surveyId, entityId)

    override fun surveysOwnedBy(userId: String, email: String): List<SurveyDef> =
      p.surveysOwnedBy(userId, email).mapNotNull(::patchUneditedSeedSurvey) +
        o.surveysOwnedBy(userId, email)

    override fun surveysInOrganization(organizationId: String): List<SurveyDef> =
      p.surveysInOrganization(organizationId).mapNotNull(::patchUneditedSeedSurvey) +
        o.surveysInOrganization(organizationId)

    override fun feedbackReports(): List<FeedbackReport> = p.feedbackReports()

    override fun feedbackReport(feedbackId: String): FeedbackReport? = p.feedbackReport(feedbackId)
  }

  private fun isOverlayScope(scope: String): Boolean =
    overlaySurveyIds.any { id ->
      scope == "surveys/$id" || scope.startsWith("surveys/$id/") || scope == "data/$id"
    } ||
      overlayOrganizationIds.any { id ->
        scope == "organizations/$id" ||
          scope.startsWith("organizations/$id/") ||
          scope == "libraries/$id"
      }

  private class WriteStrategy(
    val overlay: (CollectOneStoreWriter.() -> Unit) -> Unit,
    val primary: (CollectOneStoreWriter.() -> Unit) -> Unit,
    val user: (CollectOneStoreWriter.() -> Unit) -> Unit,
  )

  private inner class OverlayRoutingWriter(
    p: CollectOneStoreReader,
    o: CollectOneStoreReader,
    override val now: Instant,
    private val strategy: WriteStrategy,
  ) : MergedReader(p, o), CollectOneStoreWriter {
    private fun route(toOverlay: Boolean, write: CollectOneStoreWriter.() -> Unit) {
      if (toOverlay) strategy.overlay(write) else strategy.primary(write)
    }

    override fun putOrganization(organization: Organization) =
      route(organization.organization_id in overlayOrganizationIds) {
        putOrganization(organization)
      }

    override fun putLibrary(library: OrganizationLibraryRecord) =
      route(library.organization_id in overlayOrganizationIds) { putLibrary(library) }

    override fun putSurvey(survey: SurveyDef) =
      route(survey.survey_id in overlaySurveyIds) { putSurvey(survey) }

    override fun putSurveyRevision(survey: SurveyDef) =
      route(survey.survey_id in overlaySurveyIds) { putSurveyRevision(survey) }

    override fun purgeSurvey(tombstone: SurveyDef) =
      route(tombstone.survey_id in overlaySurveyIds) { purgeSurvey(tombstone) }

    override fun putWorkingCopy(surveyId: String, workingCopy: SurveyDef?) =
      route(surveyId in overlaySurveyIds) { putWorkingCopy(surveyId, workingCopy) }

    override fun putAcl(acl: SurveyAcl) = route(acl.survey_id in overlaySurveyIds) { putAcl(acl) }

    override fun putEntity(entity: EntityRecord) =
      route(entity.survey_id in overlaySurveyIds) { putEntity(entity) }

    override fun putSubmission(submission: SubmissionRecord) =
      route(submission.survey_id in overlaySurveyIds) { putSubmission(submission) }

    override fun putPlotLock(surveyId: String, entityId: String, lock: PlotLock?) =
      route(surveyId in overlaySurveyIds) { putPlotLock(surveyId, entityId, lock) }

    override fun putImpactEvent(event: ImpactEvent) =
      route(event.survey_id in overlaySurveyIds) { putImpactEvent(event) }

    override fun putFeedbackReport(report: FeedbackReport) = strategy.primary {
      putFeedbackReport(report)
    }

    override fun putUser(user: UserAccount) = strategy.user { putUser(user) }

    override fun recordApplied(scope: String, clientId: String, clientSeq: Long) =
      route(isOverlayScope(scope)) { recordApplied(scope, clientId, clientSeq) }
  }

  companion object {
    suspend fun create(primary: CollectOneStore, seed: UserDataSeed): CollectOneStore {
      val (missingOrgs, missingSeeds) =
        primary.read { r ->
          val orgs =
            seed.organizations.filter { org ->
              org.organization_id.isNotBlank() && r.organization(org.organization_id) == null
            }
          val surveys =
            seed.surveys.filter { surveySeed ->
              val id = surveySeed.survey?.survey_id
              !id.isNullOrBlank() && r.survey(id) == null
            }
          orgs to surveys
        }
      val seedLaunchConfigs =
        seed.surveys
          .mapNotNull { s -> s.survey?.let { it.survey_id to it.form_launch_configs } }
          .toMap()
      if (missingOrgs.isEmpty() && missingSeeds.isEmpty() && seedLaunchConfigs.isEmpty()) {
        return primary
      }
      val primaryWatermark = primary.watermark()
      val overlay =
        InMemoryDataStore(
            UserDataSeed(
              organizations = seed.organizations,
              libraries = seed.libraries,
              surveys = missingSeeds,
            )
          )
          .also { it.advanceClockAtLeast(primaryWatermark.epochSecond) }
      return StagedOverlayDataStore(
        primary = primary,
        overlay = overlay,
        overlayOrganizationIds = missingOrgs.map { it.organization_id }.toSet(),
        overlaySurveyIds = missingSeeds.mapNotNull { it.survey?.survey_id }.toSet(),
        seedLaunchConfigsBySurveyId = seedLaunchConfigs,
      )
    }

    private fun maxInstant(a: Instant, b: Instant): Instant =
      when {
        a.epochSecond > b.epochSecond -> a
        b.epochSecond > a.epochSecond -> b
        a.nano >= b.nano -> a
        else -> b
      }
  }
}

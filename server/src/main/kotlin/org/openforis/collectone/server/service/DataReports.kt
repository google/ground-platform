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
package org.openforis.collectone.server.service

import org.openforis.collectone.core.access.SurveyRole
import org.openforis.collectone.proto.data.AuditRecord
import org.openforis.collectone.proto.data.ListAuditRecordsRequest
import org.openforis.collectone.proto.data.ListAuditRecordsResponse
import org.openforis.collectone.proto.data.ListMutationLogsRequest
import org.openforis.collectone.proto.data.ListMutationLogsResponse
import org.openforis.collectone.proto.data.MutationLogRecord
import org.openforis.collectone.server.auth.currentCaller
import org.openforis.collectone.server.data.CollectOneStore
import org.openforis.collectone.server.data.ListParams
import org.openforis.collectone.server.data.SyncListSpec
import org.openforis.collectone.server.data.SyncLists

/**
 * The reporting RPCs of `DataService`: audit records and mutation logs. Reports about a survey are
 * visible to administrators and its organizers ([ReportAccess]); unlike entities and submissions,
 * they are listed from the full record set and filtered in memory. Mutation logs are visible to a
 * survey's viewers, with actor names as [ContributorIdentities] allows.
 */
internal class DataReports(private val store: CollectOneStore, private val syncLists: SyncLists) {
  /**
   * Whether the caller may see reports (audit records) about survey `surveyId`: as an administrator
   * or a survey organizer. Memoized per ID for one request.
   */
  private class ReportAccess(private val access: Access) {
    private val surveys = HashMap<String, Boolean>()

    fun allows(surveyId: String): Boolean =
      access.isAdmin ||
        (surveyId.isNotBlank() &&
          surveys.getOrPut(surveyId) {
            access.surveyRole(surveyId).atLeast(SurveyRole.SURVEY_ORGANIZER)
          })
  }

  suspend fun listAuditRecords(request: ListAuditRecordsRequest): ListAuditRecordsResponse {
    val caller = currentCaller()
    val page = store.read { snapshot ->
      val reports = ReportAccess(Access(snapshot, caller))
      syncLists.list(
        params = ListParams(request.page_size, request.page_token, request.sync_token),
        spec =
          SyncListSpec(
            scopeKey =
              "audit_records|survey_id=${request.survey_id}|target_id=${request.target_id}",
            commitTimestamp = AuditRecord::commit_timestamp,
            id = AuditRecord::audit_id,
            query = commitOrderQuery(AuditRecord::commit_timestamp),
            watermark = snapshot.snapshotTimestamp,
            accessEpoch = snapshot.accessEpochOf(caller),
            visible = { reports.allows(it.survey_id) },
          ),
        records =
          snapshot.auditRecords().filter { a ->
            (request.survey_id.isBlank() || a.survey_id == request.survey_id) &&
              (request.target_id.isBlank() || a.target_id == request.target_id)
          },
      )
    }
    return ListAuditRecordsResponse(
      audit_records = page.items,
      next_page_token = page.nextPageToken,
      next_sync_token = page.nextSyncToken,
    )
  }

  suspend fun listMutationLogs(request: ListMutationLogsRequest): ListMutationLogsResponse {
    val caller = currentCaller()
    val page = store.read { snapshot ->
      val access = Access(snapshot, caller)
      if (request.survey_id.isNotBlank()) {
        access.requireSurvey(request.survey_id, SurveyRole.VIEWER)
      }
      val identities = HashMap<String, ContributorIdentities>()
      syncLists
        .list(
          params = ListParams(request.page_size, request.page_token, request.sync_token),
          spec =
            SyncListSpec(
              scopeKey = "mutation_logs|survey_id=${request.survey_id}",
              commitTimestamp = MutationLogRecord::commit_timestamp,
              id = MutationLogRecord::id,
              query = commitOrderQuery(MutationLogRecord::commit_timestamp),
              watermark = snapshot.snapshotTimestamp,
              accessEpoch = snapshot.accessEpochOf(caller),
              visible = {
                access.isAdmin ||
                  (it.survey_id.isNotBlank() &&
                    access.surveyRole(it.survey_id).atLeast(SurveyRole.VIEWER))
              },
            ),
          records =
            snapshot.mutationLogs().filter {
              request.survey_id.isBlank() || it.survey_id == request.survey_id
            },
        )
        .let { page ->
          page.copy(
            items =
              page.items.map { log ->
                identities
                  .getOrPut(log.survey_id) {
                    access.contributorIdentities(access.surveyRole(log.survey_id))
                  }
                  .viewOf(log) { submissionId ->
                    snapshot.submission(log.survey_id, submissionId)?.audit_info?.created_by
                  }
              }
          )
        }
    }
    return ListMutationLogsResponse(
      mutation_logs = page.items,
      next_page_token = page.nextPageToken,
      next_sync_token = page.nextSyncToken,
    )
  }
}

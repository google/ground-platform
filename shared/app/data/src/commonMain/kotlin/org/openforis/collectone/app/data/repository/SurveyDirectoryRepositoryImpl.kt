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
package org.openforis.collectone.app.data.repository

import org.openforis.collectone.app.client.grpc.CollectOneGrpcClient
import org.openforis.collectone.app.data.datasource.local.store.LocalStore
import org.openforis.collectone.app.data.error.domainResultOf
import org.openforis.collectone.app.data.mapper.survey.SurveyOverviewMapper
import org.openforis.collectone.app.domain.error.DomainResult
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.repository.SurveyDirectoryRepository
import org.openforis.collectone.app.domain.repository.SurveyMapThumbnailRepository
import org.openforis.collectone.proto.survey.BatchGetSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.SearchPublicSurveysRequest
import org.openforis.collectone.proto.survey.SurveyOverview
import org.openforis.collectone.proto.survey.SurveyState

/**
 * [SurveyDirectoryRepository] backed by the user data service ([grpcClient]). Downloads are written
 * to [store] directly, not through the outbox: the downloaded set is device-local, and the survey
 * itself isn't a local edit.
 */
class SurveyDirectoryRepositoryImpl(
  private val store: LocalStore,
  private val grpcClient: CollectOneGrpcClient,
  private val thumbnailRepository: SurveyMapThumbnailRepository? = null,
) : SurveyDirectoryRepository {
  override suspend fun searchPublicSurveys(query: String): DomainResult<List<SurveyPreviewItem>> =
    domainResultOf {
      grpcClient
        .searchPublicSurveys(SearchPublicSurveysRequest(query = query, page_size = PAGE_SIZE))
        .overviews
        .filter { it.isListable() }
        .map(::preview)
    }

  override suspend fun lookUpSurvey(surveyId: String): DomainResult<SurveyPreviewItem?> =
    domainResultOf {
      grpcClient
        .batchGetSurveyOverviews(BatchGetSurveyOverviewsRequest(survey_ids = listOf(surveyId)))
        .results
        .firstOrNull()
        ?.overview
        ?.takeIf { it.isListable() }
        ?.let(::preview)
    }

  override suspend fun downloadSurvey(survey: SurveyPreviewItem) {
    store.transaction {
      updateSyncState { it.copy(downloadedSurveyIds = it.downloadedSurveyIds + survey.id) }
      if (survey(survey.id) == null) upsertSurvey(survey.copy(isDownloaded = true))
      else updateSurvey(survey.id) { it.copy(isDownloaded = true) }
    }
    runCatching { thumbnailRepository?.prefetchThumbnail(survey.thumbnail) }
  }

  private fun preview(overview: SurveyOverview): SurveyPreviewItem =
    SurveyOverviewMapper.surveyPreviewFromOverviewProto(overview).copy(isDownloaded = false)

  private fun SurveyOverview.isListable(): Boolean =
    state != SurveyState.SURVEY_STATE_DELETED && trash_time == null

  private companion object {
    /** Public search results shown at once. */
    const val PAGE_SIZE = 20
  }
}

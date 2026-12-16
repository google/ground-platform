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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.core.proto.ProtoColors.toProtoColor
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.survey.BatchGetSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.DataTableRow
import org.openforis.collectone.proto.survey.EntityDatasetDef
import org.openforis.collectone.proto.survey.EntityType
import org.openforis.collectone.proto.survey.GeometryStyle
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.LayerDef
import org.openforis.collectone.proto.survey.ListSurveyOverviewsRequest
import org.openforis.collectone.proto.survey.MapConfig
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.SearchPublicSurveysRequest
import org.openforis.collectone.proto.survey.SharingPolicy
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.proto.userdata.UserDataSeed
import org.openforis.collectone.server.service.ServiceTestSeed.FORM
import org.openforis.collectone.server.service.ServiceTestSeed.OTHER_SURVEY
import org.openforis.collectone.server.service.ServiceTestSeed.SURVEY
import org.openforis.collectone.server.service.ServiceTestSeed.SURVEY_TITLE
import org.openforis.collectone.server.service.ServiceTestSeed.WORKING_COPY_TITLE

/**
 * Behavior of the survey RPCs ([SurveyServiceImpl]) on [ServiceTestSeed]: overviews, saved
 * revisions and working copies, deltas, and the design and membership quotas.
 */
open class SurveyServiceImplTest {
  /** A backend loaded with [seed]; overridden to test other stores. */
  protected open fun newBackend(seed: UserDataSeed): CollectOneBackend = inMemoryBackend(seed)

  private val backend by lazy { newBackend(ServiceTestSeed.seed) }

  private suspend fun savedSurvey(): SurveyDef? =
    backend.GetSurvey(GetSurveyRequest(survey_id = SURVEY)).survey

  private suspend fun workingCopy(): SurveyDef? =
    backend
      .GetSurvey(
        GetSurveyRequest(survey_id = SURVEY, working_copy = GetSurveyRequest.WorkingCopy())
      )
      .survey

  private suspend fun editWorkingCopyTitle(title: String) =
    backend.MutateSurvey(
      MutateSurveyRequest(
        survey_id = SURVEY,
        working_copy = true,
        mutations = listOf(SurveyMutation(upsert = SurveyDef(title = title))),
      )
    )

  private suspend fun saveWorkingCopy() =
    backend.MutateSurvey(
      MutateSurveyRequest(
        survey_id = SURVEY,
        working_copy = true,
        mutations = listOf(SurveyMutation(save_working_copy = true)),
      )
    )

  private suspend fun createSurvey(survey: SurveyDef, acl: SurveyAcl? = null) =
    backend.MutateSurvey(
      MutateSurveyRequest(
        survey_id = survey.survey_id,
        mutations = listOf(SurveyMutation(upsert = survey, acl_upsert = acl)),
      )
    )

  @Test
  fun listSurveyOverviews_fullSync_returnsSurveysInCommitOrder() = devTest {
    val overviews = backend.ListSurveyOverviews(ListSurveyOverviewsRequest()).overviews

    assertEquals(listOf(SURVEY, OTHER_SURVEY), overviews.map { it.survey_id })
  }

  @Test
  fun listSurveyOverviews_flagsSurveysWithAWorkingCopy() = devTest {
    val overviews = backend.ListSurveyOverviews(ListSurveyOverviewsRequest()).overviews

    assertEquals(
      mapOf(SURVEY to true, OTHER_SURVEY to false),
      overviews.associate { it.survey_id to it.has_working_copy },
    )
  }

  @Test
  fun getSurvey_returnsTheSavedRevision() = devTest {
    val survey = savedSurvey()

    assertEquals(SURVEY_TITLE, survey?.title)
    assertEquals(listOf(FORM), survey?.forms?.map { it.form_id })
  }

  @Test
  fun getSurvey_withWorkingCopy_returnsTheWorkingCopy() = devTest {
    assertEquals(WORKING_COPY_TITLE, workingCopy()?.title)
  }

  @Test
  fun mutateSurvey_commitsAfterTheCurrentWatermark() = devTest {
    val watermark = backend.currentWatermark()

    val response = editWorkingCopyTitle("Draft")

    assertTrue(response.commit_timestamp!! > watermark)
  }

  @Test
  fun workingCopyEdit_updatesTheWorkingCopy() = devTest {
    editWorkingCopyTitle("Draft")

    assertEquals("Draft", workingCopy()?.title)
  }

  @Test
  fun workingCopyEdit_leavesTheSavedRevisionUnchanged() = devTest {
    editWorkingCopyTitle("Draft")

    assertEquals(SURVEY_TITLE, savedSurvey()?.title)
  }

  @Test
  fun saveWorkingCopy_promotesItToTheSavedRevision() = devTest {
    editWorkingCopyTitle("Updated title")

    saveWorkingCopy()

    assertEquals("Updated title", savedSurvey()?.title)
  }

  @Test
  fun saveWorkingCopy_removesTheWorkingCopy() = devTest {
    saveWorkingCopy()

    assertNull(workingCopy())
  }

  @Test
  fun listSurveyOverviews_delta_returnsTheSavedSurveyWithoutAWorkingCopy() = devTest {
    val token = backend.ListSurveyOverviews(ListSurveyOverviewsRequest()).next_sync_token
    editWorkingCopyTitle("Updated title")
    saveWorkingCopy()

    val delta = backend.ListSurveyOverviews(ListSurveyOverviewsRequest(sync_token = token))

    assertEquals(listOf(SURVEY), delta.overviews.map { it.survey_id })
    assertEquals("Updated title", delta.overviews.single().title)
    assertEquals(false, delta.overviews.single().has_working_copy)
  }

  @Test
  fun surveyOverviews_populateThumbnailFeaturesWithLayerColorsCappedAt150() = devTest {
    val surveyId = testId("survey-thumbnail-features")
    seedMangroveThumbnailSurvey(surveyId)

    val listed =
      backend.ListSurveyOverviews(ListSurveyOverviewsRequest()).overviews.single {
        it.survey_id == surveyId
      }
    assertEquals(150, listed.thumbnail_features.size)
    assertTrue(listed.thumbnail_features.all { it.color == 0xFF00897BL.toProtoColor() })
    assertTrue(listed.thumbnail_features.none { it.entity_id == testId("hidden-1") })
    assertTrue(listed.thumbnail_features.none { it.entity_id == testId("row-no-geo") })

    val batched =
      backend
        .BatchGetSurveyOverviews(BatchGetSurveyOverviewsRequest(survey_ids = listOf(surveyId)))
        .results
        .single()
        .overview!!
    assertEquals(listed.thumbnail_features, batched.thumbnail_features)

    val searched =
      backend.SearchPublicSurveys(SearchPublicSurveysRequest(query = "mangrove")).overviews.single {
        it.survey_id == surveyId
      }
    assertEquals(listed.thumbnail_features, searched.thumbnail_features)
  }

  @Test
  fun surveyOverviews_fallBackToWorkingCopyGeospatialDatasetsWhenLiveEntitiesEmpty() = devTest {
    val surveyId = testId("survey-draft-dataset-thumbnails")
    createSurvey(
      SurveyDef(
        survey_id = surveyId,
        title = "Draft survey with working-copy plots",
        entity_count = 0,
      )
    )
    backend.MutateSurvey(
      MutateSurveyRequest(
        survey_id = surveyId,
        working_copy = true,
        mutations =
          listOf(
            SurveyMutation(
              upsert =
                SurveyDef(
                  survey_id = surveyId,
                  title = "Draft survey with working-copy plots",
                  entity_datasets =
                    listOf(
                      EntityDatasetDef(
                        id = "sample-plots",
                        type = EntityType.ENTITY_TYPE_GEOSPATIAL,
                        default_style = GeometryStyle(color = 0xFF00897BL.toProtoColor()),
                        rows =
                          listOf(
                            DataTableRow(
                              row_key = "plot-1",
                              geometry =
                                GeometryProtos.polygon(
                                  listOf(
                                    listOf(
                                      GeometryProtos.position(-1.30, 36.80),
                                      GeometryProtos.position(-1.30, 36.81),
                                      GeometryProtos.position(-1.29, 36.81),
                                      GeometryProtos.position(-1.29, 36.80),
                                    )
                                  )
                                ),
                            ),
                            DataTableRow(
                              row_key = "plot-2",
                              geometry = GeometryProtos.point(-1.28, 36.82),
                            ),
                          ),
                      )
                    ),
                )
            )
          ),
      )
    )

    val overview =
      backend.ListSurveyOverviews(ListSurveyOverviewsRequest()).overviews.single {
        it.survey_id == surveyId
      }
    assertEquals(2, overview.entity_count)
    assertEquals(listOf("plot-1", "plot-2"), overview.thumbnail_features.map { it.entity_id })
    assertTrue(overview.thumbnail_features.all { it.color == 0xFF00897BL.toProtoColor() })
  }

  private suspend fun seedMangroveThumbnailSurvey(surveyId: String) {
    createSurvey(
      SurveyDef(
        survey_id = surveyId,
        title = "Mangrove catalog survey",
        map_config =
          MapConfig(
            layers =
              listOf(
                LayerDef(
                  id = "layer-plots",
                  entity_dataset_id = "plots",
                  visible_by_default = true,
                  default_style = GeometryStyle(color = 0xFF00897BL.toProtoColor()),
                ),
                LayerDef(
                  id = "layer-hidden",
                  entity_dataset_id = "hidden",
                  visible_by_default = false,
                  default_style = GeometryStyle(color = 0xFFAD1457L.toProtoColor()),
                ),
              )
          ),
      ),
      SurveyAcl(survey_id = surveyId, sharing_policy = SharingPolicy.SHARING_POLICY_PUBLIC),
    )

    val visibleMutations =
      (0 until 155).map { idx ->
        pointEntityMutation(
          mutationId = testId("mut-vis-$idx"),
          surveyId = surveyId,
          entityId = testId("plot-$idx"),
          datasetId = "plots",
          layerId = "layer-plots",
          lat = 9.8200 + idx * 0.0001,
          lng = 106.3400,
        )
      }
    val extraMutations =
      listOf(
        pointEntityMutation(
          mutationId = testId("mut-hidden"),
          surveyId = surveyId,
          entityId = testId("hidden-1"),
          datasetId = "hidden",
          layerId = "layer-hidden",
          lat = 9.81,
          lng = 106.33,
        ),
        DataMutation(
          mutation_id = testId("mut-tabular"),
          entity_mutation =
            EntityMutation(
              entity_id = testId("row-no-geo"),
              dataset_id = "plots",
              upsert =
                EntityRecord(
                  entity_id = testId("row-no-geo"),
                  survey_id = surveyId,
                  dataset_id = "plots",
                  layer_id = "layer-plots",
                  label = "Row without geometry",
                ),
            ),
        ),
      )

    backend.MutateData(
      MutateDataRequest(survey_id = surveyId, mutations = visibleMutations + extraMutations)
    )
  }

  private fun pointEntityMutation(
    mutationId: String,
    surveyId: String,
    entityId: String,
    datasetId: String,
    layerId: String,
    lat: Double,
    lng: Double,
  ): DataMutation =
    DataMutation(
      mutation_id = mutationId,
      entity_mutation =
        EntityMutation(
          entity_id = entityId,
          dataset_id = datasetId,
          upsert =
            EntityRecord(
              entity_id = entityId,
              survey_id = surveyId,
              dataset_id = datasetId,
              layer_id = layerId,
              label = entityId,
              geometry = GeometryProtos.point(lat, lng),
            ),
        ),
    )
}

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

import io.grpc.Status
import io.grpc.StatusException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.openforis.collectone.proto.data.ListEntitiesRequest
import org.openforis.collectone.proto.survey.GetSurveyRequest
import org.openforis.collectone.proto.survey.MutateSurveyRequest
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.proto.userdata.UserDataSeed
import org.openforis.collectone.server.service.ServiceTestSeed.SURVEY
import org.openforis.collectone.server.service.ServiceTestSeed.SURVEY_TITLE

/**
 * Behavior of [CollectOneBackend] itself on [ServiceTestSeed]: resetting to the seed and refusing
 * sync tokens from another data epoch. The RPCs it delegates are covered by the per-service tests
 * ([SurveyServiceImplTest], [DataServiceImplTest]).
 */
open class CollectOneBackendTest {
  /** A backend loaded with [seed]; overridden to test other stores. */
  protected open fun newBackend(seed: UserDataSeed): CollectOneBackend = inMemoryBackend(seed)

  private val backend by lazy { newBackend(ServiceTestSeed.seed) }

  @Test
  fun reset_restoresTheSeed() = devTest {
    backend.MutateSurvey(
      MutateSurveyRequest(
        survey_id = SURVEY,
        mutations = listOf(SurveyMutation(upsert = SurveyDef(title = "Changed"))),
      )
    )

    backend.reset()

    assertEquals(
      SURVEY_TITLE,
      backend.GetSurvey(GetSurveyRequest(survey_id = SURVEY)).survey?.title,
    )
  }

  @Test
  fun syncTokenFromAnotherBackend_failsWithFailedPrecondition() = devTest {
    val token = backend.ListEntities(ListEntitiesRequest(survey_id = SURVEY)).next_sync_token
    val restarted = newBackend(ServiceTestSeed.seed)

    val error =
      assertFailsWith<StatusException> {
        restarted.ListEntities(ListEntitiesRequest(survey_id = SURVEY, sync_token = token))
      }

    assertEquals(Status.Code.FAILED_PRECONDITION, error.status.code)
  }

  @Test
  fun syncTokenFromBeforeReset_failsWithFailedPrecondition() = devTest {
    val token = backend.ListEntities(ListEntitiesRequest(survey_id = SURVEY)).next_sync_token
    backend.reset()

    val error =
      assertFailsWith<StatusException> {
        backend.ListEntities(ListEntitiesRequest(survey_id = SURVEY, sync_token = token))
      }

    assertEquals(Status.Code.FAILED_PRECONDITION, error.status.code)
  }
}

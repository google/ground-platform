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
package org.openforis.collectone.app.data.sync.diff

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.core.mutation.SurveyMutations
import org.openforis.collectone.proto.survey.EntityDatasetDef
import org.openforis.collectone.proto.survey.FormLaunchConfig
import org.openforis.collectone.proto.survey.PeerDataVisibility
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation

/** Round-trip tests for [SurveyMutationDiffs]. */
class SurveyMutationDiffsTest {
  private val base = SurveyDef(survey_id = "s1", title = "Baseline")

  private fun SurveyDef.applying(mutations: List<SurveyMutation>): SurveyDef =
    mutations.fold(this) { def, m -> SurveyMutations.apply(def, m.delete, m.upsert) }

  @Test
  fun unchangedSurvey_emitsNoMutations() {
    val populated =
      base.copy(
        primary_form_id = "f1",
        entity_datasets = listOf(EntityDatasetDef(id = "d1", display_name = "Plots")),
      )

    assertEquals(emptyList(), SurveyMutationDiffs.survey(populated, populated.copy()))
  }

  @Test
  fun keyedCollectionsAndAclFlags_roundTripThroughSurveyMutations() {
    val before =
      base.copy(
        primary_form_id = "f1",
        thumbnail_theme = "SAVANNA",
        entity_datasets = listOf(EntityDatasetDef(id = "d1", display_name = "Plots")),
        form_launch_configs = listOf(FormLaunchConfig(form_id = "f1")),
      )
    val after =
      base.copy(
        primary_form_id = "f2",
        thumbnail_theme = "",
        entity_datasets = listOf(EntityDatasetDef(id = "d2", display_name = "Trees")),
        form_launch_configs = listOf(FormLaunchConfig(form_id = "f2")),
      )

    val mutations = SurveyMutationDiffs.survey(before, after)
    assertEquals(after, before.applying(mutations))

    val aclBefore =
      SurveyAcl(
        survey_id = "s1",
        peer_data_visibility = PeerDataVisibility.PEER_DATA_VISIBILITY_ALL,
        collector_consent_required = true,
      )
    val aclAfter =
      SurveyAcl(
        survey_id = "s1",
        peer_data_visibility = PeerDataVisibility.PEER_DATA_VISIBILITY_UNSPECIFIED,
        collector_consent_required = false,
      )
    val aclMutations = SurveyMutationDiffs.acl(aclBefore, aclAfter)
    assertEquals(
      aclAfter,
      aclMutations.fold(aclBefore) { a, m ->
        SurveyMutations.applyAcl(a, m.acl_delete, m.acl_upsert)
      },
    )
  }
}

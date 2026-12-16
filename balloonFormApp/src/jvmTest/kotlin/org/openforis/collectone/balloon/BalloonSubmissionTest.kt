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
package org.openforis.collectone.balloon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.openforis.collectone.core.forms.engine.FormSession
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.core.model.EntityPropertyKeys
import org.openforis.collectone.proto.common.GeometryType
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.SubmissionFieldEntryDef
import org.openforis.collectone.ui.WorkbenchExampleForm

/** The entity update a balloon sends carries only what the server accepts. */
class BalloonSubmissionTest {
  private val config =
    BalloonConfig(
      surveyId = "survey-1",
      datasetId = "land_use_observations",
      entityId = "ent-1",
      entityName = "Observation 1",
      markerSymbol = "○",
      serviceUrl = "https://example.org",
      authToken = "demo-jwt",
    )

  @Test
  fun aGeometrySaveToBindingSetsTheGeometryFieldAndIsNotSentAsAProperty() {
    val formDef = WorkbenchExampleForm.SINGLE_POINT_LAND_USE.formDefinition.proto
    val form =
      BalloonFormEntry(
        id = "form-land-use",
        title = formDef.title,
        version = formDef.version,
        formDef = formDef,
      )
    val session = FormSession(formDef = formDef)
    session.updateGeoPoint("/data/sample_point", -1.292066, 36.821946, accuracyMeters = 6.4)
    session.updateString("/data/land_use", "agroforestry_shade")
    val finalized = assertIs<FinalizationResult.Success>(session.finalize())

    val entity = entityUpsert(request(form, finalized, extractAnsweredEntries(finalized.state)))

    assertEquals(emptyList(), entity.properties.keys.filterNot(EntityPropertyKeys::isValid))
    assertEquals("agroforestry_shade", entity.properties["land_use"]?.string_value)
    val geometry = assertNotNull(entity.geometry)
    assertEquals(GeometryType.GEOMETRY_TYPE_POINT, GeometryProtos.typeOf(geometry))
    assertEquals(-1.292066, geometry.point?.latitude)
    assertEquals(36.821946, geometry.point?.longitude)
  }

  @Test
  fun answersOfAFormWithoutSaveToBindingsAreSentOnlyUnderKeysTheServerAccepts() {
    val form = sampleFormEntry(id = "form-plain", title = "Plain", questionLabels = emptyList())
    val session = FormSession(formDef = form.formDef)
    val result =
      FinalizationResult.Success(
        state = session.state,
        recordInstance = session.state.recordInstance,
        entityStates = emptyList(),
      )
    val entries =
      listOf(
        SubmissionFieldEntryDef(question_name = "land_cover", answer_value = "forest"),
        SubmissionFieldEntryDef(question_name = "site/canopy_pct", answer_value = "74"),
        SubmissionFieldEntryDef(question_name = "geometry", answer_value = "1.0 2.0"),
      )

    val mutateRequest = request(form, result, entries)
    val entity = entityUpsert(mutateRequest)

    assertEquals(emptyList(), entity.properties.keys.filterNot(EntityPropertyKeys::isValid))
    assertEquals("forest", entity.properties["land_cover"]?.string_value)
    assertNull(entity.geometry)
    // The answers left off the entity stay in the submission.
    assertEquals(entries, mutateRequest.mutations[0].submission_mutation?.upsert?.field_entries)
  }

  private fun request(
    form: BalloonFormEntry,
    result: FinalizationResult.Success,
    entries: List<SubmissionFieldEntryDef>,
  ): MutateDataRequest =
    buildBalloonMutateDataRequest(
        config = config.copy(forms = listOf(form)),
        form = form,
        result = result,
        entries = entries,
        submissionId = "sub-1",
        clientId = "client-1",
        baseSeq = 1L,
        nowEpochSeconds = 1_760_000_000L,
      )
      .first

  private fun entityUpsert(request: MutateDataRequest): EntityRecord =
    assertNotNull(request.mutations.firstNotNullOfOrNull { it.entity_mutation?.upsert })
}

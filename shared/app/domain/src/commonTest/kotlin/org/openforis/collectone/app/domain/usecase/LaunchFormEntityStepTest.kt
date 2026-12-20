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
package org.openforis.collectone.app.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.proto.forms.FormDef

/** When a Form opened without a map feature asks the collector to pick one. */
class LaunchFormEntityStepTest {
  private val launchForm = LaunchFormUseCase()

  private fun form(targetDatasetId: String) =
    FormPreviewItem(
      id = "visit",
      title = "Visit",
      description = "",
      version = "1",
      targetDatasetId = targetDatasetId,
      targetDatasetName = targetDatasetId,
      questionCount = 0,
      collectDataButtonLabel = "",
    )

  private fun entity(id: String, datasetId: String) =
    GeospatialEntityItem(
      id = id,
      label = id,
      datasetId = datasetId,
      datasetName = datasetId,
      layerId = "layer-$datasetId",
      geoId = "",
      geometry = null,
      areaHectares = 0.0,
      perimeterMeters = 0,
      colorArgb = 0,
      properties = emptyMap(),
      submissions = emptyList(),
    )

  private val parcel = entity("parcel-1", "parcels")
  private val plot = entity("plot-1", "plots")
  private val entities = listOf(parcel, plot)
  private val parcelForm = form("parcels")
  private val customFormDef = FormDef(form_id = "custom")

  private fun FormDef.hasEntityRefStep(): Boolean =
    model?.bindings.orEmpty().any { it.field_path == LaunchFormUseCase.ENTITY_REF_FIELD_PATH }

  @Test
  fun withoutEntity_addsTheStepOverTheFormsTargetFeatures() {
    val launch = launchForm.withoutEntity(null, parcelForm, entities, canCollectData = true)

    assertTrue(launch.formDef.hasEntityRefStep())
    assertEquals(null, launch.entityId)
    assertEquals(
      launchForm(
        customFormDef = null,
        form = parcelForm,
        candidateEntities = listOf(parcel),
        includeEntityRefStep = true,
      ),
      launch,
    )
  }

  @Test
  fun withoutEntity_whenTheCollectorMayNotCollectData_offersNoFeatures() {
    assertEquals(
      launchForm(
        customFormDef = null,
        form = parcelForm,
        candidateEntities = emptyList(),
        includeEntityRefStep = true,
      ),
      launchForm.withoutEntity(null, parcelForm, entities, canCollectData = false),
    )
  }

  @Test
  fun withoutEntity_forAFormWithoutATarget_addsNoStep() {
    val launch = launchForm.withoutEntity(null, form(targetDatasetId = ""), entities, true)

    assertFalse(launch.formDef.hasEntityRefStep())
  }

  @Test
  fun relaunch_keepsTheStepAndTheFeatureAlreadyPicked() {
    val launch =
      launchForm.relaunch(
        customFormDef = customFormDef,
        isPreset = false,
        form = parcelForm,
        entities = entities,
        canCollectData = true,
        wasLaunchedWithoutEntity = true,
        pickedEntityId = parcel.id,
      )

    assertTrue(launch.formDef.hasEntityRefStep())
    assertEquals(
      launchForm(
        customFormDef = customFormDef,
        form = parcelForm,
        candidateEntities = listOf(parcel),
        includeEntityRefStep = true,
        defaultSelectedEntityId = parcel.id,
      ),
      launch,
    )
  }

  @Test
  fun relaunch_runsAPresetAsItIs() {
    val launch =
      launchForm.relaunch(
        customFormDef = customFormDef,
        isPreset = true,
        form = parcelForm,
        entities = entities,
        canCollectData = true,
        wasLaunchedWithoutEntity = true,
        pickedEntityId = null,
      )

    assertEquals(customFormDef, launch.formDef)
  }

  @Test
  fun relaunch_withTheFormsOwnDefinition_addsTheStepEvenForAPreset() {
    val launch =
      launchForm.relaunch(
        customFormDef = null,
        isPreset = true,
        form = parcelForm,
        entities = entities,
        canCollectData = true,
        wasLaunchedWithoutEntity = true,
        pickedEntityId = null,
      )

    assertTrue(launch.formDef.hasEntityRefStep())
  }

  @Test
  fun relaunch_ofAFormOpenedOnAFeature_addsNoStep() {
    val launch =
      launchForm.relaunch(
        customFormDef = customFormDef,
        isPreset = false,
        form = parcelForm,
        entities = entities,
        canCollectData = true,
        wasLaunchedWithoutEntity = false,
        pickedEntityId = parcel.id,
      )

    assertEquals(customFormDef, launch.formDef)
  }
}

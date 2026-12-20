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
package org.openforis.collectone.app.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which Forms record data about which map features. */
class FormEligibilityTest {
  private fun form(
    id: String,
    targetDatasetId: String,
    availability: FormAvailability = FormAvailability.BOTH,
    hasEntitySelectQuestion: Boolean = true,
  ) =
    FormPreviewItem(
      id = id,
      title = id,
      description = "",
      version = "1",
      targetDatasetId = targetDatasetId,
      targetDatasetName = targetDatasetId,
      questionCount = 1,
      collectDataButtonLabel = "",
      availability = availability,
      hasEntitySelectQuestion = hasEntitySelectQuestion,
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

  @Test
  fun accepts_featuresOfTheTargetDataset_andAnythingWithoutATarget() {
    assertTrue(form("visit", "parcels").accepts(parcel))
    assertFalse(form("visit", "parcels").accepts(plot))
    assertTrue(form("field-log", targetDatasetId = "").accepts(plot))
  }

  @Test
  fun targetEntities_areTheFeaturesOfTheTargetDataset() {
    val entities = listOf(parcel, plot)

    assertEquals(listOf(parcel), form("visit", "parcels").targetEntities(entities))
    assertEquals(emptyList(), form("field-log", targetDatasetId = "").targetEntities(entities))
  }

  @Test
  fun selectableEntities_areTheTargetFeatures_whenTheCollectorMayCollectData() {
    val entities = listOf(parcel, plot)

    assertEquals(
      listOf(parcel),
      form("visit", "parcels").selectableEntities(entities, canCollectData = true),
    )
    assertEquals(
      emptyList(),
      form("visit", "parcels").selectableEntities(entities, canCollectData = false),
    )
    assertEquals(
      emptyList(),
      form("field-log", targetDatasetId = "").selectableEntities(entities, canCollectData = true),
    )
  }

  @Test
  fun recordingDataAbout_onMobile_isEveryMobileFormTargetingTheDataset() {
    val forms =
      listOf(
        form("visit", "parcels", hasEntitySelectQuestion = false),
        form("web-only", "parcels", FormAvailability.WEB),
        form("plot-check", "plots"),
        form("field-log", targetDatasetId = ""),
      )

    assertEquals(listOf("visit"), forms.recordingDataAbout(parcel, onWeb = false).map { it.id })
  }

  @Test
  fun recordingDataAbout_onTheWeb_alsoNeedsTheFormToAskForTheFeature() {
    val forms =
      listOf(
        form("visit", "parcels"),
        form("no-select", "parcels", hasEntitySelectQuestion = false),
        form("mobile-only", "parcels", FormAvailability.MOBILE),
        form("plot-check", "plots"),
      )

    assertEquals(listOf("visit"), forms.recordingDataAbout(parcel, onWeb = true).map { it.id })
  }
}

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
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.openforis.collectone.map.Geometry
import org.openforis.collectone.map.LatLng

class GeospatialEntityStatusTest {
  private fun entity(properties: Map<String, String>) =
    GeospatialEntityItem(
      id = "e1",
      label = "Plot 1",
      datasetId = "plots",
      datasetName = "Plots",
      layerId = "plots",
      geoId = "",
      geometry = Geometry.Point(LatLng(-0.4198, 36.9512)),
      areaHectares = 0.0,
      perimeterMeters = 0,
      colorArgb = 0xFF2E7D32L,
      properties = properties,
      submissions = emptyList(),
    )

  @Test
  fun noSymbolOrStatus_hasNoWorkflowStatus() {
    val e = entity(mapOf("marker-color" to "#1565C0", "status" to "  "))

    assertFalse(e.hasWorkflowStatus)
    assertEquals("", e.workflowStatus)
    assertEquals("", e.mapStatusSummaryBadge)
  }

  @Test
  fun canonicalSymbolWithoutStatus_derivesStatusLabel() {
    val e = entity(mapOf("marker-symbol" to "◐"))

    assertTrue(e.hasWorkflowStatus)
    assertEquals("In progress", e.workflowStatus)
    assertEquals("◐ In progress", e.mapStatusSummaryBadge)
  }

  @Test
  fun customSymbolWithoutStatus_showsSymbolOnly() {
    val e = entity(mapOf("marker-symbol" to "★"))

    assertTrue(e.hasWorkflowStatus)
    assertEquals("", e.workflowStatus)
    assertEquals("★", e.mapStatusSummaryBadge)
  }

  @Test
  fun statusWithoutSymbol_showsStatusOnly() {
    val e = entity(mapOf("status" to "Needs review"))

    assertTrue(e.hasWorkflowStatus)
    assertEquals("Needs review", e.workflowStatus)
    assertEquals("Needs review", e.mapStatusSummaryBadge)
  }

  @Test
  fun cluster_omitsFeaturesWithoutSymbolFromStatusChipsButCountsThem() {
    val features =
      listOf(
          entity(mapOf("marker-symbol" to "✓")).copy(id = "a"),
          entity(mapOf("marker-symbol" to "○")).copy(id = "b"),
          entity(emptyMap()).copy(id = "c"),
          entity(mapOf("status" to "")).copy(id = "d"),
        )
        .toClusterFeatures(SurveyMapAnchor.DEFAULT)
    val cluster =
      MapFeatureCluster(
        id = "cluster",
        normalizedX = 0f,
        normalizedY = 0f,
        features = features,
        symbolGroups = groupClusterFeaturesByMarkerSymbol(features),
      )

    assertEquals(4, cluster.entityFeatureCount)
    assertEquals(listOf("✓", "○"), cluster.entityFeatureStatusChipGroups.map { it.markerSymbol })
    assertEquals(
      listOf(ClusterMarkerStatus.COMPLETED, ClusterMarkerStatus.PENDING),
      cluster.entityFeatureStatusChipGroups.map { it.status },
    )
    assertEquals(2, cluster.noMarkerSymbolCount)
  }

  @Test
  fun statusFilterOptions_returnsOrderedOptionsWhenStatusIsUsed() {
    val entities =
      listOf(
        entity(mapOf("marker-symbol" to "✓", "status" to "Completed")).copy(id = "e1"),
        entity(mapOf("marker-symbol" to "◐", "status" to "In progress")).copy(id = "e2"),
        entity(mapOf("marker-symbol" to "○", "status" to "Pending")).copy(id = "e3"),
        entity(mapOf("marker-symbol" to "◐", "status" to "In progress")).copy(id = "e4"),
      )

    assertTrue(entities.usesWorkflowStatus)
    val options = entities.statusFilterOptions()
    assertEquals(
      listOf("○ Pending", "◐ In progress", "✓ Completed"),
      options.map { it.badgeText },
    )
    assertEquals(listOf(1, 2, 1), options.map { it.count })
  }

  @Test
  fun statusFilterOptions_returnsEmptyWhenStatusIsNotUsed() {
    val entities =
      listOf(
        entity(mapOf("land_use" to "Cropland")).copy(id = "e1"),
        entity(mapOf("land_use" to "Forest")).copy(id = "e2"),
      )

    assertFalse(entities.usesWorkflowStatus)
    assertTrue(entities.statusFilterOptions().isEmpty())
  }

  @Test
  fun matchesStatusFilter_matchesStatusKeyOrSummaryBadgeCaseInsensitively() {
    val pending = entity(mapOf("marker-symbol" to "○", "status" to "Pending"))
    val noStatus = entity(mapOf("land_use" to "Cropland"))

    assertTrue(pending.matchesStatusFilter(null))
    assertTrue(pending.matchesStatusFilter(""))
    assertTrue(pending.matchesStatusFilter("Pending"))
    assertTrue(pending.matchesStatusFilter("pending"))
    assertTrue(pending.matchesStatusFilter("○ Pending"))
    assertFalse(pending.matchesStatusFilter("Completed"))
    assertTrue(noStatus.matchesStatusFilter(null))
    assertFalse(noStatus.matchesStatusFilter("Pending"))
  }

  @Test
  fun matchesStatusFilter_ignoresCaseAndSurroundingAndRepeatedWhitespace() {
    val inProgress = entity(mapOf("marker-symbol" to "◐", "status" to "In progress"))

    assertTrue(inProgress.matchesStatusFilter("  IN PROGRESS "))
    assertTrue(inProgress.matchesStatusFilter("in   progress"))
    assertTrue(inProgress.matchesStatusFilter("In\tprogress"))
    // Words are not joined: whitespace between words still separates them.
    assertFalse(inProgress.matchesStatusFilter("Inprogress"))
  }

  @Test
  fun statusLabelKey_ignoresCaseAndSurroundingAndRepeatedWhitespace() {
    assertEquals("completed", statusLabelKey(" Completed  "))
    assertEquals(statusLabelKey("In progress"), statusLabelKey("  in   PROGRESS"))
    assertNotEquals(statusLabelKey("In progress"), statusLabelKey("Inprogress"))
    assertEquals("", statusLabelKey("   "))
  }

  @Test
  fun unionStatusFilterChips_showsOneChipPerLabelAcrossLayersSortedAlphabetically() {
    val plotOptions =
      listOf(
        EntityStatusFilterOption(status = "Pending", symbol = "○"),
        EntityStatusFilterOption(status = "Completed", symbol = "✓"),
      )
    val treeOptions =
      listOf(
        EntityStatusFilterOption(status = "Completed", symbol = "★"),
        EntityStatusFilterOption(status = "Flagged", symbol = "✕"),
        EntityStatusFilterOption(status = "approved"),
      )

    assertEquals(
      listOf("approved", "Completed", "Flagged", "Pending"),
      unionStatusFilterChips(plotOptions + treeOptions).map { it.status },
    )
  }

  @Test
  fun unionStatusFilterChips_mergesLabelsDifferingInCaseOrWhitespaceKeepingTheFirstSpelling() {
    val options =
      listOf(
        EntityStatusFilterOption(status = "In progress"),
        EntityStatusFilterOption(status = " in  PROGRESS "),
        EntityStatusFilterOption(status = "  Done"),
        EntityStatusFilterOption(status = "   "),
      )

    assertEquals(listOf("Done", "In progress"), unionStatusFilterChips(options).map { it.status })
  }

  @Test
  fun unionStatusFilterChips_selectsTheChipOfTheSelectedStatusAndKeepsAnUnknownOne() {
    val options =
      listOf(
        EntityStatusFilterOption(status = "Pending"),
        EntityStatusFilterOption(status = "Completed"),
      )

    assertEquals(
      listOf(StatusFilterChip("Completed", isSelected = true), StatusFilterChip("Pending")),
      unionStatusFilterChips(options, selectedStatus = " completed"),
    )
    assertTrue(unionStatusFilterChips(options, selectedStatus = " ").none { it.isSelected })
    // A selected status no option has (e.g. after its last entity changed status) keeps a chip, so
    // the filter can be cleared.
    assertEquals(
      listOf(
        StatusFilterChip("Completed"),
        StatusFilterChip("Flagged", isSelected = true),
        StatusFilterChip("Pending"),
      ),
      unionStatusFilterChips(options, selectedStatus = "Flagged"),
    )
  }

  @Test
  fun sameLabelWithDifferentColorsInTwoLayers_isOneChipMatchingBothLayers() {
    val greenCompletedPlot =
      entity(mapOf("status" to "Completed", "marker-symbol" to "✓", "marker-color" to "#2E7D32"))
        .copy(id = "plot-1", datasetId = "plots")
    val blueCompletedTree =
      entity(mapOf("status" to "completed ", "marker-symbol" to "★", "marker-color" to "#1565C0"))
        .copy(id = "tree-1", datasetId = "trees")
    val pendingTree =
      entity(mapOf("status" to "Pending", "marker-symbol" to "○"))
        .copy(
          id = "tree-2",
          datasetId = "trees",
        )
    val entities = listOf(greenCompletedPlot, blueCompletedTree, pendingTree)
    assertNotEquals(greenCompletedPlot.markerColorArgb, blueCompletedTree.markerColorArgb)

    val chips = entities.surveyStatusFilterChips()

    assertEquals(listOf("Completed", "Pending"), chips.map { it.status })
    assertEquals(
      listOf("plot-1", "tree-1"),
      entities.filter { it.matchesStatusFilter(chips.first().status) }.map { it.id },
    )
  }

  @Test
  fun surveyStatusFilterChips_mergesConfiguredOptionsAndHidesAHomogeneousSingleStatus() {
    val completedOnly = listOf(entity(mapOf("status" to "Completed", "marker-symbol" to "✓")))
    assertTrue(completedOnly.surveyStatusFilterChips().isEmpty())
    assertEquals(
      listOf(StatusFilterChip("Completed"), StatusFilterChip("Pending", isSelected = true)),
      completedOnly.surveyStatusFilterChips(selectedStatus = "Pending"),
    )

    val configured =
      listOf(
        EntityStatusFilterOption(status = "Pending", symbol = "○"),
        EntityStatusFilterOption(status = "Completed", symbol = "✓"),
      )
    assertEquals(
      listOf("Completed", "Pending"),
      completedOnly.surveyStatusFilterChips(configuredOptions = configured).map { it.status },
    )

    val mixedWithUnset =
      listOf(
        entity(mapOf("status" to "Completed", "marker-symbol" to "✓")),
        entity(emptyMap()),
      )
    assertEquals(listOf("Completed"), mixedWithUnset.surveyStatusFilterChips().map { it.status })
  }

  @Test
  fun surveyStatusFilterChips_areEmptyWhenStatusIsNotUsedEvenWithASelectedStatus() {
    val entities = listOf(entity(mapOf("land_use" to "Cropland")))

    assertTrue(entities.surveyStatusFilterChips(selectedStatus = "Pending").isEmpty())
  }
}

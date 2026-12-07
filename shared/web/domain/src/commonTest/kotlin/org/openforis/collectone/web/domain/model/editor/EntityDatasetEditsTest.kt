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
package org.openforis.collectone.web.domain.model.editor

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.EntityRow
import org.openforis.collectone.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.map.LatLng

class EntityDatasetEditsTest {
  private val table =
    EntityDataset(
      key = "d1",
      kind = DatasetKind.DATA_TABLE,
      id = "farmers",
      displayName = "Farmers",
      keyProperty = "id",
      labelProperty = "name",
      properties = listOf(EntityProperty("id", "ID"), EntityProperty("name", "Name")),
      rows = listOf(EntityRow("r1", mapOf("id" to "FAR-1", "name" to "Wanjiru"), emptyList())),
    )
  private val layer = table.copy(kind = DatasetKind.MAP_LAYER)
  private val generated = layer.copy(generator = SampleDesignConfig())
  private val triangle = listOf(LatLng(0.0, 0.0), LatLng(0.0, 1.0), LatLng(1.0, 1.0))

  @Test
  fun withNewProperty_namesItUniquely() {
    val once = table.withNewProperty("New property")
    val twice = once.withNewProperty("New property")

    assertEquals(EntityProperty("property", "New property"), once.properties.last())
    assertEquals(4, twice.properties.map { it.name }.distinct().size)
    assertNotEquals("property", twice.properties.last().name)
  }

  @Test
  fun withoutProperty_dropsItsValues_andPassesKeyAndLabelRolesOn() {
    val withoutKey = table.withoutProperty(0)
    val withoutLabel = table.withoutProperty(1)

    assertEquals(listOf("name"), withoutKey.properties.map { it.name })
    assertEquals("name", withoutKey.keyProperty)
    assertEquals(mapOf("name" to "Wanjiru"), withoutKey.rows.single().values)
    assertEquals("id", withoutLabel.labelProperty)
    assertEquals("id", withoutLabel.keyProperty)
    assertEquals("", withoutKey.withoutProperty(0).keyProperty)
    assertSame(table, table.withoutProperty(5))
  }

  @Test
  fun labelPropertyOptions_offerAReadableKey_butNotUuids() {
    val remote = EntityProperty("region", "Region")
    val uuid = "0b6f1c2e-8a4d-4c3b-9e1f-2a7d5c6b8e90"

    // The table's key holds codes (FAR-1), so it can label.
    assertEquals(listOf("id", "name"), table.labelPropertyOptions().map { it.name })
    assertEquals(
      listOf("id", "name", "region"),
      table.labelPropertyOptions(listOf(remote, EntityProperty("id", "ID"))).map { it.name },
    )
    // A key holding UUIDs can't.
    val uuidKeyed =
      table.copy(rows = listOf(EntityRow("r1", mapOf("id" to uuid, "name" to "W"), emptyList())))
    assertEquals(listOf("name"), uuidKeyed.labelPropertyOptions().map { it.name })
    // Nor can the key of a dataset whose Form doesn't ask for it: new rows get a UUID.
    val nameOnly =
      EditorForm(
        formId = "f",
        title = "F",
        questions = listOf(EditorQuestion("q1", "name", EditorQuestionType.TEXT, "Name")),
      )
    assertEquals(
      listOf("name"),
      table.labelPropertyOptions(linkedForm = nameOnly).map { it.name },
    )
  }

  @Test
  fun withLabelProperty_addsAMissingProperty_andRefusesUuids() {
    val remote = EntityProperty("region", "Region")
    val uuid = "0b6f1c2e-8a4d-4c3b-9e1f-2a7d5c6b8e90"
    val relabeled = table.withLabelProperty(remote)

    assertEquals("region", relabeled.labelProperty)
    assertEquals(listOf("id", "name", "region"), relabeled.properties.map { it.name })
    assertEquals("id", table.withLabelProperty(EntityProperty("id", "ID")).labelProperty)
    val uuidKeyed =
      table.copy(rows = listOf(EntityRow("r1", mapOf("id" to uuid, "name" to "W"), emptyList())))
    assertSame(uuidKeyed, uuidKeyed.withLabelProperty(EntityProperty("id", "ID")))
  }

  @Test
  fun withNewRow_generatesAKeyValue_andOnlyMapLayersGetAShape() {
    val tableRow = table.withNewRow("r2", at = LatLng(1.0, 2.0), geometry = triangle).rows.last()
    val drawn = layer.withNewRow("r2", at = null, geometry = triangle).rows.last()
    val placed = layer.withNewRow("r2", at = LatLng(1.0, 2.0), geometry = null).rows.last()

    assertEquals(EntityRow("r2", mapOf("id" to "FAR-2"), emptyList()), tableRow)
    assertEquals(triangle, drawn.geometry)
    assertTrue(placed.geometry.isNotEmpty())
    // A generated key value that is taken is made unique.
    val taken = table.copy(rows = table.rows.map { it.copy(values = mapOf("id" to "FAR-2")) })
    assertNotEquals("FAR-2", taken.withNewRow("r2", null, null).rows.last().values["id"])
  }

  @Test
  fun cellsShapesAndRows_changeOnlyTheNamedRow() {
    val two = layer.withNewRow("r2", at = null, geometry = triangle)

    assertEquals("Njeri", two.withCell("r1", "name", "Njeri").rows.first().values["name"])
    assertEquals(two.rows.last(), two.withCell("r1", "name", "Njeri").rows.last())
    assertEquals(triangle, two.withRowGeometry("r1", triangle).rows.first().geometry)
    assertEquals(listOf("r2"), two.withoutRow("r1").rows.map { it.key })
    // The plots of a generated layer come from its design, so their shapes can't be changed.
    assertSame(generated, generated.withRowGeometry("r1", triangle))
  }

  @Test
  fun withSampleDesign_aSpacingSetByHandStopsFollowingTheArea() {
    val auto = generated.copy(generator = SampleDesignConfig(gridSpacingAuto = true))
    val spacing = auto.generator!!.gridSpacingM

    val byHand = auto.withSampleDesign { it.copy(gridSpacingM = spacing + 10) }
    val suggested =
      auto.copy(generator = auto.generator!!.copy(gridSpacingAuto = false)).withSampleDesign {
        it.copy(gridSpacingM = spacing + 10, gridSpacingAuto = true)
      }
    val other = auto.withSampleDesign { it.copy(seed = 7) }

    assertFalse(byHand.generator!!.gridSpacingAuto)
    assertEquals(spacing + 10, byHand.generator!!.gridSpacingM)
    assertTrue(suggested.generator!!.gridSpacingAuto)
    assertTrue(other.generator!!.gridSpacingAuto)
    assertEquals(7, other.generator!!.seed)
    assertSame(layer, layer.withSampleDesign { it.copy(seed = 7) })
  }

  @Test
  fun withNewSeed_drawsTheSeedFromTheGivenSource() {
    val seed = SampleDesignConfig().withNewSeed(Random(42)).seed

    assertEquals(Random(42).nextLong(1, 1_000_000), seed)
    assertTrue(seed in 1 until 1_000_000)
  }

  @Test
  fun withGeneratedPlots_takesRowsShapeTypeAndRunRecord_keepingItsOwnDesign() {
    val design = SampleDesignConfig(seed = 3)
    val result =
      generated.copy(
        rows = listOf(EntityRow("p1", mapOf("id" to "P-1"), triangle)),
        generator = SampleDesignConfig(seed = 99),
      )

    val own = generated.copy(generator = design).withGeneratedPlots(result, SampleDesignConfig())
    val fallback = layer.withGeneratedPlots(result, design)

    assertEquals(result.rows, own.rows)
    assertEquals(result.geometryType, own.geometryType)
    assertEquals(design.copy(lastRun = result.generator?.lastRun), own.generator)
    assertEquals(design.copy(lastRun = result.generator?.lastRun), fallback.generator)
  }
}

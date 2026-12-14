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

import kotlin.test.Test
import kotlin.test.assertEquals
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

  private val nameOnlyForm =
    EditorForm(
      formId = "f",
      title = "F",
      questions = listOf(EditorQuestion("q1", "name", EditorQuestionType.TEXT, "Name")),
    )

  @Test
  fun labelPropertyOptions_offerAReadableKey_butNotTheEntityId() {
    val remote = EntityProperty("region", "Region")

    // The table's key holds codes (FAR-1), so it can label.
    assertEquals(listOf("id", "name"), table.labelPropertyOptions().map { it.name })
    assertEquals(
      listOf("id", "name", "region"),
      table.labelPropertyOptions(listOf(remote, EntityProperty("id", "ID"))).map { it.name },
    )
    // The key of a dataset whose Form doesn't ask for it stands for entity UUIDs, so it can't.
    assertEquals(
      listOf("name"),
      table.labelPropertyOptions(linkedForm = nameOnlyForm).map { it.name },
    )
  }

  @Test
  fun withLabelProperty_addsAMissingProperty_andRefusesTheEntityId() {
    val remote = EntityProperty("region", "Region")
    val relabeled = table.withLabelProperty(remote)

    assertEquals("region", relabeled.labelProperty)
    assertEquals(listOf("id", "name", "region"), relabeled.properties.map { it.name })
    assertEquals("id", table.withLabelProperty(EntityProperty("id", "ID")).labelProperty)
    assertSame(table, table.withLabelProperty(EntityProperty("id", "ID"), nameOnlyForm))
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
  }
}

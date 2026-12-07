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
package org.openforis.collectone.app.domain.validation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.editor.DatasetIds
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorIssueMessage
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.PropertyType
import org.openforis.collectone.app.domain.model.messageKey
import org.openforis.collectone.map.GeometryType

class EntityDatasetValidatorTest {
  private fun mapLayer(displayName: String) =
    EntityDataset(
      key = "d1",
      kind = DatasetKind.MAP_LAYER,
      id = DatasetIds.forName(displayName, takenIds = emptyList()),
      displayName = displayName,
      geometryType = GeometryType.POINT,
      keyProperty = "id",
      labelProperty = "id",
      properties = listOf(EntityProperty("id", "ID", PropertyType.TEXT, required = true)),
    )

  @Test
  fun validate_rejectsEmptyDisplayNameWithNameRequired() {
    val issues = EntityDatasetValidator.validate(mapLayer(displayName = ""))
    assertTrue(issues.any { it.message.messageKey == EditorIssueMessage.NAME_REQUIRED })
  }

  @Test
  fun validate_rejectsWhitespaceOnlyDisplayNameWithNameRequired() {
    val issues = EntityDatasetValidator.validate(mapLayer(displayName = "   "))
    assertTrue(issues.any { it.message.messageKey == EditorIssueMessage.NAME_REQUIRED })
  }

  @Test
  fun validate_acceptsNonBlankDisplayName() {
    val issues = EntityDatasetValidator.validate(mapLayer(displayName = "Field plots"))
    assertEquals(emptyList(), issues)
  }
}

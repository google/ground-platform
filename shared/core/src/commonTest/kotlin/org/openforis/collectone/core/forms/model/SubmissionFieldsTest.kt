/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.openforis.collectone.proto.forms.DataType

class SubmissionFieldsTest {
  private fun field(
    canonicalPath: String = "/data/tree_height",
    relativePath: String = "tree_height",
    dataType: DataType = DataType.DATA_TYPE_STRING,
    isEmpty: Boolean = false,
    isRelevant: Boolean = true,
  ) =
    FieldState(
      canonicalPath = canonicalPath,
      relativePath = relativePath,
      binding = null,
      dataType = dataType,
      value = null,
      rawValue = null,
      isEmpty = isEmpty,
      isRelevant = isRelevant,
      isRequired = false,
      isReadOnly = false,
      isCalculated = false,
      validationStatus = ValidationStatus.Valid,
    )

  @Test
  fun answeredRelevantQuestion_isListed() {
    assertTrue(field().isAnsweredQuestion)
    assertTrue(
      field(canonicalPath = "/data/trees[2]/height", relativePath = "trees/height")
        .isAnsweredQuestion
    )
  }

  @Test
  fun emptyOrNonRelevantField_isNotListed() {
    assertFalse(field(isEmpty = true).isAnsweredQuestion)
    assertFalse(field(isRelevant = false).isAnsweredQuestion)
  }

  @Test
  fun containerNode_isNotListed() {
    assertFalse(field(dataType = DataType.DATA_TYPE_MESSAGE).isAnsweredQuestion)
  }

  @Test
  fun metadataAndInternalFields_areNotListed() {
    assertFalse(
      field(canonicalPath = "/data/meta/instanceID", relativePath = "meta/instanceID")
        .isAnsweredQuestion
    )
    assertFalse(
      field(canonicalPath = "/data/meta/audit", relativePath = "meta/audit").isAnsweredQuestion
    )
    assertFalse(
      field(canonicalPath = "/data/meta/instanceID", relativePath = "").isAnsweredQuestion
    )
    assertFalse(
      field(canonicalPath = "/data/__version", relativePath = "__version").isAnsweredQuestion
    )
  }

  @Test
  fun fieldNamedLikeMetadata_isListed() {
    assertTrue(
      field(canonicalPath = "/data/metadata", relativePath = "metadata").isAnsweredQuestion
    )
  }

  @Test
  fun fallbackQuestionLabel_isLastPathSegmentWithSpaces() {
    assertEquals("tree height", field().fallbackQuestionLabel)
    assertEquals(
      "height",
      field(canonicalPath = "/data/trees[2]/height", relativePath = "trees/height")
        .fallbackQuestionLabel,
    )
  }
}

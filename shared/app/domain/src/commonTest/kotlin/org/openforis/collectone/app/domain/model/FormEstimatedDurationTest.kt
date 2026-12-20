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
package org.openforis.collectone.app.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals

class FormEstimatedDurationTest {
  private fun form(questionCount: Int) =
    FormPreviewItem(
      id = "form",
      title = "Form",
      description = "",
      version = "1",
      targetDatasetId = "",
      targetDatasetName = "",
      questionCount = questionCount,
      collectDataButtonLabel = "",
    )

  @Test
  fun estimatedMinutes_isTwoMinutesPerQuestion() {
    assertEquals(2, ESTIMATED_MINUTES_PER_QUESTION)
    assertEquals(24, form(questionCount = 12).estimatedMinutes)
    assertEquals(2, form(questionCount = 1).estimatedMinutes)
  }

  @Test
  fun estimatedMinutes_isZeroForAFormWithoutQuestions() {
    assertEquals(0, form(questionCount = 0).estimatedMinutes)
  }
}

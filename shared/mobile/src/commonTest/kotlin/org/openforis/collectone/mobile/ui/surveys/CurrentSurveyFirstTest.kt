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
package org.openforis.collectone.mobile.ui.surveys

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.app.domain.model.SurveyPreviewItem

/** [currentSurveyFirst] lists the survey the user has open before the other downloaded surveys. */
class CurrentSurveyFirstTest {
  private fun survey(id: String) =
    SurveyPreviewItem(
      id = id,
      title = id,
      description = "",
      location = "",
      isDownloaded = true,
      entityCount = 0,
    )

  private val surveys = listOf(survey("a"), survey("b"), survey("c"))

  @Test
  fun currentSurvey_movesToTheTop_andTheOthersKeepTheirOrder() {
    assertEquals(listOf("c", "a", "b"), currentSurveyFirst(surveys, "c").map { it.id })
    assertEquals(listOf("b", "a", "c"), currentSurveyFirst(surveys, "b").map { it.id })
  }

  @Test
  fun currentSurveyAlreadyFirst_keepsTheOrder() {
    assertEquals(surveys, currentSurveyFirst(surveys, "a"))
  }

  @Test
  fun noCurrentSurvey_keepsTheOrder() {
    assertEquals(surveys, currentSurveyFirst(surveys, ""))
    assertEquals(surveys, currentSurveyFirst(surveys, "not-downloaded"))
  }
}

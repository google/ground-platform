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
package org.openforis.collectone.v2.web.domain.model.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.v2.app.domain.model.editor.EditorDataset
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.v2.app.domain.model.editor.EntityIdSource
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode

/**
 * How a Form that updates features finds the feature to update ([SaveToModeSwitch.withIdSource]).
 */
class SaveToIdSourceTest {
  private val farmers =
    EditorDataset(
      id = "farmers",
      displayName = "Farmers",
      isMapLayer = false,
      keyProperty = "farmer_id",
      labelProperty = "name",
      properties = emptyList(),
    )

  private val updatesFarmers =
    EditorSaveTo(
      mode = SaveToMode.UPDATE,
      targetDatasetId = "farmers",
      idSource = EntityIdSource.SELECTED_FEATURE,
    )

  private fun form(saveTo: EditorSaveTo) =
    EditorForm(
      formId = "visit",
      title = "Visit",
      questions =
        listOf(
          EditorQuestion("q1", "photo", EditorQuestionType.PHOTO, "Photo"),
          EditorQuestion("q2", "name", EditorQuestionType.TEXT, "Name"),
          EditorQuestion("q3", "farmer_id", EditorQuestionType.TEXT, "Farmer ID"),
        ),
      saveTo = saveTo,
    )

  @Test
  fun byQuestion_defaultsToTheQuestionNamedLikeTheKeyProperty() {
    assertEquals(
      updatesFarmers.copy(
        idSource = EntityIdSource.QUESTION,
        idQuestionKey = "q3",
        idMatchProperty = "farmer_id",
      ),
      SaveToModeSwitch.withIdSource(form(updatesFarmers), farmers, EntityIdSource.QUESTION),
    )
  }

  @Test
  fun byQuestion_keepsTheQuestionAndPropertyAlreadyChosen() {
    val chosen = updatesFarmers.copy(idQuestionKey = "q2", idMatchProperty = "name")
    assertEquals(
      chosen.copy(idSource = EntityIdSource.QUESTION),
      SaveToModeSwitch.withIdSource(form(chosen), farmers, EntityIdSource.QUESTION),
    )
  }

  @Test
  fun byQuestion_replacesAChosenQuestionTheFormNoLongerHas() {
    val stale = updatesFarmers.copy(idQuestionKey = "gone", idMatchProperty = "name")
    assertEquals(
      stale.copy(idSource = EntityIdSource.QUESTION, idQuestionKey = "q3"),
      SaveToModeSwitch.withIdSource(form(stale), farmers, EntityIdSource.QUESTION),
    )
  }

  @Test
  fun withoutATarget_orForAnotherSource_onlyTheSourceChanges() {
    assertEquals(
      updatesFarmers.copy(idSource = EntityIdSource.QUESTION),
      SaveToModeSwitch.withIdSource(form(updatesFarmers), null, EntityIdSource.QUESTION),
    )
    val byQuestion = updatesFarmers.copy(idSource = EntityIdSource.QUESTION, idQuestionKey = "q2")
    assertEquals(
      byQuestion.copy(idSource = EntityIdSource.SELECTED_FEATURE),
      SaveToModeSwitch.withIdSource(form(byQuestion), farmers, EntityIdSource.SELECTED_FEATURE),
    )
  }
}

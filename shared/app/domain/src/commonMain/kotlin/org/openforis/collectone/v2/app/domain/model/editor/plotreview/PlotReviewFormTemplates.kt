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
package org.openforis.collectone.v2.app.domain.model.editor.plotreview

import org.openforis.collectone.v2.app.domain.model.FormAvailability
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.editor.EditorRelevance
import org.openforis.collectone.v2.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.v2.app.domain.model.editor.MediaSource
import org.openforis.collectone.v2.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode

/** The desk review and field validation Forms a plot review starts from. */
internal object PlotReviewFormTemplates {
  internal fun newDeskForm(formId: String, title: String, layer: EntityDataset): EditorForm =
    EditorForm(
      formId = formId,
      title = title,
      questions =
        listOf(
          EditorQuestion(
            key = "q1",
            name = PlotReviewWorkflow.DESK_LAND_COVER,
            type = EditorQuestionType.SELECT_ONE,
            label = "Land cover on imagery",
            required = true,
            choices = PlotReviewWorkflow.LAND_COVER_CHOICES,
          )
        ),
      saveTo = EditorSaveTo(mode = SaveToMode.UPDATE, targetDatasetId = layer.id),
      availability = FormAvailability.WEB,
      ctaLabel = "Check plot on imagery",
    )

  internal fun newFieldForm(formId: String, title: String, layer: EntityDataset): EditorForm {
    val reachedKey = "q1"
    val ifReached = EditorRelevance(reachedKey, RelevanceOperator.EQUALS, PlotReviewWorkflow.YES)
    return EditorForm(
      formId = formId,
      title = title,
      questions =
        listOf(
          reachedQuestion(reachedKey),
          EditorQuestion(
            key = "q2",
            name = PlotReviewWorkflow.FIELD_LOCATION,
            type = EditorQuestionType.LOCATION,
            label = "Your location at the plot center",
            hint = "Stand at the center of the plot before saving your location.",
            relevance = ifReached,
            capture = GeometryCapture.GPS_ONLY,
          ),
          EditorQuestion(
            key = "q3",
            name = PlotReviewWorkflow.FIELD_LAND_COVER,
            type = EditorQuestionType.SELECT_ONE,
            label = "Land cover on the ground",
            required = true,
            choices = PlotReviewWorkflow.LAND_COVER_CHOICES,
            relevance = ifReached,
          ),
          EditorQuestion(
            key = "q4",
            name = PlotReviewWorkflow.FIELD_PHOTO,
            type = EditorQuestionType.PHOTO,
            label = "Photo of the plot",
            relevance = ifReached,
            mediaSource = MediaSource.CAPTURE_ONLY,
          ),
          EditorQuestion(
            key = "q5",
            name = PlotReviewWorkflow.FIELD_NOTES,
            type = EditorQuestionType.LONG_TEXT,
            label = "Field notes",
          ),
        ),
      saveTo = EditorSaveTo(mode = SaveToMode.UPDATE, targetDatasetId = layer.id),
      availability = FormAvailability.MOBILE,
      ctaLabel = "Verify plot in field",
    )
  }

  internal fun reachedQuestion(key: String) =
    EditorQuestion(
      key = key,
      name = PlotReviewWorkflow.PLOT_REACHED,
      type = EditorQuestionType.SELECT_ONE,
      label = "Could you reach the plot?",
      required = true,
      choices = PlotReviewWorkflow.YES_NO,
    )
}

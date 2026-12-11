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
package org.openforis.collectone.app.domain.model.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaEntityAttributeTest {

  @Test
  fun saveToRules_allowsMediaQuestionsOnMediaAndTextProperties() {
    for (qType in
      listOf(EditorQuestionType.PHOTO, EditorQuestionType.VIDEO, EditorQuestionType.AUDIO)) {
      assertTrue(SaveToRules.isCompatible(qType, EditorPropertyKind.MEDIA), "$qType -> MEDIA")
      assertTrue(SaveToRules.isCompatible(qType, EditorPropertyKind.TEXT), "$qType -> TEXT")
      assertFalse(SaveToRules.isCompatible(qType, EditorPropertyKind.INTEGER), "$qType -> INTEGER")
      assertFalse(SaveToRules.isCompatible(qType, EditorPropertyKind.DATE), "$qType -> DATE")
    }
  }

  @Test
  fun formDatasetLinks_derivesMediaPropertyTypeForPhotoVideoAudio() {
    val form =
      EditorForm(
        formId = "field_media",
        title = "Field Media",
        questions =
          listOf(
            EditorQuestion(
              key = "q1",
              name = "photo",
              type = EditorQuestionType.PHOTO,
              label = "Photo",
            ),
            EditorQuestion(
              key = "q2",
              name = "video",
              type = EditorQuestionType.VIDEO,
              label = "Video",
            ),
            EditorQuestion(
              key = "q3",
              name = "audio",
              type = EditorQuestionType.AUDIO,
              label = "Audio",
            ),
          ),
      )
    val props = FormDatasetLinks.formProperties(form, DatasetKind.DATA_TABLE)
    assertEquals(
      listOf(PropertyType.MEDIA, PropertyType.MEDIA, PropertyType.MEDIA),
      props.map { it.type },
    )
    assertTrue(PropertyType.MEDIA.accepts("photo_123.jpg"))
  }
}

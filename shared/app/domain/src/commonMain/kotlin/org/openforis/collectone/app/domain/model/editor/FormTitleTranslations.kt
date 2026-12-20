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
package org.openforis.collectone.app.domain.model.editor

// The Form's title and button label per language, like a question's label and hint.

/**
 * The title authored for [language]: [EditorForm.title] when [language] is blank or
 * [defaultLanguage], else its translation, or "" when none has been entered.
 */
fun EditorForm.titleIn(language: String, defaultLanguage: String = "default"): String =
  if (isDefaultEditorLanguage(language, defaultLanguage)) {
    title
  } else {
    lookupEditorTranslation(titleTranslations, language).orEmpty()
  }

/** A copy with the title for [language] set to [value]. */
fun EditorForm.withTitleIn(language: String, defaultLanguage: String, value: String): EditorForm =
  if (isDefaultEditorLanguage(language, defaultLanguage)) {
    copy(title = value)
  } else {
    copy(titleTranslations = updateEditorTranslationMap(titleTranslations, language, value))
  }

/**
 * The custom button label authored for [language]: [EditorForm.collectDataButtonLabel] when
 * [language] is blank or [defaultLanguage], else its translation, or "" when none has been entered.
 */
fun EditorForm.collectDataButtonLabelIn(
  language: String,
  defaultLanguage: String = "default",
): String =
  if (isDefaultEditorLanguage(language, defaultLanguage)) {
    collectDataButtonLabel
  } else {
    lookupEditorTranslation(collectDataButtonLabelTranslations, language).orEmpty()
  }

/** A copy with the custom button label for [language] set to [value]. */
fun EditorForm.withCollectDataButtonLabelIn(
  language: String,
  defaultLanguage: String,
  value: String,
): EditorForm =
  if (isDefaultEditorLanguage(language, defaultLanguage)) {
    copy(collectDataButtonLabel = value)
  } else {
    copy(
      collectDataButtonLabelTranslations =
        updateEditorTranslationMap(collectDataButtonLabelTranslations, language, value)
    )
  }

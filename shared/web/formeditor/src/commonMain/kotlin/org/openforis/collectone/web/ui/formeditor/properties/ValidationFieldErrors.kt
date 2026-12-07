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
package org.openforis.collectone.web.ui.formeditor.properties

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.validation.rules.ValidationField
import org.openforis.collectone.app.domain.validation.rules.ValidationRules
import org.openforis.collectone.app.ui.text.toUiText

/**
 * What is wrong with each input of a question's validation settings, in the user's language. An
 * input with an entry is shown in its error state with the text under it, so the issues listed at
 * the top of the panel can be found where they are fixed.
 */
internal class ValidationFieldErrors(private val texts: Map<ValidationField, String>) {
  operator fun get(field: ValidationField): String? = texts[field]

  companion object {
    val None = ValidationFieldErrors(emptyMap())
  }
}

/** The [ValidationFieldErrors] of [question] in [form]: one line per issue of each input. */
@Composable
internal fun validationFieldErrors(
  question: EditorQuestion,
  form: EditorForm,
): ValidationFieldErrors =
  ValidationFieldErrors(
    ValidationRules.fieldIssues(question, form).mapValues { (_, issues) ->
      issues.map { it.toUiText().resolve() }.joinToString("\n")
    }
  )

/** The supporting text slot of an input showing [error], or `null` when it has none. */
internal fun errorSupportingText(error: String?): (@Composable () -> Unit)? = error?.let { text ->
  { Text(text) }
}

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
package org.openforis.collectone.v2.web.ui.formeditor.choices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoice
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.FilledTonalButton
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_append
import org.openforis.collectone.v2.web.resources.formeditor_cancel
import org.openforis.collectone.v2.web.resources.formeditor_import_choices
import org.openforis.collectone.v2.web.resources.formeditor_import_choices_message
import org.openforis.collectone.v2.web.resources.formeditor_replace
import org.openforis.collectone.v2.web.ui.formeditor.ChoiceActions
import org.openforis.collectone.v2.web.ui.formeditor.text

/**
 * Asks whether the choices imported from a file replace the question's choices or are added to
 * them.
 */
@Composable
internal fun ImportChoicesDialog(
  imported: List<EditorChoice>,
  question: EditorQuestion,
  choiceActions: ChoiceActions,
  onDismiss: () -> Unit,
) {
  val key = question.key
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(Res.string.formeditor_import_choices)) },
    text = {
      Text(
        pluralStringResource(
          Res.plurals.formeditor_import_choices_message,
          imported.size,
          imported.size,
          question.choices.size,
        )
      )
    },
    confirmButton = {
      Button(
        onClick = {
          choiceActions.importQuestionChoices(key, imported, append = false)
          onDismiss()
        }
      ) {
        Text(stringResource(Res.string.formeditor_replace))
      }
    },
    dismissButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onDismiss) {
          Text(stringResource(Res.string.formeditor_cancel))
        }
        FilledTonalButton(
          onClick = {
            choiceActions.importQuestionChoices(key, imported, append = true)
            onDismiss()
          }
        ) {
          Text(stringResource(Res.string.formeditor_append))
        }
      }
    },
  )
}

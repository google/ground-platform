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
package org.openforis.collectone.v2.web.ui.formeditor.concepts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.controls.Checkbox
import org.openforis.collectone.v2.core.forms.ui.controls.FilledTonalButton
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_cancel
import org.openforis.collectone.v2.web.resources.formeditor_dismiss
import org.openforis.collectone.v2.web.resources.formeditor_template_apply_selected
import org.openforis.collectone.v2.web.resources.formeditor_template_remove_question
import org.openforis.collectone.v2.web.resources.formeditor_template_removed_questions
import org.openforis.collectone.v2.web.resources.formeditor_template_review_changes
import org.openforis.collectone.v2.web.resources.formeditor_template_review_description
import org.openforis.collectone.v2.web.resources.formeditor_template_review_title
import org.openforis.collectone.v2.web.resources.formeditor_template_suggested_additions
import org.openforis.collectone.v2.web.resources.formeditor_template_update_available
import org.openforis.collectone.v2.web.resources.formeditor_template_update_summary
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.TemplateActions
import org.openforis.collectone.v2.web.ui.formeditor.text

/**
 * Human-in-the-loop review banner and dialog when a regulatory or library template (such as EUDR)
 * has suggested question additions or removals for this Form.
 */
@Composable
internal fun TemplateUpdateReviewCard(
  uiState: FormEditorUiState,
  actions: TemplateActions,
  modifier: Modifier = Modifier,
) {
  if (uiState.isReadOnly) return
  val diff = uiState.templateUpdateDiff ?: return
  var dismissedForTemplate by
    remember(diff.templateId, diff.addedQuestions.size, diff.removedQuestions.size) {
      mutableStateOf(false)
    }
  if (dismissedForTemplate) return
  var showDialog by remember(diff.templateId) { mutableStateOf(false) }
  var selectedAdditions by
    remember(diff) { mutableStateOf(diff.addedQuestions.map { it.name }.toSet()) }
  var selectedRemovals by remember(diff) { mutableStateOf(emptySet<String>()) }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.tertiaryContainer,
    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(Icons.Outlined.Warning, contentDescription = null, modifier = Modifier.size(20.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text =
            stringResource(Res.string.formeditor_template_update_available, diff.templateTitle),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            stringResource(
              Res.string.formeditor_template_update_summary,
              diff.addedQuestions.size,
              diff.removedQuestions.size,
            ),
          style = MaterialTheme.typography.bodySmall,
        )
      }
      FilledTonalButton(onClick = { showDialog = true }) {
        Text(stringResource(Res.string.formeditor_template_review_changes))
      }
      IconButton(onClick = { dismissedForTemplate = true }) {
        Icon(
          Icons.Outlined.Close,
          contentDescription = stringResource(Res.string.formeditor_dismiss),
        )
      }
    }
  }

  if (showDialog) {
    AlertDialog(
      onDismissRequest = { showDialog = false },
      title = {
        Text(stringResource(Res.string.formeditor_template_review_title, diff.templateTitle))
      },
      text = {
        Column(
          modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = stringResource(Res.string.formeditor_template_review_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (diff.addedQuestions.isNotEmpty()) {
            Text(
              text = stringResource(Res.string.formeditor_template_suggested_additions),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
            )
            diff.addedQuestions.forEach { q ->
              val checked = q.name in selectedAdditions
              Row(
                modifier =
                  Modifier.fillMaxWidth().clickable {
                    selectedAdditions =
                      if (checked) selectedAdditions - q.name else selectedAdditions + q.name
                  },
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(
                  checked = checked,
                  onCheckedChange = { isChecked ->
                    selectedAdditions =
                      if (isChecked) selectedAdditions + q.name else selectedAdditions - q.name
                  },
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = q.label.ifBlank { q.name },
                    style = MaterialTheme.typography.bodyMedium,
                  )
                  Text(
                    text = "${stringResource(q.type.labelRes)} (${q.name})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
          if (diff.removedQuestions.isNotEmpty()) {
            Text(
              text = stringResource(Res.string.formeditor_template_removed_questions),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
            )
            diff.removedQuestions.forEach { q ->
              val checked = q.key in selectedRemovals
              Row(
                modifier =
                  Modifier.fillMaxWidth().clickable {
                    selectedRemovals =
                      if (checked) selectedRemovals - q.key else selectedRemovals + q.key
                  },
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(
                  checked = checked,
                  onCheckedChange = { isChecked ->
                    selectedRemovals =
                      if (isChecked) selectedRemovals + q.key else selectedRemovals - q.key
                  },
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text =
                      stringResource(
                        Res.string.formeditor_template_remove_question,
                        q.label.ifBlank { q.name },
                      ),
                    style = MaterialTheme.typography.bodyMedium,
                  )
                  Text(
                    text = "${stringResource(q.type.labelRes)} (${q.name})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      },
      confirmButton = {
        FilledTonalButton(
          onClick = {
            val additions = diff.addedQuestions.filter { it.name in selectedAdditions }
            actions.applyTemplateUpdate(additions, selectedRemovals)
            showDialog = false
            dismissedForTemplate = true
          },
          enabled = selectedAdditions.isNotEmpty() || selectedRemovals.isNotEmpty(),
        ) {
          Text(stringResource(Res.string.formeditor_template_apply_selected))
        }
      },
      dismissButton = {
        TextButton(onClick = { showDialog = false }) {
          Text(stringResource(Res.string.formeditor_cancel))
        }
      },
    )
  }
}

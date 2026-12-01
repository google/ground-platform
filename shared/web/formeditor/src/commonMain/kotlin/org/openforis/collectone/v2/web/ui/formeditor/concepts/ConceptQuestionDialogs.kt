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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.BadgeTone
import org.openforis.collectone.v2.core.forms.ui.TonalBadge
import org.openforis.collectone.v2.core.forms.ui.controls.Checkbox
import org.openforis.collectone.v2.core.forms.ui.controls.FilledTonalButton
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_cancel
import org.openforis.collectone.v2.web.resources.formeditor_delete
import org.openforis.collectone.v2.web.resources.formeditor_delete_linked_question_message
import org.openforis.collectone.v2.web.resources.formeditor_delete_linked_question_title
import org.openforis.collectone.v2.web.resources.formeditor_delete_question_message
import org.openforis.collectone.v2.web.resources.formeditor_delete_question_title
import org.openforis.collectone.v2.web.resources.formeditor_dismiss
import org.openforis.collectone.v2.web.resources.formeditor_import_matches_title
import org.openforis.collectone.v2.web.resources.formeditor_link_all
import org.openforis.collectone.v2.web.resources.formeditor_link_selected
import org.openforis.collectone.v2.web.resources.formeditor_linked_fields_explainer
import org.openforis.collectone.v2.web.resources.formeditor_not_now
import org.openforis.collectone.v2.web.ui.formeditor.ConceptLinkActions
import org.openforis.collectone.v2.web.ui.formeditor.FormConceptLinkUiState
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.ImportMatch
import org.openforis.collectone.v2.web.ui.formeditor.LinkedQuestionDeleteWarning
import org.openforis.collectone.v2.web.ui.formeditor.text

/**
 * Confirmation before soft-deleting a question: explains that the question will be flagged as
 * deleted, hidden from collectors once devices sync, and that collected data is preserved, plus
 * [warning] when the question is linked to a standard field or impact report.
 */
@Composable
internal fun DeleteQuestionDialog(
  warning: LinkedQuestionDeleteWarning? = null,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        stringResource(
          if (warning != null) Res.string.formeditor_delete_linked_question_title
          else Res.string.formeditor_delete_question_title
        )
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.formeditor_delete_question_message))
        if (warning != null) {
          Text(stringResource(Res.string.formeditor_delete_linked_question_message, warning.text()))
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onConfirm) {
        Text(stringResource(Res.string.formeditor_delete), color = MaterialTheme.colorScheme.error)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(Res.string.formeditor_cancel)) }
    },
  )
}

/** Soft confirmation before deleting a linked question; [warning] says what it feeds. */
@Composable
internal fun DeleteLinkedQuestionDialog(
  warning: LinkedQuestionDeleteWarning,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  DeleteQuestionDialog(warning = warning, onConfirm = onConfirm, onDismiss = onDismiss)
}

/**
 * After an import: "We found N fields that match standard definitions", with strong matches
 * pre-checked. Linking is always the designer's choice.
 */
@Composable
internal fun ImportMatchesCard(
  uiState: FormEditorUiState,
  conceptLinkUiState: FormConceptLinkUiState,
  actions: ConceptLinkActions,
  modifier: Modifier = Modifier,
) {
  if (uiState.isReadOnly) return
  val matches = conceptLinkUiState.importMatches
  if (matches.isEmpty()) return
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(
          text =
            pluralStringResource(
              Res.plurals.formeditor_import_matches_title,
              matches.size,
              matches.size,
            ),
          style = MaterialTheme.typography.titleSmall,
          modifier = Modifier.weight(1f),
        )
        IconButton(onClick = actions::dismissImportMatches) {
          Icon(
            Icons.Outlined.Close,
            contentDescription = stringResource(Res.string.formeditor_dismiss),
          )
        }
      }
      Text(
        text = stringResource(Res.string.formeditor_linked_fields_explainer),
        style = MaterialTheme.typography.bodySmall,
      )
      Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
        matches.forEach { match ->
          ImportMatchRow(match, uiState.library.language, actions)
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val checked = matches.count { it.isChecked }
        FilledTonalButton(onClick = actions::linkImportMatches, enabled = checked > 0) {
          Text(
            if (checked == matches.size) stringResource(Res.string.formeditor_link_all)
            else stringResource(Res.string.formeditor_link_selected, checked)
          )
        }
        TextButton(onClick = actions::dismissImportMatches) {
          Text(stringResource(Res.string.formeditor_not_now))
        }
      }
    }
  }
}

@Composable
private fun ImportMatchRow(
  match: ImportMatch,
  language: String,
  actions: ConceptLinkActions,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth().clickable {
        actions.setImportMatchChecked(match.questionKey, !match.isChecked)
      },
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Checkbox(
      checked = match.isChecked,
      onCheckedChange = { actions.setImportMatchChecked(match.questionKey, it) },
    )
    Text(
      text = match.questionLabel,
      style = MaterialTheme.typography.bodyMedium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = " → ${match.concept.label.get(language)}",
      style = MaterialTheme.typography.bodyMedium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    TonalBadge(text = match.sourceLabel, tone = BadgeTone.NEUTRAL)
  }
}

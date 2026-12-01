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
package org.openforis.collectone.v2.web.ui.formeditor.properties

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.validation.FormEditorValidator
import org.openforis.collectone.v2.app.domain.validation.rules.ValidationRules
import org.openforis.collectone.v2.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_advanced
import org.openforis.collectone.v2.web.resources.formeditor_advanced_has_errors
import org.openforis.collectone.v2.web.resources.formeditor_collapse_advanced
import org.openforis.collectone.v2.web.resources.formeditor_expand_advanced
import org.openforis.collectone.v2.web.resources.formeditor_name
import org.openforis.collectone.v2.web.resources.formeditor_name_supporting_text
import org.openforis.collectone.v2.web.ui.common.SectionLabel
import org.openforis.collectone.v2.web.ui.formeditor.ConceptLinkActions
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.FormSelectionActions
import org.openforis.collectone.v2.web.ui.formeditor.QuestionActions
import org.openforis.collectone.v2.web.ui.formeditor.concepts.LinkToStandardFieldButton
import org.openforis.collectone.v2.web.ui.formeditor.form

// ---------------------------------------------------------------------------------------------
// Properties panel
// ---------------------------------------------------------------------------------------------

/**
 * Collapsible section for settings most form authors don't need: the data column name and
 * validation rules. Collapsed by default; expands automatically when it contains an error.
 */
@Composable
internal fun AdvancedSection(
  uiState: FormEditorUiState,
  selectionActions: FormSelectionActions,
  questionActions: QuestionActions,
  conceptLinkActions: ConceptLinkActions,
  question: EditorQuestion,
) {
  val key = question.key
  val nameInvalid = !FormEditorValidator.isValidName(question.name)
  val hasError = nameInvalid || ValidationRules.issues(question, uiState.form).isNotEmpty()
  // Open/closed lives in the editor state so it persists across question selection.
  val expanded = uiState.isAdvancedExpanded
  LaunchedEffect(key, hasError) { if (hasError) selectionActions.setAdvancedExpanded(true) }
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clip(MaterialTheme.shapes.small)
          .clickable { selectionActions.setAdvancedExpanded(!expanded) }
          .padding(vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      SectionLabel(stringResource(Res.string.formeditor_advanced))
      if (hasError) {
        Icon(
          Icons.Outlined.Warning,
          contentDescription = stringResource(Res.string.formeditor_advanced_has_errors),
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(16.dp),
        )
      }
      Spacer(Modifier.weight(1f))
      Icon(
        if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
        contentDescription =
          if (expanded) stringResource(Res.string.formeditor_collapse_advanced)
          else stringResource(Res.string.formeditor_expand_advanced),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (expanded) {
      LinkToStandardFieldButton(conceptLinkActions, question, enabled = !uiState.isReadOnly)
      OutlinedTextField(
        value = question.name,
        onValueChange = { v -> questionActions.updateQuestion(key) { it.copy(name = v.trim()) } },
        enabled = !uiState.isReadOnly,
        label = { Text(stringResource(Res.string.formeditor_name)) },
        singleLine = true,
        isError = !uiState.isReadOnly && nameInvalid,
        supportingText = { Text(stringResource(Res.string.formeditor_name_supporting_text)) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = appMonospaceFontFamily()),
        modifier = Modifier.fillMaxWidth(),
      )
      if (question.type.isNumeric) {
        DecimalPlacesSelector(questionActions, question, enabled = !uiState.isReadOnly)
      }
      ValidationEditor(uiState, questionActions, question)
    }
  }
}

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.validation.EditorIssue
import org.openforis.collectone.v2.app.ui.common.displayMessage
import org.openforis.collectone.v2.app.ui.text.pluralRes
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_advanced
import org.openforis.collectone.v2.web.resources.formeditor_availability
import org.openforis.collectone.v2.web.resources.formeditor_button_label
import org.openforis.collectone.v2.web.resources.formeditor_button_label_help
import org.openforis.collectone.v2.web.resources.formeditor_collapse_section
import org.openforis.collectone.v2.web.resources.formeditor_expand_section
import org.openforis.collectone.v2.web.resources.formeditor_form_no_questions_yet
import org.openforis.collectone.v2.web.resources.formeditor_form_properties
import org.openforis.collectone.v2.web.resources.formeditor_form_properties_counts
import org.openforis.collectone.v2.web.resources.formeditor_form_properties_path_count
import org.openforis.collectone.v2.web.resources.formeditor_form_properties_question_count
import org.openforis.collectone.v2.web.resources.formeditor_form_title
import org.openforis.collectone.v2.web.resources.formeditor_template_adds_data_table
import org.openforis.collectone.v2.web.resources.formeditor_template_adds_map_layer
import org.openforis.collectone.v2.web.resources.formeditor_template_section
import org.openforis.collectone.v2.web.resources.formeditor_template_title
import org.openforis.collectone.v2.web.resources.formeditor_untitled_form
import org.openforis.collectone.v2.web.ui.common.SectionLabel
import org.openforis.collectone.v2.web.ui.formeditor.AvailabilityToggles
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.FormSettingsActions
import org.openforis.collectone.v2.web.ui.formeditor.SaveToActions
import org.openforis.collectone.v2.web.ui.formeditor.StatusRuleActions
import org.openforis.collectone.v2.web.ui.formeditor.form
import org.openforis.collectone.v2.web.ui.formeditor.text

/**
 * Whether "Advanced" sections are expanded, shared by every Advanced section in the editor.
 *
 * Sections start collapsed (unless their settings are customized or have issues). Expanding or
 * collapsing one does the same to all of them for the rest of the session.
 */
object AdvancedDisclosure {
  /** Explicit choice, or `null` if the user hasn't toggled any Advanced section yet. */
  var expanded: Boolean? by mutableStateOf(null)

  /** Whether a section is expanded; [autoExpand] applies until the user toggles one. */
  fun isExpanded(autoExpand: Boolean): Boolean = expanded ?: autoExpand

  fun toggle(autoExpand: Boolean) {
    expanded = !isExpanded(autoExpand)
  }
}

/** Form-level properties, shown when the Form itself (or no question) is selected. */
@Composable
internal fun FormProperties(
  uiState: FormEditorUiState,
  settingsActions: FormSettingsActions,
  saveToActions: SaveToActions,
  statusRuleActions: StatusRuleActions,
  onSaveToModeChange: (SaveToMode) -> Unit,
  onOpenDataset: ((String) -> Unit)?,
  onCreateDataset: (() -> Unit)? = null,
  onUnlinkDataset: ((String) -> Unit)? = null,
  templateDetails: (@Composable () -> Unit)? = null,
) {
  val form = uiState.form
  val formIssues = uiState.formIssues
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    FormPropertiesHeader(form.questions.size, uiState.pathCount)
    OutlinedTextField(
      value = form.title,
      onValueChange = settingsActions::updateTitle,
      enabled = !uiState.isReadOnly,
      label = {
        Text(
          stringResource(
            if (uiState.isTemplate) Res.string.formeditor_template_title
            else Res.string.formeditor_form_title
          )
        )
      },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
      value = form.ctaLabel,
      onValueChange = settingsActions::updateCtaLabel,
      enabled = !uiState.isReadOnly,
      label = { Text(stringResource(Res.string.formeditor_button_label)) },
      placeholder = {
        Text(form.title.ifBlank { stringResource(Res.string.formeditor_untitled_form) })
      },
      supportingText = { Text(stringResource(Res.string.formeditor_button_label_help)) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    if (form.questions.isEmpty()) {
      Text(
        text = stringResource(Res.string.formeditor_form_no_questions_yet),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (formIssues.isNotEmpty()) IssueList(formIssues)

    SectionLabel(stringResource(Res.string.formeditor_availability))
    AvailabilityToggles(uiState, settingsActions)

    if (uiState.isTemplate) {
      TemplateProperties(uiState, templateDetails)
    } else {
      SurveySubmissionsSection(
        uiState = uiState,
        saveToActions = saveToActions,
        statusRuleActions = statusRuleActions,
        onSaveToModeChange = onSaveToModeChange,
        onOpenDataset = onOpenDataset,
        onCreateDataset = onCreateDataset,
        onUnlinkDataset = onUnlinkDataset,
      )
    }
  }
}

@Composable
private fun FormPropertiesHeader(questionCount: Int, pathCount: Long) {
  Column {
    Text(
      text = stringResource(Res.string.formeditor_form_properties),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text =
        stringResource(
          Res.string.formeditor_form_properties_counts,
          pluralStringResource(
            Res.plurals.formeditor_form_properties_question_count,
            questionCount,
            questionCount,
          ),
          pluralStringResource(
            Res.plurals.formeditor_form_properties_path_count,
            pathCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            pathCount,
          ),
        ),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/**
 * Form properties of a library template ([FormEditorUiState.isTemplate]): the host's
 * [templateDetails] (description, purposes), then what a survey adding the template gets for its
 * submissions, which follows the Form's questions (a Map layer of the primary geometry question's
 * kind, else a Data table).
 */
@Composable
private fun TemplateProperties(
  uiState: FormEditorUiState,
  templateDetails: (@Composable () -> Unit)?,
) {
  SectionLabel(stringResource(Res.string.formeditor_template_section))
  templateDetails?.invoke()
  val (kind, geometryType) = uiState.templateDataset
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        if (kind == DatasetKind.MAP_LAYER) Icons.Outlined.Layers else Icons.Outlined.TableChart,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
      Text(
        if (kind == DatasetKind.MAP_LAYER) {
          stringResource(
            Res.string.formeditor_template_adds_map_layer,
            stringResource(geometryType.pluralRes).lowercase(),
          )
        } else {
          stringResource(Res.string.formeditor_template_adds_data_table)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** Collapsible "Advanced" section whose expanded state is shared via [AdvancedDisclosure]. */
@Composable
internal fun AdvancedSection(
  summary: String,
  autoExpand: Boolean,
  content: @Composable () -> Unit,
) {
  val expanded = AdvancedDisclosure.isExpanded(autoExpand)
  val clickLabel =
    stringResource(
      if (expanded) Res.string.formeditor_collapse_section else Res.string.formeditor_expand_section
    )
  OutlinedCard(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clickable(
            onClickLabel = clickLabel,
            role = Role.Button,
          ) {
            AdvancedDisclosure.toggle(autoExpand)
          }
          .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        Icons.Outlined.Tune,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          stringResource(Res.string.formeditor_advanced),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        if (!expanded) {
          Text(
            text = summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Icon(
        if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
        contentDescription = null,
      )
    }
    if (expanded) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        content()
      }
    }
  }
}

@Composable
private fun IssueList(issues: List<EditorIssue>) {
  Surface(
    color = MaterialTheme.colorScheme.errorContainer,
    contentColor = MaterialTheme.colorScheme.onErrorContainer,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      issues.forEach {
        Text("• ${it.displayMessage()}", style = MaterialTheme.typography.bodySmall)
      }
    }
  }
}

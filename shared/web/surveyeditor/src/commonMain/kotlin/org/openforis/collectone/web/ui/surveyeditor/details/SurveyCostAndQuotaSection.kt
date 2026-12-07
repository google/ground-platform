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
package org.openforis.collectone.web.ui.surveyeditor.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.QuotaLimitsConfig
import org.openforis.collectone.app.domain.model.QuotaTier
import org.openforis.collectone.app.ui.common.FlatFilterChip
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_details_cost_customize_limits
import org.openforis.collectone.web.resources.surveyeditor_details_cost_forms
import org.openforis.collectone.web.resources.surveyeditor_details_cost_hide_limits
import org.openforis.collectone.web.resources.surveyeditor_details_cost_max_acl_collaborators
import org.openforis.collectone.web.resources.surveyeditor_details_cost_max_area_vertices
import org.openforis.collectone.web.resources.surveyeditor_details_cost_max_forms
import org.openforis.collectone.web.resources.surveyeditor_details_cost_max_photo_questions_per_form
import org.openforis.collectone.web.resources.surveyeditor_details_cost_max_predefined_entities
import org.openforis.collectone.web.resources.surveyeditor_details_cost_max_questions_per_form
import org.openforis.collectone.web.resources.surveyeditor_details_cost_max_sample_plots
import org.openforis.collectone.web.resources.surveyeditor_details_cost_predefined
import org.openforis.collectone.web.resources.surveyeditor_details_cost_questions
import org.openforis.collectone.web.resources.surveyeditor_details_cost_sample_plots
import org.openforis.collectone.web.resources.surveyeditor_details_cost_tier_basic
import org.openforis.collectone.web.resources.surveyeditor_details_cost_tier_inherit
import org.openforis.collectone.web.resources.surveyeditor_details_cost_tier_override
import org.openforis.collectone.web.resources.surveyeditor_details_cost_tier_sponsored
import org.openforis.collectone.web.resources.surveyeditor_details_cost_title
import org.openforis.collectone.web.ui.surveyeditor.SurveyDetailsActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyDetailsUiState

/** Configures survey-level quota overrides, with live readout of resource counts. */
@Composable
internal fun CostAndQuotaSection(uiState: SurveyDetailsUiState, actions: SurveyDetailsActions) {
  val details = uiState.details
  val limits = details.quotaLimits
  var expanded by remember { mutableStateOf(false) }

  val predefinedEntitiesCount = uiState.datasets.filter { !it.isGenerated }.sumOf { it.rows.size }
  val generatedEntitiesCount = uiState.datasets.filter { it.isGenerated }.sumOf { it.rows.size }
  val formCount = uiState.forms.size
  val questionCount = uiState.forms.sumOf { it.form.questions.size }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      stringResource(Res.string.surveyeditor_details_cost_title),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
    )
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          listOf(
              pluralStringResource(
                Res.plurals.surveyeditor_details_cost_forms,
                formCount,
                formCount,
              ),
              pluralStringResource(
                Res.plurals.surveyeditor_details_cost_questions,
                questionCount,
                questionCount,
              ),
              pluralStringResource(
                Res.plurals.surveyeditor_details_cost_predefined,
                predefinedEntitiesCount,
                predefinedEntitiesCount,
              ),
              pluralStringResource(
                Res.plurals.surveyeditor_details_cost_sample_plots,
                generatedEntitiesCount,
                generatedEntitiesCount,
              ),
            )
            .joinToString(" · "),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        QuotaTierSelectorRow(
          tier = limits.tier,
          isReadOnly = uiState.isReadOnly,
          onSelectInherit = { actions.updateQuotaLimits { it.copy(tier = QuotaTier.UNSPECIFIED) } },
          onSelectBasic = { actions.updateQuotaLimits { QuotaLimitsConfig.BASIC } },
          onSelectSponsored = { actions.updateQuotaLimits { QuotaLimitsConfig.SPONSORED } },
        )

        TextButton(onClick = { expanded = !expanded }) {
          Text(
            if (expanded) stringResource(Res.string.surveyeditor_details_cost_hide_limits)
            else stringResource(Res.string.surveyeditor_details_cost_customize_limits)
          )
        }

        if (expanded) {
          CustomQuotaLimitsFields(
            limits = limits,
            isReadOnly = uiState.isReadOnly,
            onUpdateLimits = actions::updateQuotaLimits,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuotaTierSelectorRow(
  tier: QuotaTier,
  isReadOnly: Boolean,
  onSelectInherit: () -> Unit,
  onSelectBasic: () -> Unit,
  onSelectSponsored: () -> Unit,
) {
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      stringResource(Res.string.surveyeditor_details_cost_tier_override),
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
    )
    FlatFilterChip(
      selected = tier == QuotaTier.UNSPECIFIED,
      onClick = onSelectInherit,
      enabled = !isReadOnly,
      label = stringResource(Res.string.surveyeditor_details_cost_tier_inherit),
    )
    FlatFilterChip(
      selected = tier == QuotaTier.BASIC,
      onClick = onSelectBasic,
      enabled = !isReadOnly,
      label = stringResource(Res.string.surveyeditor_details_cost_tier_basic),
    )
    FlatFilterChip(
      selected = tier == QuotaTier.SPONSORED,
      onClick = onSelectSponsored,
      enabled = !isReadOnly,
      label = stringResource(Res.string.surveyeditor_details_cost_tier_sponsored),
    )
  }
}

@Composable
private fun CustomQuotaLimitsFields(
  limits: QuotaLimitsConfig,
  isReadOnly: Boolean,
  onUpdateLimits: ((QuotaLimitsConfig) -> QuotaLimitsConfig) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      QuotaIntField(
        value = limits.maxFormsPerSurvey,
        label = stringResource(Res.string.surveyeditor_details_cost_max_forms),
        enabled = !isReadOnly,
        onValueChange = { v -> onUpdateLimits { it.copy(maxFormsPerSurvey = v) } },
        modifier = Modifier.weight(1f),
      )
      QuotaIntField(
        value = limits.maxQuestionsPerForm,
        label = stringResource(Res.string.surveyeditor_details_cost_max_questions_per_form),
        enabled = !isReadOnly,
        onValueChange = { v -> onUpdateLimits { it.copy(maxQuestionsPerForm = v) } },
        modifier = Modifier.weight(1f),
      )
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      QuotaIntField(
        value = limits.maxPhotoQuestionsPerForm,
        label = stringResource(Res.string.surveyeditor_details_cost_max_photo_questions_per_form),
        enabled = !isReadOnly,
        onValueChange = { v -> onUpdateLimits { it.copy(maxPhotoQuestionsPerForm = v) } },
        modifier = Modifier.weight(1f),
      )
      QuotaIntField(
        value = limits.maxPredefinedEntities,
        label = stringResource(Res.string.surveyeditor_details_cost_max_predefined_entities),
        enabled = !isReadOnly,
        onValueChange = { v -> onUpdateLimits { it.copy(maxPredefinedEntities = v) } },
        modifier = Modifier.weight(1f),
      )
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      QuotaIntField(
        value = limits.maxGeneratedEntities,
        label = stringResource(Res.string.surveyeditor_details_cost_max_sample_plots),
        enabled = !isReadOnly,
        onValueChange = { v -> onUpdateLimits { it.copy(maxGeneratedEntities = v) } },
        modifier = Modifier.weight(1f),
      )
      QuotaIntField(
        value = limits.maxAreaVertices,
        label = stringResource(Res.string.surveyeditor_details_cost_max_area_vertices),
        enabled = !isReadOnly,
        onValueChange = { v -> onUpdateLimits { it.copy(maxAreaVertices = v) } },
        modifier = Modifier.weight(1f),
      )
    }
    QuotaIntField(
      value = limits.maxAclUsers,
      label = stringResource(Res.string.surveyeditor_details_cost_max_acl_collaborators),
      enabled = !isReadOnly,
      onValueChange = { v -> onUpdateLimits { it.copy(maxAclUsers = v) } },
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun QuotaIntField(
  value: Int,
  label: String,
  enabled: Boolean,
  onValueChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedTextField(
    value = value.toString(),
    onValueChange = { str -> onValueChange(str.toIntOrNull() ?: 0) },
    enabled = enabled,
    label = { Text(label) },
    singleLine = true,
    modifier = modifier,
  )
}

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
package org.openforis.collectone.web.ui.datacollection

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.ui.datacollection.DataCollectionActions
import org.openforis.collectone.app.ui.datacollection.DataCollectionUiState
import org.openforis.collectone.core.forms.ui.controls.DropdownMenuItem
import org.openforis.collectone.core.forms.ui.controls.FloatingActionButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.web_collect_data
import org.openforis.collectone.web.resources.web_download_survey_kml
import org.openforis.collectone.web.resources.web_form_menu_summary_new_record
import org.openforis.collectone.web.resources.web_form_menu_summary_remaining
import org.openforis.collectone.web.resources.web_form_question_count
import org.openforis.collectone.web.resources.web_manage_survey
import org.openforis.collectone.web.resources.web_no_forms_available_on_web
import org.openforis.collectone.web.resources.web_start_a_form
import org.openforis.collectone.web.resources.web_survey_has_no_forms

/** Test tag of the web dashboard's floating Collect data `+` button. */
internal const val WEB_COLLECT_DATA_FAB_TAG = "web-collect-data-fab"

/**
 * Floating Action Button (`+`) in the bottom-right corner of the web dashboard map: the counterpart
 * of mobile's bottom FAB and its Available Forms sheet. Uses the same Material 3 squircle FAB shape
 * and accent colors (`primaryContainer` / `onPrimaryContainer` in light theme, `primary` /
 * `onPrimary` in dark theme) as mobile. Opens a menu of the survey's forms; choosing one starts it
 * in the right-hand panel via [DataCollectionActions.launchFormFromFab]. Forms whose features are
 * all completed are listed but disabled. When [onDownloadSurveyKml] is provided, also offers
 * downloading the survey's KML balloon forms for Google Earth.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WebCollectDataMenuButton(
  uiState: DataCollectionUiState,
  actions: DataCollectionActions,
  isDarkTheme: Boolean = false,
  onManageForms: (() -> Unit)? = null,
  onDownloadSurveyKml: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val containerColor =
    if (isDarkTheme) {
      MaterialTheme.colorScheme.primary
    } else {
      MaterialTheme.colorScheme.primaryContainer
    }
  val contentColor =
    if (isDarkTheme) {
      MaterialTheme.colorScheme.onPrimary
    } else {
      MaterialTheme.colorScheme.onPrimaryContainer
    }
  val label = stringResource(Res.string.web_collect_data)
  var expanded by remember { mutableStateOf(false) }
  Box(modifier = modifier) {
    TooltipBox(
      positionProvider =
        TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
      tooltip = { PlainTooltip { Text(label) } },
      state = rememberTooltipState(),
    ) {
      FloatingActionButton(
        onClick = { expanded = true },
        modifier = Modifier.testTag(WEB_COLLECT_DATA_FAB_TAG),
        containerColor = containerColor,
        contentColor = contentColor,
      ) {
        Icon(imageVector = Icons.Outlined.Add, contentDescription = label)
      }
    }
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier = Modifier.widthIn(min = 280.dp, max = 360.dp),
    ) {
      Text(
        text = stringResource(Res.string.web_start_a_form),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
      )
      uiState.webForms.forEach { form ->
        CollectDataFormMenuItem(
          form = form,
          eligibleCount = uiState.eligibleEntitiesForForm(form).size,
          onClick = {
            expanded = false
            actions.launchFormFromFab(form.id)
          },
        )
      }
      if (uiState.webForms.isEmpty()) {
        CollectDataEmptyFormsSection(
          hasAnyForms = uiState.survey.forms.isNotEmpty(),
          onManageForms = onManageForms,
          onDismiss = { expanded = false },
        )
      }
      CollectDataGoogleEarthMenuItems(
        onDownloadSurveyKml = onDownloadSurveyKml,
        onDismiss = { expanded = false },
      )
    }
  }
}

@Composable
private fun CollectDataEmptyFormsSection(
  hasAnyForms: Boolean,
  onManageForms: (() -> Unit)?,
  onDismiss: () -> Unit,
) {
  Text(
    text =
      stringResource(
        if (hasAnyForms) Res.string.web_no_forms_available_on_web
        else Res.string.web_survey_has_no_forms
      ),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
  )
  if (onManageForms != null) {
    DropdownMenuItem(
      text = {
        Text(
          text = stringResource(Res.string.web_manage_survey),
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      leadingIcon = {
        Icon(
          imageVector = Icons.Outlined.Edit,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
      },
      onClick = {
        onDismiss()
        onManageForms()
      },
    )
  }
}

@Composable
private fun CollectDataFormMenuItem(
  form: FormPreviewItem,
  eligibleCount: Int,
  onClick: () -> Unit,
) {
  val canLaunch = !form.requiresEntity || eligibleCount > 0
  DropdownMenuItem(
    enabled = canLaunch,
    text = {
      Column {
        Text(
          text = form.ctaLabel.ifBlank { form.title },
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            pluralStringResource(
                Res.plurals.web_form_question_count,
                form.questionCount,
                form.questionCount,
              )
              .let { questions ->
                if (form.requiresEntity) {
                  stringResource(
                    Res.string.web_form_menu_summary_remaining,
                    questions,
                    eligibleCount,
                    form.targetDatasetName.lowercase(),
                  )
                } else {
                  stringResource(Res.string.web_form_menu_summary_new_record, questions)
                }
              },
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    },
    leadingIcon = {
      Icon(
        imageVector = Icons.Outlined.Description,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
    },
    onClick = onClick,
  )
}

@Composable
private fun CollectDataGoogleEarthMenuItems(
  onDownloadSurveyKml: (() -> Unit)?,
  onDismiss: () -> Unit,
) {
  if (onDownloadSurveyKml == null) return
  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
  DropdownMenuItem(
    text = {
      Text(
        text = stringResource(Res.string.web_download_survey_kml),
        style = MaterialTheme.typography.bodyMedium,
      )
    },
    leadingIcon = {
      Icon(
        imageVector = Icons.Outlined.Download,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
    },
    onClick = {
      onDismiss()
      onDownloadSurveyKml()
    },
  )
}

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
package org.openforis.collectone.web.ui.wizard.steps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.ui.text.displayLabel
import org.openforis.collectone.app.ui.text.pluralRes
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_add_form
import org.openforis.collectone.web.resources.wizard_hide_forms_and_layers
import org.openforis.collectone.web.resources.wizard_show_forms_and_layers
import org.openforis.collectone.web.resources.wizard_step_forms
import org.openforis.collectone.web.resources.wizard_untitled
import org.openforis.collectone.web.resources.wizard_untitled_form
import org.openforis.collectone.web.ui.common.NavItem
import org.openforis.collectone.web.ui.formeditor.FormEditorPage
import org.openforis.collectone.web.ui.surveyeditor.ChoiceDatasetCreationDialogs
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorUiState
import org.openforis.collectone.web.ui.surveyeditor.addform.AddFormDialog
import org.openforis.collectone.web.ui.surveyeditor.dataset.EntityDatasetEditor
import org.openforis.collectone.web.ui.surveyeditor.rememberChoiceDatasetCreationState
import org.openforis.collectone.web.ui.wizard.CreateSurveyWizardUiState

// ---------------------------------------------------------------------------------------------
// Step 5: Forms
// ---------------------------------------------------------------------------------------------

@Composable
internal fun FormQuestionsStepContent(
  uiState: CreateSurveyWizardUiState,
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
  isDarkTheme: Boolean,
) {
  val forms = editorUiState.forms
  val primaryForm = uiState.formQuestions.primaryForm ?: forms.firstOrNull()
  val section = editorUiState.session.section
  val selectedDataset =
    (section as? SurveyEditorSection.Dataset)?.let { s ->
      editorUiState.datasets.firstOrNull { it.key == s.key }
    }
  val selectedForm =
    if (selectedDataset != null) {
      null
    } else {
      (section as? SurveyEditorSection.Form)?.let { s -> forms.firstOrNull { it.key == s.key } }
        ?: primaryForm
    }
  // Progressive disclosure: the outline panel is collapsed by default and can be toggled open
  // or expands automatically when a choice question references a Map layer or Data table.
  val hasDatasetLinkedChoices = forms.any { entry ->
    entry.form.questions.any { it.choiceSource != ChoiceSource.MANUAL }
  }
  var showOutline by remember { mutableStateOf(false) }
  LaunchedEffect(hasDatasetLinkedChoices) {
    if (hasDatasetLinkedChoices) showOutline = true
  }
  var showAddForm by remember { mutableStateOf(false) }
  var showAddMapLayer by remember { mutableStateOf(false) }
  var showAddDataTable by remember { mutableStateOf(false) }
  val choiceDatasetCreation = rememberChoiceDatasetCreationState()
  ChoiceDatasetCreationDialogs(choiceDatasetCreation, editorUiState, editorActions)
  FormQuestionsAddDialogs(
    editorUiState = editorUiState,
    editorActions = editorActions,
    showAddForm = showAddForm,
    onDismissAddForm = { showAddForm = false },
    showAddMapLayer = showAddMapLayer,
    onDismissAddMapLayer = { showAddMapLayer = false },
    showAddDataTable = showAddDataTable,
    onDismissAddDataTable = { showAddDataTable = false },
  )

  Row(modifier = Modifier.fillMaxSize()) {
    if (showOutline) {
      WizardSurveyOutline(
        editorUiState = editorUiState,
        selectedFormKey = selectedForm?.key,
        selectedDatasetKey = selectedDataset?.key,
        onSelect = editorActions::select,
        onAddForm = { showAddForm = true },
        onAddMapLayer = { showAddMapLayer = true },
        onAddDataTable = { showAddDataTable = true },
        onCollapse = { showOutline = false },
        modifier = Modifier.width(264.dp).fillMaxHeight(),
      )
    } else {
      WizardSurveyOutlineRail(
        editorUiState = editorUiState,
        selectedFormKey = selectedForm?.key,
        selectedDatasetKey = selectedDataset?.key,
        onExpand = { showOutline = true },
        modifier = Modifier.width(64.dp).fillMaxHeight(),
      )
    }
    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
      FormQuestionsEditorPane(
        editorUiState = editorUiState,
        editorActions = editorActions,
        primaryFormKey = primaryForm?.key,
        selectedDataset = selectedDataset,
        selectedFormKey = selectedForm?.key,
        isDarkTheme = isDarkTheme,
        onCreateChoiceDataset = { formKey, kind, questionKey ->
          showOutline = true
          choiceDatasetCreation.request(formKey, questionKey, kind)
        },
      )
    }
  }
}

@Composable
private fun FormQuestionsAddDialogs(
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
  showAddForm: Boolean,
  onDismissAddForm: () -> Unit,
  showAddMapLayer: Boolean,
  onDismissAddMapLayer: () -> Unit,
  showAddDataTable: Boolean,
  onDismissAddDataTable: () -> Unit,
) {
  if (showAddForm) {
    AddFormDialog(
      actions = editorActions,
      onDismiss = onDismissAddForm,
      library = editorUiState.context.library,
    )
  }
  if (showAddMapLayer) {
    org.openforis.collectone.web.ui.surveyeditor.dataset.AddMapLayerDialog(
      uiState = editorUiState,
      actions = editorActions,
      onDismiss = onDismissAddMapLayer,
      offerTemplates = true,
    )
  }
  if (showAddDataTable) {
    org.openforis.collectone.web.ui.surveyeditor.dataset.AddDataTableDialog(
      actions = editorActions,
      onDismiss = onDismissAddDataTable,
      library = editorUiState.context.library,
      onAddFromTemplate = { editorActions.addFormFromTemplate(it, openDataset = true) },
    )
  }
}

@Composable
private fun FormQuestionsEditorPane(
  editorUiState: SurveyEditorUiState,
  editorActions: SurveyEditorActions,
  primaryFormKey: String?,
  selectedDataset: EntityDataset?,
  selectedFormKey: String?,
  isDarkTheme: Boolean,
  onCreateChoiceDataset: (formKey: String, kind: DatasetKind, questionKey: String) -> Unit,
) {
  when {
    selectedDataset != null ->
      key(selectedDataset.key) {
        EntityDatasetEditor(editorUiState, editorActions, selectedDataset)
      }
    selectedFormKey != null ->
      key(selectedFormKey) {
        val formEditor = remember(selectedFormKey) { editorActions.formEditor(selectedFormKey) }
        FormEditorPage(
          viewModels = formEditor,
          isDarkTheme = isDarkTheme,
          modifier = Modifier.fillMaxSize(),
          onCreateDataset = { editorActions.createDatasetForForm(selectedFormKey) },
          // The primary Form is wired to the primary Map layer, so only others can be deleted.
          onDelete =
            if (selectedFormKey != primaryFormKey) {
              { editorActions.deleteForm(selectedFormKey) }
            } else {
              null
            },
          onSaveToModeChange = { editorActions.setFormSaveToMode(selectedFormKey, it) },
          onOpenDataset = { id ->
            editorUiState.datasets
              .firstOrNull { it.id == id }
              ?.let { editorActions.select(SurveyEditorSection.Dataset(it.key)) }
          },
          onOpenForm = { formKey -> editorActions.select(SurveyEditorSection.Form(formKey)) },
          onCreateChoiceDataset = { kind, questionKey ->
            onCreateChoiceDataset(selectedFormKey, kind, questionKey)
          },
        )
      }
    else ->
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Button(onClick = { editorActions.addForm() }) {
          Text(stringResource(Res.string.wizard_add_form))
        }
      }
  }
}

/**
 * Collapsed left navigation rail for the Forms step: an expand button and icon badges showing the
 * counts of Forms, Map layers, and Data tables. Clicking any item expands [WizardSurveyOutline].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WizardSurveyOutlineRail(
  editorUiState: SurveyEditorUiState,
  selectedFormKey: String?,
  selectedDatasetKey: String?,
  onExpand: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val expandLabel = stringResource(Res.string.wizard_show_forms_and_layers)
  val isMapLayerSelected =
    selectedDatasetKey != null && editorUiState.mapLayers.any { it.key == selectedDatasetKey }
  val isDataTableSelected =
    selectedDatasetKey != null && editorUiState.dataTables.any { it.key == selectedDatasetKey }
  Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface) {
    Column(
      modifier = Modifier.fillMaxSize().padding(vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      TooltipBox(
        positionProvider =
          TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.End),
        tooltip = { PlainTooltip { Text(expandLabel) } },
        state = rememberTooltipState(),
      ) {
        IconButton(onClick = onExpand) {
          Icon(Icons.Outlined.ChevronRight, contentDescription = expandLabel)
        }
      }
      HorizontalDivider(
        modifier = Modifier.padding(horizontal = 12.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
      )
      OutlineRailItem(
        label = stringResource(Res.string.wizard_step_forms),
        icon = Icons.Outlined.Description,
        count = editorUiState.forms.size,
        selected = selectedFormKey != null,
        hasIssues = editorUiState.forms.any { editorUiState.formIssues(it).isNotEmpty() },
        onClick = onExpand,
      )
      OutlineRailItem(
        label = stringResource(DatasetKind.MAP_LAYER.pluralRes),
        icon = Icons.Outlined.Layers,
        count = editorUiState.mapLayers.size,
        selected = isMapLayerSelected,
        hasIssues = editorUiState.mapLayers.any { editorUiState.datasetIssueCount(it) > 0 },
        onClick = onExpand,
      )
      OutlineRailItem(
        label = stringResource(DatasetKind.DATA_TABLE.pluralRes),
        icon = Icons.AutoMirrored.Outlined.List,
        count = editorUiState.dataTables.size,
        selected = isDataTableSelected,
        hasIssues = editorUiState.dataTables.any { editorUiState.datasetIssueCount(it) > 0 },
        onClick = onExpand,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OutlineRailItem(
  label: String,
  icon: ImageVector,
  count: Int,
  selected: Boolean,
  hasIssues: Boolean,
  onClick: () -> Unit,
) {
  val description = "$label ($count)"
  TooltipBox(
    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.End),
    tooltip = { PlainTooltip { Text(description) } },
    state = rememberTooltipState(),
  ) {
    Surface(
      selected = selected,
      onClick = onClick,
      shape = MaterialTheme.shapes.extraLarge,
      color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
      contentColor =
        if (selected) MaterialTheme.colorScheme.onSecondaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier =
        Modifier.size(width = 52.dp, height = 40.dp).semantics(mergeDescendants = true) {
          contentDescription = description
        },
    ) {
      Box(contentAlignment = Alignment.Center) {
        BadgedBox(
          badge = {
            Badge(
              containerColor =
                when {
                  hasIssues -> MaterialTheme.colorScheme.errorContainer
                  selected -> MaterialTheme.colorScheme.primary
                  else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
              contentColor =
                when {
                  hasIssues -> MaterialTheme.colorScheme.onErrorContainer
                  selected -> MaterialTheme.colorScheme.onPrimary
                  else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            ) {
              Text("$count")
            }
          }
        ) {
          Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
        }
      }
    }
  }
}

/**
 * Collapsible outline of the survey's Forms, Map layers, and Data tables for the Forms step, shown
 * when the survey has more than one Form or dataset. Map layer and Data table groups only appear
 * when they have entries, keeping the outline short.
 */
@Composable
private fun WizardSurveyOutline(
  editorUiState: SurveyEditorUiState,
  selectedFormKey: String?,
  selectedDatasetKey: String?,
  onSelect: (SurveyEditorSection) -> Unit,
  onAddForm: () -> Unit,
  onAddMapLayer: () -> Unit,
  onAddDataTable: () -> Unit,
  onCollapse: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface) {
    Column(
      modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(Res.string.wizard_step_forms),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onAddForm) {
          Icon(Icons.Outlined.Add, contentDescription = stringResource(Res.string.wizard_add_form))
        }
        IconButton(onClick = onCollapse) {
          Icon(
            Icons.Outlined.ChevronLeft,
            contentDescription = stringResource(Res.string.wizard_hide_forms_and_layers),
          )
        }
      }
      editorUiState.forms.forEach { entry ->
        NavItem(
          label = entry.form.title.ifBlank { stringResource(Res.string.wizard_untitled_form) },
          icon = Icons.Outlined.Description,
          selected = entry.key == selectedFormKey,
          onClick = { onSelect(SurveyEditorSection.Form(entry.key)) },
          trailing = "${entry.form.questions.size}",
          hasIssues = editorUiState.formIssues(entry).isNotEmpty(),
        )
      }
      OutlineDatasetGroup(
        title = stringResource(DatasetKind.MAP_LAYER.pluralRes),
        datasets = editorUiState.mapLayers,
        icon = Icons.Outlined.Layers,
        editorUiState = editorUiState,
        selectedDatasetKey = selectedDatasetKey,
        onSelect = onSelect,
        onAdd = onAddMapLayer,
      )
      OutlineDatasetGroup(
        title = stringResource(DatasetKind.DATA_TABLE.pluralRes),
        datasets = editorUiState.dataTables,
        icon = Icons.AutoMirrored.Outlined.List,
        editorUiState = editorUiState,
        selectedDatasetKey = selectedDatasetKey,
        onSelect = onSelect,
        onAdd = onAddDataTable,
      )
    }
  }
}

@Composable
private fun OutlineDatasetGroup(
  title: String,
  datasets: List<EntityDataset>,
  icon: ImageVector,
  editorUiState: SurveyEditorUiState,
  selectedDatasetKey: String?,
  onSelect: (SurveyEditorSection) -> Unit,
  onAdd: () -> Unit,
) {
  HorizontalDivider(
    modifier = Modifier.padding(vertical = 8.dp, horizontal = 12.dp),
    color = MaterialTheme.colorScheme.outlineVariant,
  )
  Row(
    modifier = Modifier.fillMaxWidth().padding(start = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
    IconButton(onClick = onAdd) {
      Icon(Icons.Outlined.Add, contentDescription = null)
    }
  }
  datasets.forEach { dataset ->
    NavItem(
      label = dataset.displayLabel(Res.string.wizard_untitled),
      icon = icon,
      selected = dataset.key == selectedDatasetKey,
      onClick = { onSelect(SurveyEditorSection.Dataset(dataset.key)) },
      hasIssues = editorUiState.datasetIssueCount(dataset) > 0,
    )
  }
}

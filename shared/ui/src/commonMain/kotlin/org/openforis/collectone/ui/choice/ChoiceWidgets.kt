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
package org.openforis.collectone.ui.choice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.model.ComponentState
import org.openforis.collectone.core.forms.model.FieldState
import org.openforis.collectone.core.forms.model.ResolvedChoiceOption
import org.openforis.collectone.core.forms.model.ResolvedLabel
import org.openforis.collectone.ui.FormOutlinedTextField
import org.openforis.collectone.ui.FormRunnerViewModel
import org.openforis.collectone.ui.appearanceTokens
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.ui.controls.OutlinedCard
import org.openforis.collectone.ui.controls.SegmentedButton
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.ui.isDenseDensity
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_add
import org.openforis.collectone.ui.resources.forms_add_new
import org.openforis.collectone.ui.resources.forms_cancel
import org.openforis.collectone.ui.resources.forms_new_item_placeholder
import org.openforis.collectone.ui.resources.forms_no
import org.openforis.collectone.ui.resources.forms_no_matching_options
import org.openforis.collectone.ui.resources.forms_select_parent_first
import org.openforis.collectone.ui.resources.forms_yes

internal val BooleanInputOptions: List<Pair<Boolean, StringResource>> =
  listOf(true to Res.string.forms_yes, false to Res.string.forms_no)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BooleanInputWidget(
  path: String,
  fieldState: FieldState,
  controller: FormRunnerViewModel,
) {
  val currentBool = fieldState.value?.scalar_value?.bool_value
  val dense = isDenseDensity()
  val options = BooleanInputOptions
  SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
    options.forEachIndexed { index, (boolVal, label) ->
      SegmentedButton(
        selected = currentBool == boolVal,
        onClick = { controller.updateBoolean(path, boolVal) },
        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
        modifier = if (dense) Modifier.heightIn(min = 34.dp) else Modifier,
        contentPadding =
          if (dense) PaddingValues(horizontal = 10.dp, vertical = 4.dp)
          else SegmentedButtonDefaults.ContentPadding,
        label = {
          Text(
            stringResource(label),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
          )
        },
      )
    }
  }
}

@Composable
internal fun SelectOneWidget(
  control: ComponentState.ControlState,
  controller: FormRunnerViewModel,
) {
  val colors = MaterialTheme.colorScheme
  val path = control.canonicalPath
  val selectedValue = control.fieldState.value?.scalar_value?.string_value ?: ""
  val appearanceTokens = appearanceTokens(control.appearance)
  val isQuick = appearanceTokens.contains("quick")
  val isLikert = appearanceTokens.contains("likert")
  val allowAddEntity = appearanceTokens.contains("add-entity")
  var addedOptions by remember(path) { mutableStateOf<List<ResolvedChoiceOption>>(emptyList()) }
  val allOptions = control.options + addedOptions

  val runnerUiState by controller.uiState.collectAsState()
  val parentInfo =
    remember(control, runnerUiState.formState) {
      controller.parentQuestionInfoFor(control)
    }
  if (parentInfo != null && !parentInfo.isAnswered) {
    Text(
      text = stringResource(Res.string.forms_select_parent_first, parentInfo.label),
      style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant),
    )
    return
  }

  val candidateOptions = CascadingSelects.allowedOptions(allOptions, parentInfo?.selectedValues)

  if (candidateOptions.isEmpty() && !allowAddEntity) {
    Text(
      text = stringResource(Res.string.forms_no_matching_options),
      style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant),
    )
    return
  }

  val optionSpacing = if (isDenseDensity()) 4.dp else 8.dp
  Column(verticalArrangement = Arrangement.spacedBy(optionSpacing)) {
    if (candidateOptions.isEmpty()) {
      Text(
        text = stringResource(Res.string.forms_no_matching_options),
        style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant),
      )
    } else if (isLikert) {
      LikertScaleColumn(
        options = candidateOptions,
        selectedValue = selectedValue,
        onSelect = { value ->
          controller.updateString(path, value)
          if (isQuick) controller.nextStep()
        },
      )
    } else {
      candidateOptions.forEach { option ->
        val isSelected = selectedValue == option.value
        ChoiceCardRow(
          option = option,
          isSelected = isSelected,
          isMultiSelect = false,
          onClick = {
            controller.updateString(path, option.value)
            if (isQuick) controller.nextStep()
          },
        )
      }
    }
    if (allowAddEntity) {
      AddInlineEntitySection(
        existingValues = candidateOptions.map { it.value }.toSet(),
        onAdd = { added ->
          addedOptions = addedOptions + added
          controller.updateString(path, added.value)
        },
      )
    }
  }
}

@Composable
internal fun SelectMultipleWidget(
  control: ComponentState.ControlState,
  controller: FormRunnerViewModel,
) {
  val colors = MaterialTheme.colorScheme
  val path = control.canonicalPath
  val selectedValues: List<String> =
    control.fieldState.value?.list_value?.values?.mapNotNull { it.string_value }
      ?: control.fieldState.value?.scalar_value?.string_value?.split(' ')?.filter {
        it.isNotBlank()
      }
      ?: emptyList()
  val allowAddEntity = "add-entity" in appearanceTokens(control.appearance)
  var addedOptions by remember(path) { mutableStateOf<List<ResolvedChoiceOption>>(emptyList()) }
  val allOptions = control.options + addedOptions

  val runnerUiState by controller.uiState.collectAsState()
  val parentInfo =
    remember(control, runnerUiState.formState) {
      controller.parentQuestionInfoFor(control)
    }
  if (parentInfo != null && !parentInfo.isAnswered) {
    Text(
      text = stringResource(Res.string.forms_select_parent_first, parentInfo.label),
      style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant),
    )
    return
  }

  val candidateOptions = CascadingSelects.allowedOptions(allOptions, parentInfo?.selectedValues)

  if (candidateOptions.isEmpty() && !allowAddEntity) {
    Text(
      text = stringResource(Res.string.forms_no_matching_options),
      style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant),
    )
    return
  }

  val optionSpacing = if (isDenseDensity()) 4.dp else 8.dp
  Column(verticalArrangement = Arrangement.spacedBy(optionSpacing)) {
    if (candidateOptions.isEmpty()) {
      Text(
        text = stringResource(Res.string.forms_no_matching_options),
        style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant),
      )
    }
    candidateOptions.forEach { option ->
      val isSelected = option.value in selectedValues
      ChoiceCardRow(
        option = option,
        isSelected = isSelected,
        isMultiSelect = true,
        onClick = {
          val nextList =
            if (isSelected) {
              selectedValues - option.value
            } else {
              selectedValues + option.value
            }
          controller.updateMultiSelect(path, nextList)
        },
      )
    }
    if (allowAddEntity) {
      AddInlineEntitySection(
        existingValues = candidateOptions.map { it.value }.toSet(),
        onAdd = { added ->
          addedOptions = addedOptions + added
          controller.updateMultiSelect(path, selectedValues + added.value)
        },
      )
    }
  }
}

@Composable
private fun AddInlineEntitySection(
  existingValues: Set<String>,
  onAdd: (ResolvedChoiceOption) -> Unit,
) {
  var isAdding by remember { mutableStateOf(false) }
  var label by remember { mutableStateOf("") }
  if (!isAdding) {
    OutlinedButton(
      onClick = { isAdding = true },
      modifier = Modifier.fillMaxWidth(),
    ) {
      Icon(
        imageVector = Icons.Default.Add,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(stringResource(Res.string.forms_add_new))
    }
    return
  }
  OutlinedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FormOutlinedTextField(
        value = label,
        onValueChange = { label = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text(stringResource(Res.string.forms_new_item_placeholder)) },
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
      ) {
        TextButton(
          onClick = {
            label = ""
            isAdding = false
          }
        ) {
          Text(stringResource(Res.string.forms_cancel))
        }
        Button(
          enabled = label.isNotBlank(),
          onClick = {
            val trimmed = label.trim()
            val baseValue =
              trimmed
                .lowercase()
                .map { if (it.isLetterOrDigit()) it else '_' }
                .joinToString("")
                .trim('_')
                .ifEmpty { "new_item" }
            var candidate = baseValue
            var suffix = 2
            while (candidate in existingValues) {
              candidate = "${baseValue}_${suffix++}"
            }
            onAdd(ResolvedChoiceOption(value = candidate, label = ResolvedLabel(text = trimmed)))
            label = ""
            isAdding = false
          },
        ) {
          Text(stringResource(Res.string.forms_add))
        }
      }
    }
  }
}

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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceColors
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoice
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoiceImage
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.ui.common.FlatFilterChip
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.ChoiceImageRegistry
import org.openforis.collectone.v2.core.forms.ui.controls.AssistChip
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.FilledTonalButton
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_add_choice
import org.openforis.collectone.v2.web.resources.formeditor_any_unfiltered
import org.openforis.collectone.v2.web.resources.formeditor_append
import org.openforis.collectone.v2.web.resources.formeditor_cancel
import org.openforis.collectone.v2.web.resources.formeditor_choice_image_too_large
import org.openforis.collectone.v2.web.resources.formeditor_choices
import org.openforis.collectone.v2.web.resources.formeditor_choices_from_external_list
import org.openforis.collectone.v2.web.resources.formeditor_choose
import org.openforis.collectone.v2.web.resources.formeditor_collectors_choose_from
import org.openforis.collectone.v2.web.resources.formeditor_filter_all
import org.openforis.collectone.v2.web.resources.formeditor_filter_label
import org.openforis.collectone.v2.web.resources.formeditor_import_choices
import org.openforis.collectone.v2.web.resources.formeditor_import_choices_file
import org.openforis.collectone.v2.web.resources.formeditor_import_choices_message
import org.openforis.collectone.v2.web.resources.formeditor_label
import org.openforis.collectone.v2.web.resources.formeditor_label_in_language
import org.openforis.collectone.v2.web.resources.formeditor_new_data_table
import org.openforis.collectone.v2.web.resources.formeditor_new_map_layer
import org.openforis.collectone.v2.web.resources.formeditor_no_data_tables_available
import org.openforis.collectone.v2.web.resources.formeditor_no_map_layers_available
import org.openforis.collectone.v2.web.resources.formeditor_parent_choice
import org.openforis.collectone.v2.web.resources.formeditor_parent_value
import org.openforis.collectone.v2.web.resources.formeditor_remove_choice
import org.openforis.collectone.v2.web.resources.formeditor_replace
import org.openforis.collectone.v2.web.resources.formeditor_visual_colors
import org.openforis.collectone.v2.web.resources.formeditor_visual_images
import org.openforis.collectone.v2.web.resources.formeditor_visual_style
import org.openforis.collectone.v2.web.resources.formeditor_visual_text_only
import org.openforis.collectone.v2.web.ui.common.DropdownSelector
import org.openforis.collectone.v2.web.ui.common.SectionLabel
import org.openforis.collectone.v2.web.ui.common.TextFilePickResult
import org.openforis.collectone.v2.web.ui.common.openPlatformTextFilePicker
import org.openforis.collectone.v2.web.ui.formeditor.ChoiceActions
import org.openforis.collectone.v2.web.ui.formeditor.ChoiceFileImport
import org.openforis.collectone.v2.web.ui.formeditor.ConceptLinkActions
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.QuestionActions
import org.openforis.collectone.v2.web.ui.formeditor.activeLanguage
import org.openforis.collectone.v2.web.ui.formeditor.defaultLanguage
import org.openforis.collectone.v2.web.ui.formeditor.featureNounPluralText
import org.openforis.collectone.v2.web.ui.formeditor.featureNounText
import org.openforis.collectone.v2.web.ui.formeditor.form
import org.openforis.collectone.v2.web.ui.formeditor.languageDisplayName
import org.openforis.collectone.v2.web.ui.formeditor.saveto.datasetIcon
import org.openforis.collectone.v2.web.ui.formeditor.text

private enum class ChoiceVisualOption(val label: StringResource) {
  NONE(Res.string.formeditor_visual_text_only),
  COLOR(Res.string.formeditor_visual_colors),
  IMAGE(Res.string.formeditor_visual_images),
}

private fun choiceSourceIcon(source: ChoiceSource): ImageVector =
  when (source) {
    ChoiceSource.MANUAL -> Icons.AutoMirrored.Outlined.List
    ChoiceSource.MAP_LAYER -> Icons.Outlined.Layers
    ChoiceSource.DATA_TABLE -> Icons.Outlined.TableChart
  }

private fun choiceVisualIcon(visual: ChoiceVisualOption): ImageVector =
  when (visual) {
    ChoiceVisualOption.NONE -> Icons.Outlined.TextFields
    ChoiceVisualOption.COLOR -> Icons.Outlined.Palette
    ChoiceVisualOption.IMAGE -> Icons.Outlined.Image
  }

@Composable
internal fun ChoicesEditor(
  uiState: FormEditorUiState,
  choiceActions: ChoiceActions,
  questionActions: QuestionActions,
  conceptLinkActions: ConceptLinkActions,
  question: EditorQuestion,
  onOpenDataset: ((String) -> Unit)? = null,
  onCreateFormForDataset: ((String) -> Unit)? = null,
  onOpenForm: ((String) -> Unit)? = null,
  onCreateChoiceDataset: ((kind: DatasetKind, questionKey: String) -> Unit)? = null,
) {
  val key = question.key
  val colors = MaterialTheme.colorScheme
  val effectiveSource = uiState.choiceSourceFor(question)
  val questionIndex = uiState.form.questions.indexOfFirst { it.key == question.key }
  var imageError by remember { mutableStateOf<String?>(null) }
  var importDialogChoices by remember(key) { mutableStateOf<List<EditorChoice>?>(null) }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SectionLabel(stringResource(Res.string.formeditor_choices))
      if (!uiState.isReadOnly && effectiveSource == ChoiceSource.MANUAL) {
        TextButton(
          onClick = {
            openPlatformTextFilePicker(".csv,.tsv,.txt,text/csv,text/plain") { result ->
              if (result is TextFilePickResult.Picked) {
                val outcome = choiceActions.importChoicesFromFile(key, result.text, result.fileName)
                if (outcome is ChoiceFileImport.NeedsConfirmation) {
                  importDialogChoices = outcome.choices
                }
              }
            }
          }
        ) {
          Icon(
            Icons.Outlined.Description,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text(stringResource(Res.string.formeditor_import_choices_file))
        }
      }
    }

    importDialogChoices?.let { imported ->
      AlertDialog(
        onDismissRequest = { importDialogChoices = null },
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
              importDialogChoices = null
            }
          ) {
            Text(stringResource(Res.string.formeditor_replace))
          }
        },
        dismissButton = {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { importDialogChoices = null }) {
              Text(stringResource(Res.string.formeditor_cancel))
            }
            FilledTonalButton(
              onClick = {
                choiceActions.importQuestionChoices(key, imported, append = true)
                importDialogChoices = null
              }
            ) {
              Text(stringResource(Res.string.formeditor_append))
            }
          }
        },
      )
    }

    // A template's choices are always listed: it has no Map layers or Data tables to load from.
    if (!uiState.isTemplate) {
      DropdownSelector(
        label = stringResource(Res.string.formeditor_choices),
        selectedText = stringResource(effectiveSource.labelRes),
        options = ChoiceSource.entries,
        optionText = { stringResource(it.labelRes) },
        optionIcon = ::choiceSourceIcon,
        selectedIcon = choiceSourceIcon(effectiveSource),
        enabled = !uiState.isReadOnly,
        onSelect = { source ->
          choiceActions.setChoiceSource(key, source)
          // With no map layers or data tables of that kind yet, go straight to creating one (the
          // same "start empty or import" dialog as the survey editor).
          if (source.isDataset && uiState.choiceDatasetsFor(source).isEmpty()) {
            val kind =
              if (source == ChoiceSource.MAP_LAYER) DatasetKind.MAP_LAYER
              else DatasetKind.DATA_TABLE
            if (onCreateChoiceDataset != null) {
              onCreateChoiceDataset(kind, key)
            } else if (questionIndex >= 0) {
              choiceActions.createDatasetForChoiceQuestion(questionIndex, kind)
            }
          }
        },
      )
    }
    when (effectiveSource) {
      ChoiceSource.MANUAL -> {
        val hasImages = question.choices.any { it.image != null }
        val hasColors = question.choices.any { it.colorHex != null }
        var visualOverride by remember(question.key) { mutableStateOf<ChoiceVisualOption?>(null) }
        val currentVisual =
          visualOverride
            ?: when {
              hasImages -> ChoiceVisualOption.IMAGE
              hasColors -> ChoiceVisualOption.COLOR
              else -> ChoiceVisualOption.NONE
            }

        // In the Color style every choice has a color, including ones added or imported later.
        if (!uiState.isReadOnly && currentVisual == ChoiceVisualOption.COLOR) {
          val missingColors = question.choices.count { it.colorHex == null }
          LaunchedEffect(key, missingColors) {
            if (missingColors > 0) {
              questionActions.updateQuestion(key) { q ->
                q.copy(
                  choices =
                    q.choices.mapIndexed { idx, c ->
                      if (c.colorHex != null) c
                      else
                        c.copy(
                          colorHex = ChoiceColors.palette[idx % ChoiceColors.palette.size].second,
                          image = null,
                        )
                    }
                )
              }
            }
          }
        }

        val visualLabels = ChoiceVisualOption.entries.associateWith { stringResource(it.label) }
        DropdownSelector(
          label = stringResource(Res.string.formeditor_visual_style),
          selectedText = visualLabels.getValue(currentVisual),
          options = ChoiceVisualOption.entries,
          optionText = { visualLabels.getValue(it) },
          optionIcon = ::choiceVisualIcon,
          selectedIcon = choiceVisualIcon(currentVisual),
          enabled = !uiState.isReadOnly,
          onSelect = { visual ->
            visualOverride = visual
            when (visual) {
              ChoiceVisualOption.NONE -> {
                questionActions.updateQuestion(key) { q ->
                  q.copy(choices = q.choices.map { it.copy(colorHex = null, image = null) })
                }
              }
              ChoiceVisualOption.COLOR -> {
                questionActions.updateQuestion(key) { q ->
                  q.copy(
                    choices =
                      q.choices.mapIndexed { idx, c ->
                        val color =
                          c.colorHex ?: ChoiceColors.palette[idx % ChoiceColors.palette.size].second
                        c.copy(colorHex = color, image = null)
                      }
                  )
                }
              }
              ChoiceVisualOption.IMAGE -> {
                questionActions.updateQuestion(key) { q ->
                  q.copy(choices = q.choices.map { it.copy(colorHex = null) })
                }
              }
            }
          },
        )

        val precedingChoiceQuestions = uiState.form.eligibleCascadeParents(key)

        var parentChoiceFilter by
          remember(key, question.parentQuestionKey) {
            mutableStateOf<String?>(null)
          }

        val selectedParent = precedingChoiceQuestions.firstOrNull {
          it.key == question.parentQuestionKey || it.name == question.parentQuestionKey
        }

        CascadingParentSelector(
          uiState = uiState,
          question = question,
          precedingChoiceQuestions = precedingChoiceQuestions,
          selectedParent = selectedParent,
          onSelect = { selected ->
            choiceActions.updateQuestionParentKey(key, selected?.key ?: "")
            parentChoiceFilter = null
          },
        )

        if (selectedParent != null) {
          val parentChoices = selectedParent.resolvedChoices(uiState.datasets)
          if (parentChoices.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stringResource(Res.string.formeditor_filter_label),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
              )
              FlatFilterChip(
                selected = parentChoiceFilter == null,
                onClick = { parentChoiceFilter = null },
                label = { Text(stringResource(Res.string.formeditor_filter_all)) },
              )
              parentChoices.forEach { pChoice ->
                FlatFilterChip(
                  selected = parentChoiceFilter == pChoice.value,
                  onClick = {
                    parentChoiceFilter =
                      if (parentChoiceFilter == pChoice.value) null else pChoice.value
                  },
                  label = { Text(pChoice.label.ifBlank { pChoice.value }) },
                )
              }
            }
          }
        }

        // A linked question maps each choice to a value of the concept's code list.
        val concept = uiState.conceptOf(question)?.takeIf { it.codeList.isNotEmpty() }
        val activeLang = uiState.activeLanguage
        val defaultLang = uiState.defaultLanguage
        val isDefaultLang = uiState.isDefaultLanguageSelected
        val activeLangName = languageDisplayName(activeLang)
        val imageTooLargeMessage =
          stringResource(
            Res.string.formeditor_choice_image_too_large,
            EditorChoiceImage.MAX_BYTES / 1024,
          )

        val indexedChoices = question.choices.mapIndexed { idx, c -> idx to c }
        val visibleChoices =
          if (selectedParent != null && parentChoiceFilter != null) {
            indexedChoices.filter { (_, c) -> c.parentValue == parentChoiceFilter }
          } else {
            indexedChoices
          }

        visibleChoices.forEach { (i, choice) ->
          val choiceColorStyle =
            if (currentVisual == ChoiceVisualOption.COLOR) {
              ChoiceImageRegistry.parseChoiceColor(choice.colorHex)?.let { choiceColor ->
                ChoiceImageRegistry.choiceOptionColorStyle(
                  choiceColor = choiceColor,
                  isSelected = false,
                  surfaceColor = colors.surface,
                  onSurfaceColor = colors.onSurface,
                )
              }
            } else {
              null
            }
          val rowContent: @Composable () -> Unit = {
            Row(
              modifier =
                if (choiceColorStyle != null) {
                  Modifier.fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 8.dp)
                } else {
                  Modifier.fillMaxWidth()
                },
              verticalAlignment = Alignment.Top,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Box(modifier = Modifier.padding(top = 12.dp)) {
                when (currentVisual) {
                  ChoiceVisualOption.NONE -> ChoiceTextStyleIndicator()
                  ChoiceVisualOption.COLOR ->
                    ChoiceColorButton(
                      colorHex = choice.colorHex,
                      onSelect = { choiceActions.setChoiceColor(key, i, it) },
                      enabled = !uiState.isReadOnly,
                    )
                  ChoiceVisualOption.IMAGE ->
                    ChoiceImageButton(
                      image = choice.image,
                      onPicked = { image ->
                        imageError =
                          if (choiceActions.setChoiceImage(key, i, image)) null
                          else imageTooLargeMessage
                      },
                      onRemove = { choiceActions.setChoiceImage(key, i, null) },
                      onError = { imageError = it },
                      enabled = !uiState.isReadOnly,
                    )
                }
              }
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                OutlinedTextField(
                  value = choice.labelIn(activeLang, defaultLang),
                  onValueChange = { choiceActions.updateChoiceLabel(key, i, it) },
                  enabled = !uiState.isReadOnly,
                  label = {
                    Text(
                      if (isDefaultLang) stringResource(Res.string.formeditor_label)
                      else stringResource(Res.string.formeditor_label_in_language, activeLangName)
                    )
                  },
                  placeholder =
                    if (!isDefaultLang && choice.label.isNotBlank()) ({ Text(choice.label) })
                    else null,
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
                if (selectedParent != null) {
                  val parentChoices = selectedParent.resolvedChoices(uiState.datasets)
                  if (parentChoices.isNotEmpty()) {
                    val anyUnfilteredText = stringResource(Res.string.formeditor_any_unfiltered)
                    DropdownSelector(
                      label =
                        stringResource(
                          Res.string.formeditor_parent_choice,
                          selectedParent.label.ifBlank { selectedParent.name },
                        ),
                      selectedText =
                        parentChoices.firstOrNull { it.value == choice.parentValue }?.label
                          ?: choice.parentValue.ifBlank { anyUnfilteredText },
                      options = listOf(null) + parentChoices,
                      optionText = { it?.label ?: anyUnfilteredText },
                      enabled = !uiState.isReadOnly,
                      onSelect = { selected ->
                        choiceActions.updateChoiceParentValue(key, i, selected?.value ?: "")
                      },
                    )
                  } else {
                    OutlinedTextField(
                      value = choice.parentValue,
                      onValueChange = { choiceActions.updateChoiceParentValue(key, i, it) },
                      enabled = !uiState.isReadOnly,
                      label = {
                        Text(
                          stringResource(
                            Res.string.formeditor_parent_value,
                            selectedParent.label.ifBlank { selectedParent.name },
                          )
                        )
                      },
                      singleLine = true,
                      modifier = Modifier.fillMaxWidth(),
                    )
                  }
                }
                if (concept != null) {
                  ChoiceConceptLinkChip(
                    concept = concept,
                    choice = choice,
                    language = uiState.activeLanguage,
                    onSelect = { conceptLinkActions.setChoiceCode(key, i, it) },
                    enabled = !uiState.isReadOnly,
                  )
                }
              }
              if (!uiState.isReadOnly) {
                IconButton(
                  onClick = { choiceActions.removeChoice(key, i) },
                  modifier = Modifier.padding(top = 12.dp).size(32.dp),
                ) {
                  Icon(
                    Icons.Outlined.Close,
                    contentDescription = stringResource(Res.string.formeditor_remove_choice),
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
          if (choiceColorStyle != null) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = choiceColorStyle.containerColor,
              border = BorderStroke(1.5.dp, choiceColorStyle.borderColor),
              modifier = Modifier.fillMaxWidth().testTag("editor-choice-color-row-${choice.value}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                  modifier =
                    Modifier.width(5.dp)
                      .fillMaxHeight()
                      .background(choiceColorStyle.accentStripeColor)
                )
                Box(modifier = Modifier.weight(1f)) { rowContent() }
              }
            }
          } else {
            rowContent()
          }
        }
        imageError?.let {
          Text(
            text = it,
            style = MaterialTheme.typography.bodySmall,
            color = colors.error,
          )
        }
        if (!uiState.isReadOnly) {
          TextButton(
            onClick = {
              choiceActions.addChoice(key)
              val assignedParentVal = parentChoiceFilter
              if (assignedParentVal != null) {
                choiceActions.updateChoiceParentValue(key, question.choices.size, assignedParentVal)
              }
              if (currentVisual == ChoiceVisualOption.COLOR) {
                questionActions.updateQuestion(key) { q ->
                  val lastIdx = q.choices.lastIndex
                  if (lastIdx >= 0) {
                    val color = ChoiceColors.palette[lastIdx % ChoiceColors.palette.size].second
                    q.copy(
                      choices =
                        q.choices.mapIndexed { idx, c ->
                          if (idx == lastIdx && c.colorHex == null)
                            c.copy(colorHex = color, image = null)
                          else c
                        }
                    )
                  } else {
                    q
                  }
                }
              }
            }
          ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(Res.string.formeditor_add_choice))
          }
        }
      }
      ChoiceSource.MAP_LAYER,
      ChoiceSource.DATA_TABLE -> {
        val availableDatasets = uiState.choiceDatasetsFor(effectiveSource)
        val selectedDataset =
          uiState.choiceDatasetFor(question)?.takeIf {
            it.isMapLayer == (effectiveSource == ChoiceSource.MAP_LAYER)
          }
        val isMapLayerSource = effectiveSource == ChoiceSource.MAP_LAYER
        val noDatasetsText =
          if (isMapLayerSource) stringResource(Res.string.formeditor_no_map_layers_available)
          else stringResource(Res.string.formeditor_no_data_tables_available)
        val newDatasetText =
          if (isMapLayerSource) stringResource(Res.string.formeditor_new_map_layer)
          else stringResource(Res.string.formeditor_new_data_table)
        val targetKind =
          if (effectiveSource == ChoiceSource.MAP_LAYER) DatasetKind.MAP_LAYER
          else DatasetKind.DATA_TABLE

        if (availableDatasets.isEmpty() && question.choiceDatasetId.isNullOrBlank()) {
          Text(
            text = noDatasetsText,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
          )
          if (!uiState.isReadOnly) {
            OutlinedButton(
              onClick = {
                if (onCreateChoiceDataset != null) {
                  onCreateChoiceDataset(targetKind, key)
                } else if (questionIndex >= 0) {
                  choiceActions.createDatasetForChoiceQuestion(questionIndex, targetKind)
                }
              }
            ) {
              Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(newDatasetText)
            }
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (availableDatasets.isNotEmpty()) {
              Box(modifier = Modifier.weight(1f)) {
                DropdownSelector(
                  label = stringResource(effectiveSource.labelRes),
                  selectedText =
                    selectedDataset?.displayName
                      ?: question.choiceDatasetId?.takeIf { it.isNotBlank() }
                      ?: stringResource(Res.string.formeditor_choose),
                  options = availableDatasets,
                  optionText = { it.displayName },
                  optionIcon = ::datasetIcon,
                  enabled = !uiState.isReadOnly,
                  onSelect = { choiceActions.setChoiceDataset(key, it.id) },
                )
              }
            }
            if (!uiState.isReadOnly) {
              OutlinedButton(
                onClick = {
                  if (onCreateChoiceDataset != null) {
                    onCreateChoiceDataset(targetKind, key)
                  } else if (questionIndex >= 0) {
                    choiceActions.createDatasetForChoiceQuestion(questionIndex, targetKind)
                  }
                }
              ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(newDatasetText)
              }
            }
          }
          if (selectedDataset != null) {
            val count = selectedDataset.rows.size
            val noun =
              if (count == 1) selectedDataset.featureNounText()
              else selectedDataset.featureNounPluralText()
            Text(
              text =
                pluralStringResource(
                  Res.plurals.formeditor_collectors_choose_from,
                  count,
                  count,
                  noun,
                  selectedDataset.displayName,
                ),
              style = MaterialTheme.typography.bodySmall,
              color = colors.onSurfaceVariant,
            )
            if (onOpenDataset != null) {
              AssistChip(
                onClick = { onOpenDataset(selectedDataset.id) },
                label = { Text(selectedDataset.displayName) },
                leadingIcon = {
                  Icon(
                    datasetIcon(selectedDataset),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                },
              )
            }
            AllowAddEntityControl(
              question = question,
              dataset = selectedDataset,
              actions = choiceActions,
              onCreateFormForDataset = onCreateFormForDataset.takeIf { !uiState.isReadOnly },
              onOpenForm = onOpenForm,
              enabled = !uiState.isReadOnly,
            )
          } else if (!question.choiceDatasetId.isNullOrBlank()) {
            Text(
              text =
                stringResource(
                  Res.string.formeditor_choices_from_external_list,
                  question.choiceDatasetId.orEmpty(),
                ),
              style = MaterialTheme.typography.bodySmall,
              color = colors.onSurfaceVariant,
            )
          }
        }
        val precedingChoiceQuestions = uiState.form.eligibleCascadeParents(key)
        val selectedParent = precedingChoiceQuestions.firstOrNull {
          it.key == question.parentQuestionKey || it.name == question.parentQuestionKey
        }
        CascadingParentSelector(
          uiState = uiState,
          question = question,
          precedingChoiceQuestions = precedingChoiceQuestions,
          selectedParent = selectedParent,
          onSelect = { selected ->
            choiceActions.updateQuestionParentKey(key, selected?.key ?: "")
          },
        )
      }
    }
  }
}

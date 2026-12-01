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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.TextFields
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
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceColors
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoiceImage
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.ui.common.FlatFilterChip
import org.openforis.collectone.v2.core.forms.ui.choice.ChoiceImageRegistry
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_add_choice
import org.openforis.collectone.v2.web.resources.formeditor_any_unfiltered
import org.openforis.collectone.v2.web.resources.formeditor_choice_image_too_large
import org.openforis.collectone.v2.web.resources.formeditor_filter_all
import org.openforis.collectone.v2.web.resources.formeditor_filter_label
import org.openforis.collectone.v2.web.resources.formeditor_label
import org.openforis.collectone.v2.web.resources.formeditor_label_in_language
import org.openforis.collectone.v2.web.resources.formeditor_parent_choice
import org.openforis.collectone.v2.web.resources.formeditor_parent_value
import org.openforis.collectone.v2.web.resources.formeditor_remove_choice
import org.openforis.collectone.v2.web.resources.formeditor_visual_colors
import org.openforis.collectone.v2.web.resources.formeditor_visual_images
import org.openforis.collectone.v2.web.resources.formeditor_visual_style
import org.openforis.collectone.v2.web.resources.formeditor_visual_text_only
import org.openforis.collectone.v2.web.ui.common.DropdownSelector
import org.openforis.collectone.v2.web.ui.formeditor.ChoiceActions
import org.openforis.collectone.v2.web.ui.formeditor.ConceptLinkActions
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.QuestionActions
import org.openforis.collectone.v2.web.ui.formeditor.activeLanguage
import org.openforis.collectone.v2.web.ui.formeditor.defaultLanguage
import org.openforis.collectone.v2.web.ui.formeditor.form
import org.openforis.collectone.v2.web.ui.formeditor.languageDisplayName
import org.openforis.collectone.v2.web.ui.formeditor.text

private enum class ChoiceVisualOption(val label: StringResource) {
  NONE(Res.string.formeditor_visual_text_only),
  COLOR(Res.string.formeditor_visual_colors),
  IMAGE(Res.string.formeditor_visual_images),
}

private fun choiceVisualIcon(visual: ChoiceVisualOption): ImageVector =
  when (visual) {
    ChoiceVisualOption.NONE -> Icons.Outlined.TextFields
    ChoiceVisualOption.COLOR -> Icons.Outlined.Palette
    ChoiceVisualOption.IMAGE -> Icons.Outlined.Image
  }

/**
 * The choices listed in the Form itself: their visual style, cascading parent, and one row per
 * choice.
 */
@Composable
internal fun ManualChoices(
  uiState: FormEditorUiState,
  choiceActions: ChoiceActions,
  questionActions: QuestionActions,
  conceptLinkActions: ConceptLinkActions,
  question: EditorQuestion,
  imageError: String?,
  onImageErrorChange: (String?) -> Unit,
) {
  val key = question.key
  val colors = MaterialTheme.colorScheme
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
              parentChoiceFilter = if (parentChoiceFilter == pChoice.value) null else pChoice.value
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
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 8.dp)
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
                  onImageErrorChange(
                    if (choiceActions.setChoiceImage(key, i, image)) null else imageTooLargeMessage
                  )
                },
                onRemove = { choiceActions.setChoiceImage(key, i, null) },
                onError = onImageErrorChange,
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
              if (!isDefaultLang && choice.label.isNotBlank()) ({ Text(choice.label) }) else null,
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
              Modifier.width(5.dp).fillMaxHeight().background(choiceColorStyle.accentStripeColor)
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
                    if (idx == lastIdx && c.colorHex == null) c.copy(colorHex = color, image = null)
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

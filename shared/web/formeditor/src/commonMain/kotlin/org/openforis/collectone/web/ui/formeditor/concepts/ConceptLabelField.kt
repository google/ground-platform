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
package org.openforis.collectone.web.ui.formeditor.concepts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.ConceptLinking
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.DropdownMenuItem
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_add_label_to_dictionary
import org.openforis.collectone.web.resources.formeditor_add_label_to_organization_dictionary
import org.openforis.collectone.web.resources.formeditor_concept_type_answers
import org.openforis.collectone.web.resources.formeditor_label
import org.openforis.collectone.web.resources.formeditor_label_in_language
import org.openforis.collectone.web.resources.formeditor_note_text
import org.openforis.collectone.web.resources.formeditor_note_text_in_language
import org.openforis.collectone.web.resources.formeditor_standard_fields
import org.openforis.collectone.web.ui.common.IsoLanguages
import org.openforis.collectone.web.ui.formeditor.ConceptLinkActions
import org.openforis.collectone.web.ui.formeditor.ConceptSuggestion
import org.openforis.collectone.web.ui.formeditor.ConceptSuggestionsState
import org.openforis.collectone.web.ui.formeditor.FormConceptLinkUiState
import org.openforis.collectone.web.ui.formeditor.FormEditorMessage
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.QuestionActions
import org.openforis.collectone.web.ui.formeditor.QuestionFieldTarget
import org.openforis.collectone.web.ui.formeditor.activeLanguage
import org.openforis.collectone.web.ui.formeditor.defaultLanguage
import org.openforis.collectone.web.ui.formeditor.questionTypeIcon
import org.openforis.collectone.web.ui.formeditor.rememberSyncedPropertyFieldState
import org.openforis.collectone.web.ui.formeditor.syncedPropertyFieldColors
import org.openforis.collectone.web.ui.formeditor.text

/** How long typing must pause before the label is searched for standard fields. */
private const val SUGGESTION_DEBOUNCE_MS = 250L

/**
 * The question's **Label** field with standard-field autocomplete (see
 * `docs/technical/model/library/01-concepts.md`, "Linking Form Fields"): after the designer pauses
 * typing, up to five matching dictionary concepts appear under the field. The list never takes
 * focus or links anything by itself; Esc or clicking elsewhere dismisses it.
 */
@Composable
internal fun ConceptLabelField(
  uiState: FormEditorUiState,
  conceptLinkUiState: FormConceptLinkUiState,
  questionActions: QuestionActions,
  conceptLinkActions: ConceptLinkActions,
  question: EditorQuestion,
) {
  val key = question.key
  val isNote = question.type == EditorQuestionType.NOTE
  val activeLang = uiState.activeLanguage
  val defaultLang = uiState.defaultLanguage
  val isDefaultLang = uiState.isDefaultLanguageSelected
  val currentLabel = question.labelIn(activeLang, defaultLang)
  val activeLangName = IsoLanguages.findByCode(activeLang)?.name ?: activeLang
  // Only the designer's typing searches; selecting a question with a label doesn't.
  var edited by remember(key, activeLang) { mutableStateOf(false) }
  LaunchedEffect(key, activeLang, currentLabel, edited, uiState.isReadOnly) {
    if (!edited || isNote || uiState.isReadOnly) return@LaunchedEffect
    delay(SUGGESTION_DEBOUNCE_MS)
    conceptLinkActions.requestConceptSuggestions(key, currentLabel)
  }
  val suggestions =
    conceptLinkUiState.conceptSuggestions?.takeIf {
      it.questionKey == key && !it.isExplicitSearch && !uiState.isReadOnly
    }
  val labelSync = rememberSyncedPropertyFieldState(key, QuestionFieldTarget.Label)
  Box {
    val fieldLabel = conceptLabelText(isDefaultLang, isNote, activeLangName)
    OutlinedTextField(
      value = currentLabel,
      onValueChange = { v ->
        edited = true
        questionActions.updateQuestionLabel(key, v)
      },
      enabled = !uiState.isReadOnly,
      colors = syncedPropertyFieldColors(labelSync.isSyncedFromCanvas),
      label = { Text(fieldLabel) },
      placeholder =
        question.label.takeIf { !isDefaultLang && it.isNotBlank() }?.let { { Text(it) } },
      minLines = 2,
      modifier =
        Modifier.fillMaxWidth().then(labelSync.modifier).onPreviewKeyEvent { event ->
          val shouldDismiss =
            suggestions != null && event.type == KeyEventType.KeyDown && event.key == Key.Escape
          if (shouldDismiss) conceptLinkActions.dismissConceptSuggestions()
          shouldDismiss
        },
    )
    ConceptSuggestionsDropdown(
      suggestions = suggestions,
      uiState = uiState,
      conceptLinkActions = conceptLinkActions,
    )
  }
}

@Composable
private fun conceptLabelText(
  isDefaultLang: Boolean,
  isNote: Boolean,
  activeLangName: String,
): String =
  when {
    isDefaultLang && isNote -> stringResource(Res.string.formeditor_note_text)
    isDefaultLang -> stringResource(Res.string.formeditor_label)
    isNote -> stringResource(Res.string.formeditor_note_text_in_language, activeLangName)
    else -> stringResource(Res.string.formeditor_label_in_language, activeLangName)
  }

@Composable
private fun ConceptSuggestionsDropdown(
  suggestions: ConceptSuggestionsState?,
  uiState: FormEditorUiState,
  conceptLinkActions: ConceptLinkActions,
) {
  DropdownMenu(
    expanded = suggestions != null,
    onDismissRequest = conceptLinkActions::dismissConceptSuggestions,
    // Non-focusable, so typing continues in the Label field while the list is open.
    properties = PopupProperties(focusable = false),
    modifier = Modifier.widthIn(min = 280.dp, max = 420.dp),
  ) {
    if (suggestions != null) {
      Text(
        text = stringResource(Res.string.formeditor_standard_fields),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
      )
      SuggestionItems(suggestions, uiState, conceptLinkActions)
    }
  }
}

/** Suggestion rows, then the "Add to dictionary" row when the user may add concepts. */
@Composable
internal fun SuggestionItems(
  suggestions: ConceptSuggestionsState,
  uiState: FormEditorUiState,
  actions: ConceptLinkActions,
  onError: (FormEditorMessage) -> Unit = {},
) {
  suggestions.suggestions.forEach { suggestion ->
    DropdownMenuItem(
      text = { SuggestionRow(suggestion) },
      leadingIcon = {
        Icon(
          questionTypeIcon(ConceptLinking.questionTypeFor(suggestion.concept.dataType)),
          contentDescription = stringResource(suggestion.concept.dataType.labelRes),
          modifier = Modifier.size(18.dp),
          tint = MaterialTheme.colorScheme.primary,
        )
      },
      onClick = { actions.linkConcept(suggestions.questionKey, suggestion.concept.id) },
    )
  }
  suggestions.addToDictionaryLabel?.let { label ->
    if (suggestions.suggestions.isNotEmpty()) HorizontalDivider()
    val organization = uiState.library.organizationName
    val addText =
      if (organization != null) {
        stringResource(Res.string.formeditor_add_label_to_dictionary, label, organization)
      } else {
        stringResource(Res.string.formeditor_add_label_to_organization_dictionary, label)
      }
    DropdownMenuItem(
      text = {
        Text(
          text = addText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
      onClick = {
        actions.addLabelToDictionary(suggestions.questionKey)?.let(onError)
        actions.dismissConceptSuggestions()
      },
    )
  }
}

@Composable
private fun SuggestionRow(suggestion: ConceptSuggestion) {
  Column(modifier = Modifier.padding(vertical = 4.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = suggestion.label,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
      )
      TonalBadge(text = suggestion.sourceLabel, tone = BadgeTone.SECONDARY)
    }
    val details =
      listOfNotNull(
          suggestion.description.takeIf { it.isNotBlank() },
          stringResource(
              Res.string.formeditor_concept_type_answers,
              stringResource(suggestion.concept.dataType.labelRes),
            )
            .takeUnless { suggestion.isTypeCompatible },
        )
        .joinToString(" · ")
    if (details.isNotEmpty()) {
      Text(
        text = details,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

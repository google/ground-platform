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
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.ConceptLinking
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.library.LibraryConcept
import org.openforis.collectone.app.domain.validation.EditorIssue
import org.openforis.collectone.app.ui.common.displayMessage
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_cancel
import org.openforis.collectone.web.resources.formeditor_concept_id_version
import org.openforis.collectone.web.resources.formeditor_concept_not_in_dictionary
import org.openforis.collectone.web.resources.formeditor_concept_reference
import org.openforis.collectone.web.resources.formeditor_concept_unit
import org.openforis.collectone.web.resources.formeditor_link_to_standard_field_button
import org.openforis.collectone.web.resources.formeditor_link_to_standard_field_title
import org.openforis.collectone.web.resources.formeditor_no_dictionary_yet
import org.openforis.collectone.web.resources.formeditor_no_standard_fields_available
import org.openforis.collectone.web.resources.formeditor_no_standard_fields_match
import org.openforis.collectone.web.resources.formeditor_not_matched
import org.openforis.collectone.web.resources.formeditor_search_the_dictionary
import org.openforis.collectone.web.resources.formeditor_standard_value
import org.openforis.collectone.web.resources.formeditor_unlink_standard_field
import org.openforis.collectone.web.resources.formeditor_use_standard_label
import org.openforis.collectone.web.ui.common.DropdownSelector
import org.openforis.collectone.web.ui.formeditor.ConceptLinkActions
import org.openforis.collectone.web.ui.formeditor.FormConceptLinkUiState
import org.openforis.collectone.web.ui.formeditor.FormEditorMessage
import org.openforis.collectone.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.web.ui.formeditor.activeLanguage
import org.openforis.collectone.web.ui.formeditor.defaultLanguage
import org.openforis.collectone.web.ui.formeditor.text

/**
 * The linked standard field of [question]: a chip `<Source> · <Label>` whose tooltip shows the
 * concept's definition and references, with **Unlink** and, when the question's label differs,
 * **Use standard label**.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConceptLinkChip(
  uiState: FormEditorUiState,
  actions: ConceptLinkActions,
  question: EditorQuestion,
) {
  val link = question.conceptLink ?: return
  val concept = uiState.conceptOf(question)
  val language = uiState.activeLanguage
  val standardLabel = concept?.label?.get(language)
  val currentQuestionLabel = question.displayLabel(uiState.activeLanguage, uiState.defaultLanguage)
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      TooltipBox(
        positionProvider =
          TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(conceptTooltip(concept, language, link.conceptId)) } },
        state = rememberTooltipState(),
        modifier = Modifier.weight(1f, fill = false),
      ) {
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(
              text =
                if (concept == null) link.conceptId
                else "${uiState.library.sourceLabel(concept)} · $standardLabel",
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
      if (!uiState.isReadOnly) {
        IconButton(onClick = { actions.unlinkConcept(question.key) }) {
          Icon(
            Icons.Outlined.LinkOff,
            contentDescription = stringResource(Res.string.formeditor_unlink_standard_field),
          )
        }
      }
    }
    if (
      !uiState.isReadOnly &&
        standardLabel != null &&
        standardLabel.isNotBlank() &&
        standardLabel != currentQuestionLabel
    ) {
      TextButton(onClick = { actions.useStandardLabel(question.key) }) {
        Text(
          stringResource(Res.string.formeditor_use_standard_label, standardLabel),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun conceptTooltip(concept: LibraryConcept?, language: String, conceptId: String): String {
  if (concept == null)
    return stringResource(Res.string.formeditor_concept_not_in_dictionary, conceptId)
  val unit = ConceptLinking.unitLabel(concept.unit)
  return listOfNotNull(
      concept.description.get(language).takeIf { it.isNotBlank() },
      if (unit.isNotBlank()) stringResource(Res.string.formeditor_concept_unit, unit) else null,
      if (concept.references.isNotEmpty()) {
        stringResource(Res.string.formeditor_concept_reference, concept.references.joinToString())
      } else {
        null
      },
      stringResource(
        Res.string.formeditor_concept_id_version,
        if (concept.id.startsWith("org.")) concept.id.substringAfterLast('.') else concept.id,
        concept.version.toString(),
      ),
    )
    .joinToString("\n")
}

/** **Link to standard field…**, which opens [ConceptSearchDialog] for [question]. */
@Composable
internal fun LinkToStandardFieldButton(
  actions: ConceptLinkActions,
  question: EditorQuestion,
  enabled: Boolean = true,
) {
  if (!enabled || question.conceptLink != null || question.type == EditorQuestionType.NOTE) return
  OutlinedButton(onClick = { actions.openConceptSearch(question.key) }) {
    Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(stringResource(Res.string.formeditor_link_to_standard_field_button))
  }
}

/** Searching the dictionary explicitly, from [LinkToStandardFieldButton]. */
@Composable
internal fun ConceptSearchDialog(
  uiState: FormEditorUiState,
  conceptLinkUiState: FormConceptLinkUiState,
  actions: ConceptLinkActions,
) {
  val search = conceptLinkUiState.conceptSuggestions?.takeIf { it.isExplicitSearch } ?: return
  var error by remember { mutableStateOf<FormEditorMessage?>(null) }
  AlertDialog(
    onDismissRequest = actions::dismissConceptSuggestions,
    title = { Text(stringResource(Res.string.formeditor_link_to_standard_field_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = search.query,
          onValueChange = actions::updateConceptSearchQuery,
          label = { Text(stringResource(Res.string.formeditor_search_the_dictionary)) },
          leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            ),
          modifier = Modifier.fillMaxWidth(),
        )
        Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
          if (search.suggestions.isEmpty()) {
            val trimmedQuery = search.query.trim()
            Text(
              text =
                when {
                  uiState.library.library.concepts.isEmpty() ->
                    stringResource(Res.string.formeditor_no_dictionary_yet)
                  trimmedQuery.isEmpty() ->
                    stringResource(Res.string.formeditor_no_standard_fields_available)
                  else ->
                    stringResource(Res.string.formeditor_no_standard_fields_match, trimmedQuery)
                },
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(vertical = 8.dp),
            )
          }
          SuggestionItems(search, uiState, actions, onError = { error = it })
        }
        error?.let {
          Text(
            it.text(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = actions::dismissConceptSuggestions) {
        Text(stringResource(Res.string.formeditor_cancel))
      }
    },
  )
}

/** Concept link warnings for one question. They're advice and never block publishing. */
@Composable
internal fun ConceptWarnings(warnings: List<EditorIssue>) {
  if (warnings.isEmpty()) return
  Surface(
    color = MaterialTheme.colorScheme.tertiaryContainer,
    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    shape = MaterialTheme.shapes.small,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(Icons.Outlined.Warning, contentDescription = null, modifier = Modifier.size(16.dp))
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        warnings.forEach { Text(it.displayMessage(), style = MaterialTheme.typography.bodySmall) }
      }
    }
  }
}

/**
 * Which code-list value of [concept] manual [choice] means (`collectone_code`), so answers can be
 * added up across Forms.
 */
@Composable
internal fun ChoiceCodeSelector(
  concept: LibraryConcept,
  choice: EditorChoice,
  language: String,
  onSelect: (String?) -> Unit,
  enabled: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val selected = concept.codeList.firstOrNull { it.code == choice.code }
  val notMatched = stringResource(Res.string.formeditor_not_matched)
  DropdownSelector(
    label = stringResource(Res.string.formeditor_standard_value),
    selectedText = selected?.label?.get(language) ?: choice.code ?: notMatched,
    options = listOf(null) + concept.codeList,
    optionText = { item -> item?.let { "${it.label.get(language)} (${it.code})" } ?: notMatched },
    onSelect = { item -> onSelect(item?.code) },
    enabled = enabled,
    modifier = modifier,
  )
}

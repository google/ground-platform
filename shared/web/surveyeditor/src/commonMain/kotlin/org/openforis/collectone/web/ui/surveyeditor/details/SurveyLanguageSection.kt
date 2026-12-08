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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.SurfaceAlphas
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.InputChip
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.core.forms.ui.controls.clickable
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_clear_search
import org.openforis.collectone.web.resources.surveyeditor_close
import org.openforis.collectone.web.resources.surveyeditor_details_remove_item
import org.openforis.collectone.web.resources.surveyeditor_language_add
import org.openforis.collectone.web.resources.surveyeditor_language_added
import org.openforis.collectone.web.resources.surveyeditor_language_default
import org.openforis.collectone.web.resources.surveyeditor_language_default_chip
import org.openforis.collectone.web.resources.surveyeditor_language_hint
import org.openforis.collectone.web.resources.surveyeditor_language_matches
import org.openforis.collectone.web.resources.surveyeditor_language_no_matches
import org.openforis.collectone.web.resources.surveyeditor_language_none_selected
import org.openforis.collectone.web.resources.surveyeditor_language_picker_title
import org.openforis.collectone.web.resources.surveyeditor_language_popular
import org.openforis.collectone.web.resources.surveyeditor_language_search_label
import org.openforis.collectone.web.resources.surveyeditor_language_search_placeholder
import org.openforis.collectone.web.resources.surveyeditor_language_supported
import org.openforis.collectone.web.resources.surveyeditor_language_title
import org.openforis.collectone.web.resources.surveyeditor_select
import org.openforis.collectone.web.ui.common.DropdownSelector
import org.openforis.collectone.web.ui.common.IsoLanguage
import org.openforis.collectone.web.ui.common.IsoLanguages
import org.openforis.collectone.web.ui.surveyeditor.SurveyDetailsActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyDetailsUiState
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorUiState

@Composable
fun LanguageSelectorSection(uiState: SurveyEditorUiState, actions: SurveyDetailsActions) =
  LanguageSelectorSection(
    uiState =
      SurveyDetailsUiState(details = uiState.details, lifecycleState = uiState.lifecycleState),
    actions = actions,
  )

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguageSelectorSection(uiState: SurveyDetailsUiState, actions: SurveyDetailsActions) {
  val details = uiState.details
  val supported =
    remember(details.supportedLanguages) {
      details.supportedLanguages.sortedBy { code ->
        (IsoLanguages.findByCode(code)?.name ?: code).lowercase()
      }
    }
  val defaultLang = details.defaultLanguage
  var showPicker by remember { mutableStateOf(false) }

  if (showPicker && !uiState.isReadOnly) {
    LanguagePickerDialog(
      selectedCodes = supported.toSet(),
      onAddLanguage = { lang -> actions.addSupportedLanguage(lang.code) },
      onDismiss = { showPicker = false },
    )
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      stringResource(Res.string.surveyeditor_language_title),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
    )
    Text(
      stringResource(Res.string.surveyeditor_language_hint),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    SupportedLanguagesChipsSection(
      supported = supported,
      defaultLang = defaultLang,
      isReadOnly = uiState.isReadOnly,
      onSetDefault = actions::setDefaultLanguage,
      onRemove = actions::removeSupportedLanguage,
      onOpenPicker = { showPicker = true },
    )

    // Default language selector (only needed when more than one language is supported)
    if (supported.size > 1) {
      DefaultLanguageDropdown(
        supported = supported,
        defaultLang = defaultLang,
        isReadOnly = uiState.isReadOnly,
        onSetDefault = actions::setDefaultLanguage,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupportedLanguagesChipsSection(
  supported: List<String>,
  defaultLang: String,
  isReadOnly: Boolean,
  onSetDefault: (String) -> Unit,
  onRemove: (String) -> Unit,
  onOpenPicker: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      stringResource(Res.string.surveyeditor_language_supported),
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.Medium,
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      supported.forEach { code ->
        val displayName = IsoLanguages.findByCode(code)?.name ?: code
        val isDefault = code.equals(defaultLang, ignoreCase = true)
        InputChip(
          selected = isDefault,
          onClick = { onSetDefault(code) },
          enabled = !isReadOnly,
          label = {
            Text(
              if (supported.size > 1 && isDefault) {
                stringResource(Res.string.surveyeditor_language_default_chip, displayName)
              } else {
                displayName
              }
            )
          },
          modifier = Modifier.height(32.dp),
          trailingIcon =
            if (!isReadOnly && supported.size > 1) {
              {
                IconButton(onClick = { onRemove(code) }, modifier = Modifier.size(18.dp)) {
                  Icon(
                    Icons.Outlined.Close,
                    contentDescription =
                      stringResource(Res.string.surveyeditor_details_remove_item, displayName),
                    modifier = Modifier.size(14.dp),
                  )
                }
              }
            } else {
              null
            },
        )
      }
      if (!isReadOnly) {
        OutlinedButton(
          onClick = onOpenPicker,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.height(32.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(stringResource(Res.string.surveyeditor_language_add))
        }
      }
    }
  }
}

@Composable
private fun DefaultLanguageDropdown(
  supported: List<String>,
  defaultLang: String,
  isReadOnly: Boolean,
  onSetDefault: (String) -> Unit,
) {
  val defaultLabel =
    IsoLanguages.findByCode(defaultLang)?.name
      ?: defaultLang.ifEmpty { stringResource(Res.string.surveyeditor_language_none_selected) }
  Box(modifier = Modifier.widthIn(max = 380.dp)) {
    DropdownSelector(
      label = stringResource(Res.string.surveyeditor_language_default),
      selectedText = defaultLabel,
      options = supported,
      optionText = { code -> IsoLanguages.findByCode(code)?.name ?: code },
      enabled = !isReadOnly,
      onSelect = onSetDefault,
    )
  }
}

/**
 * Searchable dialog allowing the user to search the full catalog of ISO 639-3 languages by code or
 * name and add them to the survey.
 */
@Composable
private fun LanguagePickerDialog(
  selectedCodes: Set<String>,
  onAddLanguage: (IsoLanguage) -> Unit,
  onDismiss: () -> Unit,
) {
  var searchQuery by remember { mutableStateOf("") }
  val searchResults = remember(searchQuery) { IsoLanguages.search(searchQuery, limit = 40) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          Icons.Outlined.Language,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(stringResource(Res.string.surveyeditor_language_picker_title))
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = 360.dp, max = 500.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        LanguageSearchField(
          searchQuery = searchQuery,
          onQueryChange = { searchQuery = it },
          onClear = { searchQuery = "" },
        )
        Text(
          text =
            if (searchQuery.isBlank()) {
              stringResource(Res.string.surveyeditor_language_popular)
            } else {
              pluralStringResource(
                Res.plurals.surveyeditor_language_matches,
                searchResults.size,
                searchResults.size,
              )
            },
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LanguageSearchResultsSurface(
          searchQuery = searchQuery,
          searchResults = searchResults,
          selectedCodes = selectedCodes,
          onSelect = { lang ->
            onAddLanguage(lang)
            onDismiss()
          },
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(Res.string.surveyeditor_close)) }
    },
  )
}

@Composable
private fun LanguageSearchField(
  searchQuery: String,
  onQueryChange: (String) -> Unit,
  onClear: () -> Unit,
) {
  OutlinedTextField(
    value = searchQuery,
    onValueChange = onQueryChange,
    label = { Text(stringResource(Res.string.surveyeditor_language_search_label)) },
    placeholder = { Text(stringResource(Res.string.surveyeditor_language_search_placeholder)) },
    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
    trailingIcon = {
      if (searchQuery.isNotEmpty()) {
        IconButton(onClick = onClear) {
          Icon(
            Icons.Outlined.Close,
            contentDescription = stringResource(Res.string.surveyeditor_clear_search),
          )
        }
      }
    },
    singleLine = true,
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
      ),
    modifier = Modifier.fillMaxWidth(),
  )
}

@Composable
private fun LanguageSearchResultsSurface(
  searchQuery: String,
  searchResults: List<IsoLanguage>,
  selectedCodes: Set<String>,
  onSelect: (IsoLanguage) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = modifier,
  ) {
    if (searchResults.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
          stringResource(Res.string.surveyeditor_language_no_matches, searchQuery.trim()),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    } else {
      LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(searchResults, key = { it.id }) { lang ->
          val isAlreadySelected = selectedCodes.any {
            it.equals(lang.code, ignoreCase = true) || it.equals(lang.id, ignoreCase = true)
          }
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable(enabled = !isAlreadySelected) { onSelect(lang) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = lang.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
              )
            }
            if (isAlreadySelected) {
              TonalBadge(
                text = stringResource(Res.string.surveyeditor_language_added),
                tone = BadgeTone.PRIMARY,
              )
            } else {
              OutlinedButton(onClick = { onSelect(lang) }, shape = RoundedCornerShape(6.dp)) {
                Text(stringResource(Res.string.surveyeditor_select))
              }
            }
          }
          HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = SurfaceAlphas.SOFT)
          )
        }
      }
    }
  }
}

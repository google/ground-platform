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
package org.openforis.collectone.v2.web.ui.organization.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.library.CodeListItem
import org.openforis.collectone.v2.app.domain.model.library.ConceptAggregation
import org.openforis.collectone.v2.app.domain.model.library.ConceptDataType
import org.openforis.collectone.v2.app.domain.model.library.ImpactPillar
import org.openforis.collectone.v2.app.domain.model.library.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.library.LibraryIds
import org.openforis.collectone.v2.app.domain.model.library.LibraryStatus
import org.openforis.collectone.v2.app.domain.model.library.LocalizedText
import org.openforis.collectone.v2.app.domain.model.library.PrivacyClass
import org.openforis.collectone.v2.app.ui.text.descriptionRes
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_cancel
import org.openforis.collectone.v2.web.resources.org_close
import org.openforis.collectone.v2.web.resources.org_concept_add
import org.openforis.collectone.v2.web.resources.org_concept_add_value
import org.openforis.collectone.v2.web.resources.org_concept_aggregation
import org.openforis.collectone.v2.web.resources.org_concept_data_type
import org.openforis.collectone.v2.web.resources.org_concept_edit_title
import org.openforis.collectone.v2.web.resources.org_concept_goals
import org.openforis.collectone.v2.web.resources.org_concept_goals_help
import org.openforis.collectone.v2.web.resources.org_concept_id
import org.openforis.collectone.v2.web.resources.org_concept_id_version
import org.openforis.collectone.v2.web.resources.org_concept_label_help
import org.openforis.collectone.v2.web.resources.org_concept_list_values
import org.openforis.collectone.v2.web.resources.org_concept_name
import org.openforis.collectone.v2.web.resources.org_concept_pillar
import org.openforis.collectone.v2.web.resources.org_concept_privacy
import org.openforis.collectone.v2.web.resources.org_concept_references
import org.openforis.collectone.v2.web.resources.org_concept_remove_value
import org.openforis.collectone.v2.web.resources.org_concept_status
import org.openforis.collectone.v2.web.resources.org_concept_suggested_goals
import org.openforis.collectone.v2.web.resources.org_concept_translations
import org.openforis.collectone.v2.web.resources.org_concept_unit_help
import org.openforis.collectone.v2.web.resources.org_concept_unit_label
import org.openforis.collectone.v2.web.resources.org_concept_value
import org.openforis.collectone.v2.web.resources.org_concept_vocabulary
import org.openforis.collectone.v2.web.resources.org_field_description_english
import org.openforis.collectone.v2.web.resources.org_field_label_english
import org.openforis.collectone.v2.web.resources.org_none
import org.openforis.collectone.v2.web.resources.org_save
import org.openforis.collectone.v2.web.ui.common.DropdownSelector
import org.openforis.collectone.v2.web.ui.organization.OrganizationLibraryUiState
import org.openforis.collectone.v2.web.ui.organization.asString
import org.openforis.collectone.v2.web.ui.text.OrganizationMessage

/** Editable code-list value in [ConceptDialog]; [isExisting] values can't be removed or recoded. */
private data class CodeListDraft(
  val code: String,
  val label: String,
  val isExisting: Boolean,
  val original: CodeListItem? = null,
)

/**
 * Creates or edits a concept: name, English label and description, data type, unit, list values,
 * aggregation, privacy, goals, pillar, and status. Other languages are kept as they are. Read-only
 * when the row isn't editable.
 */
@Composable
internal fun ConceptDialog(
  library: OrganizationLibraryUiState,
  original: LibraryConcept?,
  onSave: (concept: LibraryConcept, isNew: Boolean) -> OrganizationMessage?,
  onDismiss: () -> Unit,
) {
  val isNew = original == null
  val readOnly =
    !library.canEdit || (original != null && original.isGlobal != library.isGlobalLibrary)
  var label by remember {
    mutableStateOf(original?.label?.get(LocalizedText.DEFAULT_LANGUAGE).orEmpty())
  }
  var name by remember { mutableStateOf("") }
  var nameEdited by remember { mutableStateOf(false) }
  var vocabulary by remember { mutableStateOf("core") }
  var description by remember {
    mutableStateOf(original?.description?.get(LocalizedText.DEFAULT_LANGUAGE).orEmpty())
  }
  var dataType by remember { mutableStateOf(original?.dataType ?: ConceptDataType.TEXT) }
  var unit by remember { mutableStateOf(original?.unit.orEmpty()) }
  var aggregation by remember { mutableStateOf(original?.aggregation ?: ConceptAggregation.NONE) }
  var privacy by remember { mutableStateOf(original?.privacyClass ?: PrivacyClass.ORG_ONLY) }
  var pillar by remember { mutableStateOf(original?.pillar) }
  val none = stringResource(Res.string.org_none)
  var goals by remember { mutableStateOf(original?.goals.orEmpty().joinToString(", ")) }
  var status by remember { mutableStateOf(original?.status ?: LibraryStatus.DRAFT) }
  val codes = remember {
    mutableStateListOf<CodeListDraft>().apply {
      original?.codeList?.forEach {
        add(CodeListDraft(it.code, it.label.get(LocalizedText.DEFAULT_LANGUAGE), true, it))
      }
    }
  }
  var error by remember { mutableStateOf<OrganizationMessage?>(null) }
  val effectiveName = if (nameEdited) name else library.suggestedName(label)

  fun build(): LibraryConcept {
    val base =
      original
        ?: LibraryConcept(
          id = library.newConceptId(effectiveName, vocabulary),
          organizationId = library.organizationId,
          label = LocalizedText(),
          dataType = dataType,
        )
    return base.copy(
      label = base.label.with(LocalizedText.DEFAULT_LANGUAGE, label.trim()),
      description = base.description.with(LocalizedText.DEFAULT_LANGUAGE, description.trim()),
      dataType = dataType,
      unit = unit.trim(),
      codeList =
        if (!dataType.hasCodeList) {
          emptyList()
        } else {
          codes.map { draft ->
            val previous = draft.original
            CodeListItem(
              code = draft.code.trim(),
              label =
                (previous?.label ?: LocalizedText()).with(
                  LocalizedText.DEFAULT_LANGUAGE,
                  draft.label.trim(),
                ),
              externalIds = previous?.externalIds.orEmpty(),
            )
          }
        },
      aggregation = aggregation,
      privacyClass = privacy,
      goals = goals.split(',').map { it.trim() }.filter { it.isNotEmpty() },
      pillar = pillar,
      status = status,
    )
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        when {
          isNew -> stringResource(Res.string.org_concept_add)
          readOnly -> original.label.text
          else -> stringResource(Res.string.org_concept_edit_title)
        }
      )
    },
    text = {
      Column(
        modifier = Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedTextField(
          value = label,
          onValueChange = {
            label = it
            error = null
          },
          label = { Text(stringResource(Res.string.org_field_label_english)) },
          supportingText = { Text(stringResource(Res.string.org_concept_label_help)) },
          singleLine = true,
          readOnly = readOnly,
          modifier = Modifier.fillMaxWidth(),
        )
        if (isNew) {
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (library.isGlobalLibrary) {
              OutlinedTextField(
                value = vocabulary,
                onValueChange = {
                  vocabulary = it
                  error = null
                },
                label = { Text(stringResource(Res.string.org_concept_vocabulary)) },
                singleLine = true,
                modifier = Modifier.width(140.dp),
              )
            }
            OutlinedTextField(
              value = effectiveName,
              onValueChange = {
                name = it
                nameEdited = true
                error = null
              },
              label = { Text(stringResource(Res.string.org_concept_name)) },
              supportingText = {
                val rawId = library.newConceptId(effectiveName, vocabulary)
                val cleanId = if (rawId.startsWith("org.")) LibraryIds.nameOf(rawId) else rawId
                Text(stringResource(Res.string.org_concept_id, cleanId))
              },
              singleLine = true,
              textStyle =
                MaterialTheme.typography.bodyMedium.copy(fontFamily = appMonospaceFontFamily()),
              modifier = Modifier.weight(1f),
            )
          }
        } else {
          val cleanId =
            if (original.id.startsWith("org.")) LibraryIds.nameOf(original.id) else original.id
          MonospaceId(stringResource(Res.string.org_concept_id_version, cleanId, original.version))
          if (original.label.values.size > 1) {
            Text(
              stringResource(
                Res.string.org_concept_translations,
                original.label.values.entries
                  .filter { it.key != LocalizedText.DEFAULT_LANGUAGE }
                  .joinToString { "${it.key} ${it.value}" },
              ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text(stringResource(Res.string.org_field_description_english)) },
          minLines = 2,
          readOnly = readOnly,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Box(modifier = Modifier.weight(1f)) {
            DropdownSelectorOrText(
              label = stringResource(Res.string.org_concept_data_type),
              selectedText = stringResource(dataType.labelRes),
              options = ConceptDataType.entries,
              optionText = { stringResource(it.labelRes) },
              readOnly = readOnly,
              onSelect = {
                dataType = it
                error = null
              },
            )
          }
          OutlinedTextField(
            value = unit,
            onValueChange = { unit = it },
            label = { Text(stringResource(Res.string.org_concept_unit_label)) },
            placeholder = { Text("kg") },
            supportingText = { Text(stringResource(Res.string.org_concept_unit_help)) },
            singleLine = true,
            readOnly = readOnly,
            modifier = Modifier.width(150.dp),
          )
        }
        if (dataType.hasCodeList) {
          Text(
            stringResource(Res.string.org_concept_list_values),
            style = MaterialTheme.typography.titleSmall,
          )
          codes.forEachIndexed { index, draft ->
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedTextField(
                value = draft.code,
                onValueChange = {
                  codes[index] = draft.copy(code = it)
                  error = null
                },
                label = { Text(stringResource(Res.string.org_concept_value)) },
                singleLine = true,
                readOnly = readOnly || draft.isExisting,
                textStyle =
                  MaterialTheme.typography.bodyMedium.copy(fontFamily = appMonospaceFontFamily()),
                modifier = Modifier.width(160.dp),
              )
              OutlinedTextField(
                value = draft.label,
                onValueChange = {
                  codes[index] = draft.copy(label = it)
                  error = null
                },
                label = { Text(stringResource(Res.string.org_field_label_english)) },
                singleLine = true,
                readOnly = readOnly,
                modifier = Modifier.weight(1f),
              )
              if (!readOnly && !draft.isExisting) {
                IconButton(onClick = { codes.removeAt(index) }) {
                  Icon(
                    Icons.Outlined.Close,
                    contentDescription = stringResource(Res.string.org_concept_remove_value),
                  )
                }
              }
            }
          }
          if (!readOnly) {
            TextButton(onClick = { codes.add(CodeListDraft("", "", isExisting = false)) }) {
              Icon(Icons.Outlined.Add, contentDescription = null)
              Spacer(Modifier.width(6.dp))
              Text(stringResource(Res.string.org_concept_add_value))
            }
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Box(modifier = Modifier.weight(1f)) {
            DropdownSelectorOrText(
              label = stringResource(Res.string.org_concept_aggregation),
              selectedText = stringResource(aggregation.labelRes),
              options = ConceptAggregation.entries,
              optionText = { stringResource(it.labelRes) },
              readOnly = readOnly,
              onSelect = { aggregation = it },
            )
          }
          Box(modifier = Modifier.weight(1f)) {
            DropdownSelectorOrText(
              label = stringResource(Res.string.org_concept_privacy),
              selectedText = stringResource(privacy.labelRes),
              options = PrivacyClass.entries,
              optionText = { stringResource(it.labelRes) },
              readOnly = readOnly,
              onSelect = { privacy = it },
            )
          }
        }
        Text(
          "${stringResource(aggregation.descriptionRes)} ${stringResource(privacy.descriptionRes)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(
            value = goals,
            onValueChange = { goals = it },
            label = {
              Text(
                if (library.isGlobalLibrary) stringResource(Res.string.org_concept_goals)
                else stringResource(Res.string.org_concept_suggested_goals)
              )
            },
            supportingText = { Text(stringResource(Res.string.org_concept_goals_help)) },
            singleLine = true,
            readOnly = readOnly,
            modifier = Modifier.weight(1f),
          )
          Box(modifier = Modifier.width(170.dp)) {
            DropdownSelectorOrText(
              label = stringResource(Res.string.org_concept_pillar),
              selectedText = pillar?.labelRes?.let { stringResource(it) } ?: none,
              options = listOf<ImpactPillar?>(null) + ImpactPillar.entries,
              optionText = { option -> option?.labelRes?.let { stringResource(it) } ?: none },
              readOnly = readOnly,
              onSelect = { pillar = it },
            )
          }
        }
        Box(modifier = Modifier.widthIn(max = 220.dp)) {
          DropdownSelectorOrText(
            label = stringResource(Res.string.org_concept_status),
            selectedText = stringResource(status.labelRes),
            options = LibraryStatus.entries,
            optionText = { stringResource(it.labelRes) },
            readOnly = readOnly,
            onSelect = { status = it },
          )
        }
        if (original?.references?.isNotEmpty() == true) {
          Text(
            stringResource(Res.string.org_concept_references, original.references.joinToString()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        error?.let {
          Text(
            it.asString(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      if (!readOnly) {
        Button(
          onClick = { error = onSave(build(), isNew) },
          enabled = label.isNotBlank() && (!isNew || effectiveName.isNotBlank()),
        ) {
          Text(
            if (isNew) stringResource(Res.string.org_concept_add)
            else stringResource(Res.string.org_save)
          )
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(
          if (readOnly) stringResource(Res.string.org_close)
          else stringResource(Res.string.org_cancel)
        )
      }
    },
  )
}

/** A [DropdownSelector], or a read-only text field showing [selectedText] when [readOnly]. */
@Composable
private fun <T> DropdownSelectorOrText(
  label: String,
  selectedText: String,
  options: List<T>,
  optionText: @Composable (T) -> String,
  readOnly: Boolean,
  onSelect: (T) -> Unit,
) {
  if (readOnly) {
    OutlinedTextField(
      value = selectedText,
      onValueChange = {},
      label = { Text(label) },
      readOnly = true,
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
  } else {
    DropdownSelector(
      label = label,
      selectedText = selectedText,
      options = options,
      optionText = optionText,
      onSelect = onSelect,
    )
  }
}

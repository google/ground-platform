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
package org.openforis.collectone.web.ui.organization.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.library.LibraryConcept
import org.openforis.collectone.app.domain.model.library.LibraryStatus
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_clear_search
import org.openforis.collectone.web.resources.org_concept_add
import org.openforis.collectone.web.resources.org_concept_delete_error_title
import org.openforis.collectone.web.resources.org_concept_search_count
import org.openforis.collectone.web.resources.org_concept_search_label
import org.openforis.collectone.web.resources.org_concept_search_placeholder
import org.openforis.collectone.web.resources.org_concept_unit
import org.openforis.collectone.web.resources.org_concept_values
import org.openforis.collectone.web.resources.org_concept_values_truncated
import org.openforis.collectone.web.resources.org_concept_version_short
import org.openforis.collectone.web.resources.org_concepts_empty
import org.openforis.collectone.web.resources.org_concepts_global_body
import org.openforis.collectone.web.resources.org_concepts_global_empty
import org.openforis.collectone.web.resources.org_concepts_global_shared_body
import org.openforis.collectone.web.resources.org_concepts_global_title
import org.openforis.collectone.web.resources.org_concepts_no_matches
import org.openforis.collectone.web.resources.org_concepts_org_body
import org.openforis.collectone.web.resources.org_concepts_org_title
import org.openforis.collectone.web.resources.org_delete_item
import org.openforis.collectone.web.resources.org_edit_item
import org.openforis.collectone.web.resources.org_ok
import org.openforis.collectone.web.ui.organization.DetailsCard
import org.openforis.collectone.web.ui.organization.LibraryEntryRow
import org.openforis.collectone.web.ui.organization.OrganizationLibraryActions
import org.openforis.collectone.web.ui.organization.OrganizationLibraryUiState
import org.openforis.collectone.web.ui.organization.OrganizationPaneMaxWidth
import org.openforis.collectone.web.ui.organization.asString
import org.openforis.collectone.web.ui.text.OrganizationMessage

/** Searchable list of concepts: the organization's own, then global ones. */
@Composable
internal fun DictionaryPane(
  library: OrganizationLibraryUiState,
  actions: OrganizationLibraryActions,
  organization: Organization,
  isLoading: Boolean = false,
) {
  var editing by remember(organization.id) { mutableStateOf<LibraryConcept?>(null) }
  var creating by remember(organization.id) { mutableStateOf(false) }
  var deleteError by remember(organization.id) { mutableStateOf<OrganizationMessage?>(null) }

  DictionaryDialogs(
    library = library,
    actions = actions,
    creating = creating,
    editing = editing,
    deleteError = deleteError,
    onDismissConceptDialog = {
      creating = false
      editing = null
    },
    onDismissDeleteError = { deleteError = null },
  )

  Column(
    modifier = Modifier.widthIn(max = OrganizationPaneMaxWidth),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    DictionarySearchField(library = library, onQueryChange = actions::setDictionaryQuery)

    val ownTitle =
      if (library.isGlobalLibrary) stringResource(Res.string.org_concepts_global_title)
      else stringResource(Res.string.org_concepts_org_title, organization.name)
    DetailsCard(ownTitle) {
      Text(
        if (library.isGlobalLibrary) {
          stringResource(Res.string.org_concepts_global_body)
        } else {
          stringResource(Res.string.org_concepts_org_body, organization.id)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      ConceptRows(
        rows = library.organizationConcepts,
        emptyText =
          when {
            library.dictionaryQuery.isNotBlank() ->
              stringResource(Res.string.org_concepts_no_matches)
            library.isGlobalLibrary -> stringResource(Res.string.org_concepts_global_empty)
            else -> stringResource(Res.string.org_concepts_empty)
          },
        onEdit = { editing = it },
        onDelete = { concept -> deleteError = actions.deleteConcept(organization.id, concept.id) },
        isLoading = isLoading,
      )
      if (library.canEdit) {
        OutlinedButton(onClick = { creating = true }) {
          Icon(Icons.Outlined.Add, contentDescription = null)
          Spacer(Modifier.width(6.dp))
          Text(stringResource(Res.string.org_concept_add))
        }
      }
    }

    if (!library.isGlobalLibrary) {
      DetailsCard(stringResource(Res.string.org_concepts_global_title)) {
        Text(
          stringResource(Res.string.org_concepts_global_shared_body),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ConceptRows(
          rows = library.globalConcepts,
          emptyText =
            if (library.dictionaryQuery.isNotBlank())
              stringResource(Res.string.org_concepts_no_matches)
            else stringResource(Res.string.org_concepts_global_empty),
          onEdit = { editing = it },
          onDelete = {},
          isLoading = isLoading,
        )
      }
    }
  }
}

@Composable
private fun DictionaryDialogs(
  library: OrganizationLibraryUiState,
  actions: OrganizationLibraryActions,
  creating: Boolean,
  editing: LibraryConcept?,
  deleteError: OrganizationMessage?,
  onDismissConceptDialog: () -> Unit,
  onDismissDeleteError: () -> Unit,
) {
  if (creating || editing != null) {
    ConceptDialog(
      library = library,
      original = editing,
      onSave = { concept, isNew ->
        actions.saveConcept(concept, isNew).also { error ->
          if (error == null) onDismissConceptDialog()
        }
      },
      onDismiss = onDismissConceptDialog,
    )
  }
  deleteError?.let { message ->
    AlertDialog(
      onDismissRequest = onDismissDeleteError,
      title = { Text(stringResource(Res.string.org_concept_delete_error_title)) },
      text = { Text(message.asString()) },
      confirmButton = {
        TextButton(onClick = onDismissDeleteError) { Text(stringResource(Res.string.org_ok)) }
      },
    )
  }
}

@Composable
private fun DictionarySearchField(
  library: OrganizationLibraryUiState,
  onQueryChange: (String) -> Unit,
) {
  OutlinedTextField(
    value = library.dictionaryQuery,
    onValueChange = onQueryChange,
    label = { Text(stringResource(Res.string.org_concept_search_label)) },
    placeholder = { Text(stringResource(Res.string.org_concept_search_placeholder)) },
    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
    trailingIcon =
      if (library.dictionaryQuery.isNotEmpty()) {
        {
          IconButton(onClick = { onQueryChange("") }) {
            Icon(
              Icons.Outlined.Close,
              contentDescription = stringResource(Res.string.org_clear_search),
            )
          }
        }
      } else {
        null
      },
    supportingText = {
      Text(
        pluralStringResource(
          Res.plurals.org_concept_search_count,
          library.totalConceptCount,
          library.concepts.size,
          library.totalConceptCount,
        )
      )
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
private fun ConceptRows(
  rows: List<LibraryEntryRow<LibraryConcept>>,
  emptyText: String,
  onEdit: (LibraryConcept) -> Unit,
  onDelete: (LibraryConcept) -> Unit,
  isLoading: Boolean = false,
) {
  if (rows.isEmpty()) {
    if (isLoading) {
      Box(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator()
      }
      return
    }
    Text(
      emptyText,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    rows.forEach { row ->
      key(row.entry.id) {
        ConceptRow(row, onEdit = { onEdit(row.entry) }, onDelete = { onDelete(row.entry) })
      }
    }
  }
}

@Composable
private fun ConceptRow(
  row: LibraryEntryRow<LibraryConcept>,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  val concept = row.entry
  LibraryEntryCard {
    Row(verticalAlignment = Alignment.Top) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        EntryTitleRow(
          title = concept.label.text,
          badges =
            listOfNotNull(
              stringResource(concept.dataType.labelRes),
              stringResource(concept.status.labelRes).takeIf {
                concept.status != LibraryStatus.STABLE
              },
            ),
        )
        if (!concept.description.isBlank) {
          Text(concept.description.text, style = MaterialTheme.typography.bodySmall)
        }
        Text(
          conceptSummary(concept),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (row.canEdit) {
        IconButton(onClick = onEdit) {
          Icon(
            Icons.Outlined.Edit,
            contentDescription = stringResource(Res.string.org_edit_item, concept.label.text),
          )
        }
        if (concept.status == LibraryStatus.DRAFT) {
          IconButton(onClick = onDelete) {
            Icon(
              Icons.Outlined.Delete,
              contentDescription = stringResource(Res.string.org_delete_item, concept.label.text),
            )
          }
        }
      }
    }
  }
}

/** One line of a concept's unit, list values, aggregation, privacy, and languages. */
@Composable
private fun conceptSummary(concept: LibraryConcept): String =
  listOfNotNull(
      concept.unit
        .takeIf { it.isNotBlank() }
        ?.let { stringResource(Res.string.org_concept_unit, it) },
      concept.codeList
        .takeIf { it.isNotEmpty() }
        ?.let { items ->
          val shown = items.take(4).joinToString { it.label.text }
          pluralStringResource(
            if (items.size > 4) Res.plurals.org_concept_values_truncated
            else Res.plurals.org_concept_values,
            items.size,
            items.size,
            shown,
          )
        },
      stringResource(concept.aggregation.labelRes),
      stringResource(concept.privacyClass.labelRes),
      concept.pillar?.labelRes?.let { stringResource(it) },
      concept.label.values.keys.sorted().joinToString(" ").uppercase(),
      stringResource(Res.string.org_concept_version_short, concept.version),
    )
    .joinToString(" · ")

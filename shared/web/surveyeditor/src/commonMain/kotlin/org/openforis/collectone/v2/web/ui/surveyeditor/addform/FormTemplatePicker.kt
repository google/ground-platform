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
package org.openforis.collectone.v2.web.ui.surveyeditor.addform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.v2.app.domain.model.library.FormTemplate
import org.openforis.collectone.v2.app.ui.text.pluralRes
import org.openforis.collectone.v2.core.forms.ui.BadgeTone
import org.openforis.collectone.v2.core.forms.ui.TonalBadge
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_add_form_adds_to_new_data_table
import org.openforis.collectone.v2.web.resources.surveyeditor_add_form_adds_to_new_map_layer
import org.openforis.collectone.v2.web.resources.surveyeditor_add_form_questions_count
import org.openforis.collectone.v2.web.resources.surveyeditor_add_form_template_global
import org.openforis.collectone.v2.web.resources.surveyeditor_add_form_template_linked
import org.openforis.collectone.v2.web.resources.surveyeditor_add_form_template_note
import org.openforis.collectone.v2.web.resources.surveyeditor_add_form_template_organization
import org.openforis.collectone.v2.web.resources.surveyeditor_add_form_template_title
import org.openforis.collectone.v2.web.resources.surveyeditor_back
import org.openforis.collectone.v2.web.ui.formeditor.FormLibraryContext
import org.openforis.collectone.v2.web.ui.surveyeditor.area.text

/**
 * The templates of [FormLibraryContext.library] a survey can pick, or with [kind] only those whose
 * Form feeds a [kind] dataset (a Map layer when it captures a geometry, else a Data table).
 */
internal fun FormLibraryContext.templatesFeeding(kind: DatasetKind?): List<FormTemplate> =
  library.pickableFormTemplates.filter {
    kind == null || FormDatasetLinks.datasetKindFor(it.form) == kind
  }

/** Where submissions of a Form copied from [template] go: "Adds to a new map layer · Polygons". */
@Composable
private fun templateDatasetSummary(template: FormTemplate): String =
  when (FormDatasetLinks.datasetKindFor(template.form)) {
    DatasetKind.MAP_LAYER ->
      stringResource(Res.string.surveyeditor_add_form_adds_to_new_map_layer) +
        " · " +
        stringResource(FormDatasetLinks.geometryTypeFor(template.form).pluralRes)
    DatasetKind.DATA_TABLE ->
      stringResource(Res.string.surveyeditor_add_form_adds_to_new_data_table)
  }

/**
 * Lists the templates of the survey's resolved library (the organization's first, then global ones
 * it hasn't hidden), each with its source, how many of its questions link to standard fields, and
 * the dataset its submissions add to. With [kind], only templates whose Form feeds that kind of
 * dataset are listed (see [templatesFeeding]).
 */
@Composable
internal fun TemplatePickerDialog(
  library: FormLibraryContext,
  onPick: (templateId: String) -> Unit,
  onBack: () -> Unit,
  kind: DatasetKind? = null,
) {
  val templates = library.templatesFeeding(kind)
  val organizationLabel =
    library.organizationName
      ?: stringResource(Res.string.surveyeditor_add_form_template_organization)
  val globalLabel = stringResource(Res.string.surveyeditor_add_form_template_global)
  AlertDialog(
    onDismissRequest = onBack,
    title = { Text(stringResource(Res.string.surveyeditor_add_form_template_title)) },
    text = {
      Column(
        modifier =
          Modifier.widthIn(max = 560.dp)
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          stringResource(Res.string.surveyeditor_add_form_template_note),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        templates.forEach { template ->
          TemplatePickerCard(
            template = template,
            library = library,
            organizationLabel = organizationLabel,
            globalLabel = globalLabel,
            onClick = { onPick(template.id) },
          )
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onBack) { Text(stringResource(Res.string.surveyeditor_back)) }
    },
  )
}

@Composable
private fun TemplatePickerCard(
  template: FormTemplate,
  library: FormLibraryContext,
  organizationLabel: String,
  globalLabel: String,
  onClick: () -> Unit,
) {
  val questions = template.form.questions.size
  val linked = template.linkedQuestionCount
  val isOrg = library.library.isOrganizationEntry(template.id)
  val questionsText =
    pluralStringResource(Res.plurals.surveyeditor_add_form_questions_count, questions, questions)
  val countLabel =
    if (linked > 0) {
      pluralStringResource(
        Res.plurals.surveyeditor_add_form_template_linked,
        linked,
        questionsText,
        linked,
      )
    } else {
      questionsText
    }
  OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          template.title.get(library.language),
          style = MaterialTheme.typography.titleSmall,
          modifier = Modifier.weight(1f, fill = false),
        )
        TonalBadge(
          text = if (isOrg) organizationLabel else globalLabel,
          tone = if (isOrg) BadgeTone.TERTIARY else BadgeTone.NEUTRAL,
        )
      }
      template.description
        .get(library.language)
        .takeIf { it.isNotBlank() }
        ?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (linked > 0) {
          Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(14.dp))
        }
        Text(
          "$countLabel • ${templateDatasetSummary(template)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

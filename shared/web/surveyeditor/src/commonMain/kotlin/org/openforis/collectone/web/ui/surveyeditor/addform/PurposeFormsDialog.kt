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
package org.openforis.collectone.web.ui.surveyeditor.addform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_add_form_purpose_add
import org.openforis.collectone.web.resources.surveyeditor_add_form_purpose_note
import org.openforis.collectone.web.resources.surveyeditor_add_form_purpose_title
import org.openforis.collectone.web.resources.surveyeditor_back
import org.openforis.collectone.web.resources.wizard_starter_template_title
import org.openforis.collectone.web.ui.common.purpose.ProgramPickerSection
import org.openforis.collectone.web.ui.common.purpose.PurposePackGrid
import org.openforis.collectone.web.ui.common.purpose.StarterTemplatePicker
import org.openforis.collectone.web.ui.formeditor.FormLibraryContext

/**
 * Picks a purpose, one of its starting templates, and the programs to tag (preset by the template),
 * then adds the template's Forms. Unlike the survey creation wizard, this can add a purpose to a
 * survey that already has others.
 */
@Composable
internal fun PurposeFormsDialog(
  library: FormLibraryContext,
  onAdd: (packId: String, starterTemplateId: String, programIds: List<String>) -> Unit,
  onBack: () -> Unit,
) {
  val packs =
    remember(library.library, library.language) {
      library.library.pickablePurposePacks.sortedBy { it.title.get(library.language).lowercase() }
    }
  var packId by remember { mutableStateOf<String?>(null) }
  var starterTemplateId by remember { mutableStateOf("") }
  var programIds by remember { mutableStateOf(emptyList<String>()) }
  val pack = packs.firstOrNull { it.id == packId }
  val starter = pack?.starterTemplate(starterTemplateId)
  val canAdd =
    starter != null && starter.formTemplateIds.any { library.library.formTemplate(it) != null }

  AlertDialog(
    onDismissRequest = onBack,
    properties = DialogProperties(usePlatformDefaultWidth = false),
    modifier = Modifier.widthIn(max = 820.dp).padding(24.dp),
    title = { Text(stringResource(Res.string.surveyeditor_add_form_purpose_title)) },
    text = {
      Column(
        modifier = Modifier.heightIn(max = 620.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          stringResource(Res.string.surveyeditor_add_form_purpose_note),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PurposePackGrid(
          packs = packs,
          library = library.library,
          organizationName = library.organizationName,
          language = library.language,
          selectedIds = listOfNotNull(packId),
          onToggle = { id ->
            if (id == packId) {
              packId = null
              programIds = emptyList()
            } else {
              val chosen = packs.first { it.id == id }
              packId = id
              starterTemplateId = chosen.defaultStarterTemplate.id
              programIds = chosen.defaultStarterTemplate.programIds
            }
          },
          showOtherCard = false,
          showValidationBanner = false,
        )
        if (pack != null) {
          PurposeStarterConfigSection(
            pack = pack,
            library = library,
            starterTemplateId = starterTemplateId,
            programIds = programIds,
            onSelectStarter = { id ->
              starterTemplateId = id
              programIds = pack.starterTemplate(id).programIds
            },
            onToggleProgram = { id ->
              programIds = if (id in programIds) programIds - id else programIds + id
            },
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = { pack?.let { onAdd(it.id, starterTemplateId, programIds) } },
        enabled = canAdd,
      ) {
        Text(stringResource(Res.string.surveyeditor_add_form_purpose_add))
      }
    },
    dismissButton = {
      TextButton(onClick = onBack) { Text(stringResource(Res.string.surveyeditor_back)) }
    },
  )
}

@Composable
private fun PurposeStarterConfigSection(
  pack: org.openforis.collectone.app.domain.model.library.PurposePack,
  library: FormLibraryContext,
  starterTemplateId: String,
  programIds: List<String>,
  onSelectStarter: (String) -> Unit,
  onToggleProgram: (String) -> Unit,
) {
  Text(
    stringResource(Res.string.wizard_starter_template_title),
    style = MaterialTheme.typography.titleSmall,
    fontWeight = FontWeight.SemiBold,
  )
  StarterTemplatePicker(
    pack = pack,
    library = library.library,
    language = library.language,
    selectedId = starterTemplateId,
    onSelect = onSelectStarter,
  )
  ProgramPickerSection(
    programIds = pack.programIds,
    selectedIds = programIds,
    onToggle = onToggleProgram,
  )
}

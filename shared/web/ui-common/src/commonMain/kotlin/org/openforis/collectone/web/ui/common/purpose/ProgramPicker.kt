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
package org.openforis.collectone.web.ui.common.purpose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.library.LibraryPrograms
import org.openforis.collectone.app.ui.common.FlatFilterChip
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_purpose_programs_supporting
import org.openforis.collectone.web.resources.wizard_purpose_programs_title

/**
 * Program chips ([LibraryPrograms]) offered by the selected purpose: tap to select or clear; hover
 * (or long-press) a chip for a description of the program. Shared by the survey creation wizard,
 * the Create survey dialog, and Survey details.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProgramPicker(
  programIds: List<String>,
  selectedIds: List<String>,
  onToggle: (programId: String) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  if (programIds.isEmpty()) return
  // Without this, each chip's minimum touch target pads it vertically, so wrapped rows end up
  // further apart than the chips of one row.
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
    FlowRow(
      modifier = modifier,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      programIds.forEach { id ->
        val selected = id in selectedIds
        val description = LibraryPrograms.description(id)
        val chip: @Composable () -> Unit = {
          FlatFilterChip(
            selected = selected,
            onClick = { onToggle(id) },
            enabled = enabled,
            label = LibraryPrograms.label(id),
            leadingIcon =
              if (selected) {
                {
                  Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                }
              } else {
                null
              },
          )
        }
        if (description.isEmpty()) {
          chip()
        } else {
          TooltipBox(
            positionProvider =
              TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = {
              PlainTooltip(modifier = Modifier.widthIn(max = 320.dp)) { Text(description) }
            },
            state = rememberTooltipState(),
          ) {
            chip()
          }
        }
      }
    }
  }
}

/**
 * "Reporting programs & frameworks" section: a title, a note that programs are for tracking only,
 * and the [ProgramPicker] chips. Shared by the survey creation wizard and Survey details.
 */
@Composable
fun ProgramPickerSection(
  programIds: List<String>,
  selectedIds: List<String>,
  onToggle: (programId: String) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  if (programIds.isEmpty()) return
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      stringResource(Res.string.wizard_purpose_programs_title),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
    )
    Text(
      stringResource(Res.string.wizard_purpose_programs_supporting),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ProgramPicker(
      programIds = programIds,
      selectedIds = selectedIds,
      onToggle = onToggle,
      enabled = enabled,
    )
  }
}

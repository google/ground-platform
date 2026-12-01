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
package org.openforis.collectone.v2.core.forms.ui.compact

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.openforis.collectone.v2.core.forms.ui.RepeatAddButton
import org.openforis.collectone.v2.core.forms.ui.RepeatEmptyState
import org.openforis.collectone.v2.core.forms.ui.RepeatEntryDeleteButton
import org.openforis.collectone.v2.core.forms.ui.RepeatEntryStatus
import org.openforis.collectone.v2.core.forms.ui.RepeatEntryStatusIcon
import org.openforis.collectone.v2.core.forms.ui.RepeatSectionHeader
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.repeatEntryStatusText

/**
 * The web runner's frame around a repeat group ([CompactFormBlock.RepeatSection]): a header with
 * the section label and entry count, then each entry as a tinted panel headed by its status, title
 * and Delete action and holding the entry's own question cards ([entryContent]), an empty state,
 * and an Add button. With [readOnly] (the Form designer's preview), entries can't be added or
 * deleted.
 */
@Composable
internal fun CompactRepeatSection(
  section: CompactFormBlock.RepeatSection,
  onAddEntry: () -> Unit,
  onRemoveEntry: (repeatIndex: Int) -> Unit,
  readOnly: Boolean,
  entryContent: @Composable (CompactRepeatEntry) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val group = section.hub?.repeatGroup
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = colors.surface,
    contentColor = colors.onSurface,
    border = BorderStroke(1.dp, colors.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      RepeatSectionHeader(
        label = section.label,
        entryCount = section.entries.size,
        targetCount = section.targetCount,
        compact = true,
      )
      if (section.entries.isEmpty()) {
        RepeatEmptyState(label = section.label, compact = true)
      }
      section.entries.forEach { entry ->
        CompactRepeatEntryPanel(
          entry = entry,
          canRemove = group?.canRemoveInstance == true && !readOnly,
          onRemove = { onRemoveEntry(entry.repeatIndex) },
          content = { entryContent(entry) },
        )
      }
      if (group?.canAddInstance == true) {
        RepeatAddButton(
          label = section.label,
          hasEntries = section.entries.isNotEmpty(),
          compact = true,
          enabled = !readOnly,
          onClick = onAddEntry,
        )
      }
    }
  }
}

@Composable
private fun CompactRepeatEntryPanel(
  entry: CompactRepeatEntry,
  canRemove: Boolean,
  onRemove: () -> Unit,
  content: @Composable () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val status = entry.status
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.small,
    color = colors.surfaceContainerLow,
    border =
      if (status == RepeatEntryStatus.NEEDS_ATTENTION) BorderStroke(1.dp, colors.error) else null,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        RepeatEntryStatusIcon(status = status, size = 18.dp)
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = entry.title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
          )
          Text(
            text = repeatEntryStatusText(status),
            style = MaterialTheme.typography.labelSmall,
            color =
              if (status == RepeatEntryStatus.NEEDS_ATTENTION) colors.error
              else colors.onSurfaceVariant,
          )
        }
        if (canRemove) {
          RepeatEntryDeleteButton(
            entryTitle = entry.title,
            answeredCount = entry.summary?.answeredCount ?: 0,
            onDelete = onRemove,
            buttonSize = 32.dp,
            iconSize = 18.dp,
          )
        }
      }
      content()
    }
  }
}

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
package org.openforis.collectone.v2.web.ui.formeditor.saveto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.ChoiceColors
import org.openforis.collectone.v2.app.domain.model.editor.EditorStatusBadge
import org.openforis.collectone.v2.app.domain.model.editor.StatusMarkerSymbol
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_marker_color
import org.openforis.collectone.v2.web.resources.formeditor_status_label
import org.openforis.collectone.v2.web.resources.formeditor_status_placeholder
import org.openforis.collectone.v2.web.resources.formeditor_symbol
import org.openforis.collectone.v2.web.ui.common.DropdownSelector
import org.openforis.collectone.v2.web.ui.formeditor.ColorDot
import org.openforis.collectone.v2.web.ui.formeditor.text

/** Edits a status outcome's color swatch, marker symbol, and status label. */
@Composable
internal fun StatusBadgeEditor(
  badge: EditorStatusBadge,
  colorDescription: String,
  onUpdate: ((EditorStatusBadge) -> EditorStatusBadge) -> Unit,
  enabled: Boolean = true,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    StatusColorButton(
      colorHex = badge.colorHex,
      contentDescription = colorDescription,
      onSelect = { hex -> onUpdate { it.copy(colorHex = hex) } },
      enabled = enabled,
    )
    DropdownSelector(
      label = stringResource(Res.string.formeditor_symbol),
      selectedText = "${badge.symbol.symbol} ${stringResource(badge.symbol.labelRes)}",
      options = StatusMarkerSymbol.entries,
      optionText = { "${it.symbol} ${stringResource(it.labelRes)}" },
      onSelect = { sym -> onUpdate { it.copy(symbol = sym) } },
      enabled = enabled,
      modifier = Modifier.weight(0.45f),
    )
    OutlinedTextField(
      value = badge.label,
      onValueChange = { text -> onUpdate { it.copy(label = text) } },
      enabled = enabled,
      label = { Text(stringResource(Res.string.formeditor_status_label)) },
      singleLine = true,
      modifier = Modifier.weight(0.55f),
    )
  }
}

/** Color swatch button for a status badge; opens [ChoiceColors.palette]. */
@Composable
private fun StatusColorButton(
  colorHex: String,
  contentDescription: String,
  onSelect: (String) -> Unit,
  enabled: Boolean = true,
) {
  var expanded by remember { mutableStateOf(false) }
  val colors = MaterialTheme.colorScheme
  Box {
    IconButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.size(36.dp)) {
      ColorDot(
        colorHex = colorHex,
        contentDescription = "$contentDescription: ${ChoiceColors.nameOf(colorHex) ?: colorHex}",
        size = 24.dp,
      )
    }
    DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
      Text(
        text = stringResource(Res.string.formeditor_marker_color),
        style = MaterialTheme.typography.labelMedium,
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
      )
      ChoiceColors.palette.chunked(5).forEach { row ->
        Row(
          modifier = Modifier.padding(horizontal = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          row.forEach { (name, hex) ->
            IconButton(
              onClick = {
                onSelect(hex)
                expanded = false
              },
              modifier = Modifier.size(36.dp),
            ) {
              ColorDot(
                colorHex = hex,
                contentDescription = name,
                isSelected = hex.equals(colorHex, ignoreCase = true),
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Live status pill preview matching `EntityStatusChip`: filled with [EditorStatusBadge.colorHex]
 * and showing `[symbol] [label]` in a contrasting foreground color.
 */
@Composable
fun StatusBadgeChip(badge: EditorStatusBadge, modifier: Modifier = Modifier) {
  val bg = ChoiceColors.argb(badge.colorHex)?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
  val fg = if (bg.luminance() > 0.6f) Color(0xFF181D18) else Color.White
  val placeholder = stringResource(Res.string.formeditor_status_placeholder)
  val text =
    listOf(badge.symbol.symbol, badge.label.trim().ifEmpty { placeholder }).joinToString(" ")
  Surface(
    shape = RoundedCornerShape(999.dp),
    color = bg,
    modifier = modifier,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      color = fg,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
    )
  }
}

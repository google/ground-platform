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
package org.openforis.collectone.app.ui.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.Switch
import org.openforis.collectone.core.forms.ui.controls.toggleable

/** One imagery layer that can be switched on or off in an [ImageryOptionList]. */
@Immutable
data class ImageryOption(
  /** Identifies the option in [ImageryOptionList]'s `onToggle`. */
  val key: String,
  val title: String,
  val supportingText: String,
  val isChecked: Boolean,
  val enabled: Boolean = true,
  /** Short label shown next to the title (e.g. who offers the imagery), or `null` for none. */
  val badge: String? = null,
  val badgeTone: BadgeTone = BadgeTone.NEUTRAL,
)

/**
 * Compact list of imagery layers: one outlined container holding a dense row per option (title,
 * supporting text, and a switch), separated by dividers, instead of a card per option. The whole
 * row toggles its option. Shared by the basemap selector of the mobile app and the web dashboard
 * ([LayersSelectorContent]) and the web console's create-survey wizard.
 */
@Composable
fun ImageryOptionList(
  options: List<ImageryOption>,
  onToggle: (key: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      options.forEachIndexed { index, option ->
        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ImageryOptionRow(option = option, onToggle = { onToggle(option.key) })
      }
    }
  }
}

private val ImageryOptionRowMinHeight = 48.dp

@Composable
private fun ImageryOptionRow(option: ImageryOption, onToggle: () -> Unit) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .toggleable(
          value = option.isChecked,
          enabled = option.enabled,
          role = Role.Switch,
          onValueChange = { onToggle() },
        )
        // A badge is taller than the title, so the padding is kept small for rows with one, and the
        // minimum height keeps rows without one a comfortable touch target.
        .heightIn(min = ImageryOptionRowMinHeight)
        .padding(horizontal = 12.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = option.title,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        option.badge?.let { TonalBadge(text = it, tone = option.badgeTone) }
      }
      Text(
        text = option.supportingText,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    // The row handles the click, so the switch has no touch target of its own to pad the row.
    Switch(checked = option.isChecked, onCheckedChange = null, enabled = option.enabled)
  }
}

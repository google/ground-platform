/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.core.forms.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.openforis.collectone.v2.core.forms.ui.controls.Surface

/** Semantic tonal color roles for M3 pill badges and status indicators. */
enum class BadgeTone {
  PRIMARY,
  SECONDARY,
  TERTIARY,
  WARNING,
  ERROR,
  NEUTRAL,
}

/** Reusable Material 3 tonal pill badge backed by `MaterialTheme.colorScheme` container roles. */
@Composable
fun TonalBadge(
  text: String,
  tone: BadgeTone = BadgeTone.PRIMARY,
  outlined: Boolean = false,
  monospace: Boolean = false,
  icon: ImageVector? = null,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val (containerColor, contentColor, borderColor) =
    when (tone) {
      BadgeTone.PRIMARY ->
        Triple(colors.primaryContainer, colors.onPrimaryContainer, colors.primary)
      BadgeTone.SECONDARY ->
        Triple(colors.secondaryContainer, colors.onSecondaryContainer, colors.secondary)
      BadgeTone.TERTIARY ->
        Triple(colors.tertiaryContainer, colors.onTertiaryContainer, colors.tertiary)
      BadgeTone.WARNING ->
        Triple(colors.tertiaryContainer, colors.onTertiaryContainer, colors.tertiary)
      BadgeTone.ERROR -> Triple(colors.errorContainer, colors.onErrorContainer, colors.error)
      BadgeTone.NEUTRAL ->
        Triple(colors.surfaceContainerHigh, colors.onSurfaceVariant, colors.outlineVariant)
    }
  Surface(
    modifier = Modifier.clip(CircleShape).then(modifier),
    shape = CircleShape,
    color = containerColor,
    contentColor = contentColor,
    border = if (outlined) BorderStroke(1.dp, borderColor) else null,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          modifier = Modifier.size(13.dp),
        )
      }
      Text(
        text = text,
        style =
          MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            fontFamily = if (monospace) appMonospaceFontFamily() else null,
          ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        softWrap = false,
      )
    }
  }
}

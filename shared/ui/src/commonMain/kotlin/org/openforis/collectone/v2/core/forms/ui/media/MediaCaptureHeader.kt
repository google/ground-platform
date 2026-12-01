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
package org.openforis.collectone.v2.core.forms.ui.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.media.MediaCaptureKind
import org.openforis.collectone.v2.core.forms.media.MediaCaptureSpec
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.resolve

@Composable
internal fun MediaCaptureHeader(spec: MediaCaptureSpec) {
  val colors = MaterialTheme.colorScheme
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      shape = CircleShape,
      color = colors.primaryContainer,
      contentColor = colors.onPrimaryContainer,
      modifier = Modifier.size(40.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = mediaKindIcon(spec.kind),
          contentDescription = null,
          tint = colors.onPrimaryContainer,
          modifier = Modifier.size(22.dp),
        )
      }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(mediaKindTitle(spec.kind)),
        style =
          MaterialTheme.typography.titleSmall.copy(
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
          ),
      )
      val constraintsText = describeMediaConstraints(spec).map { it.resolve() }.joinToString(" · ")
      if (constraintsText.isNotEmpty()) {
        Text(
          text = constraintsText,
          style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant),
        )
      }
    }
    if (spec.kind != MediaCaptureKind.FILE) MediaSourceBadge(spec.requireNewCapture)
  }
}

/** "Capture only" (locked) or "Capture or upload" badge, so collectors see the mode up front. */
@Composable
private fun MediaSourceBadge(captureOnly: Boolean) {
  val colors = MaterialTheme.colorScheme
  Surface(
    shape = MaterialTheme.shapes.small,
    color = if (captureOnly) colors.tertiaryContainer else colors.surfaceContainerHigh,
    contentColor = if (captureOnly) colors.onTertiaryContainer else colors.onSurfaceVariant,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (captureOnly) {
        Icon(
          imageVector = LockIcon,
          contentDescription = null,
          tint = colors.onTertiaryContainer,
          modifier = Modifier.size(12.dp),
        )
      }
      Text(
        text = stringResource(mediaSourceModeLabel(captureOnly)),
        style =
          MaterialTheme.typography.labelSmall.copy(
            color = if (captureOnly) colors.onTertiaryContainer else colors.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
          ),
        maxLines = 1,
      )
    }
  }
}

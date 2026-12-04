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
package org.openforis.collectone.app.ui.datacollection.entity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CollapseContent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_close_details
import org.openforis.collectone.app.resources.app_collapse_details
import org.openforis.collectone.core.forms.ui.SheetCircleIconButton
import org.openforis.collectone.core.forms.ui.controls.IconButton

/**
 * Header of an entity's details surface: layer marker (the entity's [layer] color and icon, or its
 * geometry icon when [layer] is `null`), label with an optional [statusAccessory] right after it,
 * status chip, optional [trailingActions], an optional collapse button, and an optional close
 * button (rendered only when [onClose] is non-null) at the end.
 * - [showStatus]: whether to show the [statusAccessory] after the label and the status chip under
 *   it. The web details card turns it off and shows a compact status chip in its `Data` tab body.
 * - [circularCloseButton]: renders the close button inside a subtle tonal circle
 *   ([SheetCircleIconButton]) with spacing suitable for mobile bottom sheets.
 */
@Composable
fun EntityDetailsHeader(
  entity: GeospatialEntityItem,
  onClose: (() -> Unit)?,
  modifier: Modifier = Modifier,
  onCollapse: (() -> Unit)? = null,
  showStatus: Boolean = true,
  showStatusChip: Boolean = showStatus,
  largeTitle: Boolean = false,
  circularCloseButton: Boolean = false,
  statusAccessory: (@Composable () -> Unit)? = null,
  trailingActions: @Composable () -> Unit = {},
  layer: MapLayerItem? = null,
) {
  // With the status under the label, everything lines up on the label's first line instead of on
  // the middle of the header: the marker, the status accessory, and the buttons at the end.
  val showChip = showStatus && showStatusChip && entity.hasWorkflowStatus
  val firstLineInset = if (showChip) FirstLineInset else 0.dp
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = if (showChip) Alignment.Top else Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (layer != null) {
      EntityLayerMarker(
        entity = entity,
        layer = layer,
        size = 24.dp,
        modifier = Modifier.padding(top = firstLineInset),
      )
    } else {
      EntityGeometryIcon(
        entity = entity,
        size = 22.dp,
        modifier = Modifier.padding(top = firstLineInset),
      )
    }
    Column(
      modifier = Modifier.weight(1f).padding(horizontal = 4.dp).padding(top = firstLineInset)
    ) {
      EntityDetailsTitle(
        title = entity.displayTitle,
        largeTitle = largeTitle,
        statusAccessory = if (showStatus) statusAccessory else null,
      )
      if (showChip) {
        Row(
          modifier = Modifier.padding(top = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          EntityStatusChip(entity = entity)
        }
      }
    }
    EntityDetailsHeaderTrailingActions(
      circularCloseButton = circularCloseButton,
      trailingActions = trailingActions,
      onCollapse = onCollapse,
      onClose = onClose,
    )
  }
}

@Composable
private fun EntityDetailsTitle(
  title: String,
  largeTitle: Boolean,
  statusAccessory: (@Composable () -> Unit)?,
) {
  val titleStyle =
    if (largeTitle) {
      val base = MaterialTheme.typography.titleLarge
      base.copy(fontSize = (base.fontSize.value - 2f).sp, fontWeight = FontWeight.Bold)
    } else {
      MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    }
  if (statusAccessory != null) {
    Text(
      text =
        buildAnnotatedString {
          append(title)
          append('\u00A0')
          appendInlineContent(STATUS_ACCESSORY_INLINE_ID, "\uFFFD")
        },
      inlineContent =
        mapOf(
          STATUS_ACCESSORY_INLINE_ID to
            InlineTextContent(
              Placeholder(
                width = 24.sp,
                height = 20.sp,
                placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
              )
            ) {
              Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                statusAccessory()
              }
            }
        ),
      style = titleStyle,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  } else {
    Text(
      text = title,
      style = titleStyle,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun EntityDetailsHeaderTrailingActions(
  circularCloseButton: Boolean,
  trailingActions: @Composable () -> Unit,
  onCollapse: (() -> Unit)?,
  onClose: (() -> Unit)?,
) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(if (circularCloseButton) 8.dp else 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    trailingActions()
    if (onCollapse != null) {
      IconButton(onClick = onCollapse, modifier = Modifier.size(32.dp)) {
        Icon(
          imageVector = Icons.Outlined.CollapseContent,
          contentDescription = stringResource(Res.string.app_collapse_details),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(22.dp),
        )
      }
    }
    if (onClose != null) {
      if (circularCloseButton) {
        SheetCircleIconButton(onClick = onClose) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(Res.string.app_close_details),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp),
          )
        }
      } else {
        IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(Res.string.app_close_details),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

/**
 * How far the label's first line sits below the top of the header, so its middle is level with the
 * middle of the 32 dp buttons at the end.
 */
private val FirstLineInset = 4.dp

private const val STATUS_ACCESSORY_INLINE_ID = "statusAccessory"

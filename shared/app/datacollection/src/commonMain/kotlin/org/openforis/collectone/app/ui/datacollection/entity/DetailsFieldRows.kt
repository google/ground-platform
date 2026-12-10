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

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.SyncStatus
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.ui.controls.clickable

/** Section heading inside an entity's details surface. */
@Composable
internal fun DetailsSectionHeading(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(top = 4.dp),
  )
}

/**
 * Label/value pair arranged vertically. [syncStatus] is the upload status of a value a form
 * submission wrote; while the value is not uploaded yet it shows as an icon next to the label.
 */
@Composable
internal fun DetailsFieldRow(
  label: String,
  syncStatus: SyncStatus? = null,
  content: @Composable () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      // Uploaded values need no mark; only the ones still on their way get one.
      if (syncStatus != null && syncStatus != SyncStatus.SYNCED) FieldSyncStatusIcon(syncStatus)
    }
    content()
  }
}

/**
 * A compact table of names and values inside an entity's details surface, outlined so it reads as
 * one block of reference data; its rows are [DetailsTableRow]s.
 */
@Composable
internal fun DetailsTable(content: @Composable () -> Unit) {
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
        .testTag(DETAILS_TABLE_TAG)
  ) {
    content()
  }
}

/** Test tag of the table of a map feature's static properties. */
internal const val DETAILS_TABLE_TAG = "details-table"

/**
 * A row of a [DetailsTable]: the property key [label] in monospace in its first column, and the
 * selectable value next to it.
 */
@Composable
internal fun DetailsTableRow(label: String, content: @Composable () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(DETAILS_TABLE_LABEL_WEIGHT),
    )
    Box(modifier = Modifier.weight(1f - DETAILS_TABLE_LABEL_WEIGHT)) {
      SelectionContainer { content() }
    }
  }
}

/** Share of a [DetailsTable]'s width its first column takes. */
private const val DETAILS_TABLE_LABEL_WEIGHT = 0.4f

/**
 * Small upload status icon of a single field whose value is not on the server yet: waiting to
 * upload, in a light shade that stays out of the way, or failed.
 */
@Composable
private fun FieldSyncStatusIcon(syncStatus: SyncStatus) {
  val (icon, tint) =
    when (syncStatus) {
      SyncStatus.UPLOADING -> Icons.Outlined.CloudUpload to MaterialTheme.colorScheme.outline
      SyncStatus.SYNCED -> Icons.Outlined.CloudDone to MaterialTheme.colorScheme.outline
      SyncStatus.FAILED -> Icons.Outlined.CloudOff to MaterialTheme.colorScheme.error
    }
  Icon(
    imageVector = icon,
    contentDescription = stringResource(syncStatus.labelRes),
    tint = tint,
    modifier = Modifier.size(14.dp).testTag(FIELD_SYNC_STATUS_ICON_TAG),
  )
}

/** Test tag of the upload status icon next to a property a form submission wrote. */
internal const val FIELD_SYNC_STATUS_ICON_TAG = "field-sync-status-icon"

@Composable
internal fun DetailsFieldRow(label: String, value: String, syncStatus: SyncStatus? = null) {
  DetailsFieldRow(label, syncStatus) {
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

/** Link to a related record, shown for property values that reference another record. */
@Composable
internal fun RelatedRecordLink(related: GeospatialEntityItem, onClick: () -> Unit) {
  Row(
    modifier = Modifier.clip(MaterialTheme.shapes.extraSmall).clickable(onClick = onClick),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    EntityGeometryIcon(entity = related, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
    Text(
      text = related.label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.primary,
      textDecoration = TextDecoration.Underline,
    )
    Icon(
      imageVector = Icons.Outlined.Link,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(16.dp),
    )
  }
}

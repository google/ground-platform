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
package org.openforis.collectone.mobile.ui.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.debug.LocalCell
import org.openforis.collectone.app.domain.model.debug.LocalTableContents
import org.openforis.collectone.app.domain.model.debug.LocalTableSummary
import org.openforis.collectone.core.forms.ui.controls.AssistChip
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.core.forms.ui.controls.clickable
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_back
import org.openforis.collectone.mobile.resources.mobile_debug_bytes_cell
import org.openforis.collectone.mobile.resources.mobile_debug_database_title
import org.openforis.collectone.mobile.resources.mobile_debug_message_cell
import org.openforis.collectone.mobile.resources.mobile_debug_no_database
import org.openforis.collectone.mobile.resources.mobile_debug_no_rows
import org.openforis.collectone.mobile.resources.mobile_debug_row_count
import org.openforis.collectone.mobile.resources.mobile_debug_rows_truncated
import org.openforis.collectone.mobile.ui.navigation.MobileRoute

/** Test tag of the stored message viewer of the local database inspector. */
internal const val STORED_MESSAGE_VIEW_TAG = "stored-message-view"

/** How SQL `NULL` is shown; SQL's own word, the same in every language. */
private const val NULL_TEXT = "NULL"

/**
 * The local database inspector of debug mode ([MobileRoute.LocalDatabase]), opened from the Uploads
 * screen: the tables of the device's local database, the rows of the table tapped (including the
 * mutation queue, `outbox_mutation`), and a color-coded viewer of the Protocol Buffer message of a
 * row. The top bar's Back arrow calls [onBack], which steps back one level and then leaves the
 * screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocalDatabaseScreen(
  uiState: LocalDatabaseUiState,
  actions: DebugActions,
  onBack: () -> Unit,
) {
  val table = uiState.table
  val message = uiState.message
  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Text(
            text =
              message?.typeName
                ?: table?.name
                ?: stringResource(Res.string.mobile_debug_database_title),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
              contentDescription = stringResource(Res.string.mobile_back),
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
          ),
      )
    }
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      when {
        message != null -> StoredMessageView(message)
        table != null -> TableRows(table, onOpenMessage = actions::openMessage)
        uiState.isLoading -> Unit
        uiState.tables.isEmpty() -> EmptyNotice(stringResource(Res.string.mobile_debug_no_database))
        else -> TableList(uiState.tables, onOpenTable = actions::openTable)
      }
      if (uiState.isLoading) {
        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
      }
    }
  }
}

@Composable
private fun EmptyNotice(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(16.dp),
  )
}

/** The tables of the database with their numbers of rows; tapping one opens its rows. */
@Composable
private fun TableList(tables: List<LocalTableSummary>, onOpenTable: (String) -> Unit) {
  LazyColumn(modifier = Modifier.fillMaxSize()) {
    items(tables, key = { it.name }) { table ->
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clickable(onClick = { onOpenTable(table.name) })
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = table.name,
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(Res.string.mobile_debug_row_count, table.rowCount.toString()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Icon(
          imageVector = Icons.Outlined.ChevronRight,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
  }
}

/** The rows of [table], one card each, with every column's name and value. */
@Composable
private fun TableRows(table: LocalTableContents, onOpenMessage: (LocalCell.Proto) -> Unit) {
  if (table.rows.isEmpty()) {
    EmptyNotice(stringResource(Res.string.mobile_debug_no_rows))
    return
  }
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (table.isTruncated) {
      item {
        Text(
          text =
            stringResource(
              Res.string.mobile_debug_rows_truncated,
              table.rows.size.toString(),
              table.rowCount.toString(),
            ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    itemsIndexed(table.rows) { _, row ->
      OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          row.forEachIndexed { index, cell ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = table.columns.getOrNull(index).orEmpty(),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              CellValue(cell, onOpenMessage)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CellValue(cell: LocalCell, onOpenMessage: (LocalCell.Proto) -> Unit) {
  val valueStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
  when (cell) {
    LocalCell.Null ->
      Text(
        text = NULL_TEXT,
        style = valueStyle.copy(fontStyle = FontStyle.Italic),
        color = MaterialTheme.colorScheme.outline,
      )
    is LocalCell.Text ->
      Text(
        text = cell.value,
        style = valueStyle,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 6,
        overflow = TextOverflow.Ellipsis,
      )
    is LocalCell.Bytes ->
      Text(
        text = stringResource(Res.string.mobile_debug_bytes_cell, cell.sizeBytes, cell.hexPreview),
        style = valueStyle,
        color = MaterialTheme.colorScheme.onSurface,
      )
    is LocalCell.Proto ->
      AssistChip(
        onClick = { onOpenMessage(cell) },
        label = {
          Text(
            text =
              stringResource(
                Res.string.mobile_debug_message_cell,
                cell.simpleTypeName,
                cell.sizeBytes,
              ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Outlined.DataObject,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        },
      )
  }
}

/**
 * Lightweight viewer of a stored message: its Protocol Buffer Text Format in a monospace font, one
 * line per item so large messages scroll smoothly, color-coded by what each piece is
 * ([textProtoTokens]).
 */
@Composable
private fun StoredMessageView(message: StoredMessageUiState) {
  val colors = textProtoColors()
  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag(STORED_MESSAGE_VIEW_TAG),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
  ) {
    items(message.lines) { line ->
      Text(
        text = remember(line, colors) { highlightTextProto(line, colors) },
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

/** The style of each kind of token, from the theme so the viewer follows light and dark mode. */
@Composable
private fun textProtoColors(): Map<TextProtoTokenKind, SpanStyle> {
  val scheme = MaterialTheme.colorScheme
  return remember(scheme) {
    mapOf(
      TextProtoTokenKind.FIELD_NAME to SpanStyle(color = scheme.primary),
      TextProtoTokenKind.STRING to SpanStyle(color = scheme.tertiary),
      TextProtoTokenKind.NUMBER to SpanStyle(color = scheme.secondary),
      TextProtoTokenKind.LITERAL to SpanStyle(color = scheme.error, fontWeight = FontWeight.Medium),
      TextProtoTokenKind.PUNCTUATION to SpanStyle(color = scheme.outline),
      TextProtoTokenKind.COMMENT to
        SpanStyle(color = scheme.onSurfaceVariant, fontStyle = FontStyle.Italic),
    )
  }
}

/** [line] with each of its tokens in the style [styles] gives its kind. */
internal fun highlightTextProto(
  line: String,
  styles: Map<TextProtoTokenKind, SpanStyle>,
): AnnotatedString = buildAnnotatedString {
  append(line)
  textProtoTokens(line).forEach { token ->
    addStyle(styles[token.kind] ?: SpanStyle(color = Color.Unspecified), token.start, token.end)
  }
}

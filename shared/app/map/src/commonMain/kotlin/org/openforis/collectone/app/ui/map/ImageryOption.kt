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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.Switch
import org.openforis.collectone.ui.controls.toggleable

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
 * Dense flat list of imagery layers: a borderless column of compact rows (title, supporting text,
 * and a switch) without an outer card container. The whole row toggles its option. Shared by the
 * basemap selector of the mobile app and the web dashboard ([LayersSelectorContent]).
 */
@Composable
fun ImageryOptionList(
  options: List<ImageryOption>,
  onToggle: (key: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier.fillMaxWidth().semantics {
        collectionInfo = CollectionInfo(rowCount = options.size, columnCount = 1)
      }
  ) {
    options.forEachIndexed { index, option ->
      key(option.key) {
        Box(
          modifier =
            Modifier.fillMaxWidth().semantics {
              collectionItemInfo =
                CollectionItemInfo(rowIndex = index, rowSpan = 1, columnIndex = 0, columnSpan = 1)
            }
        ) {
          CompactImageryRow(
            title = option.title,
            supportingText = option.supportingText,
            modifier =
              Modifier.toggleable(
                value = option.isChecked,
                enabled = option.enabled,
                role = Role.Switch,
                onValueChange = { onToggle(option.key) },
              ),
            badge = option.badge,
            badgeTone = option.badgeTone,
            minHeight = DenseImageryRowMinHeight,
            contentPadding = PaddingValues(vertical = 2.dp),
          ) {
            // The row handles the click, so the switch has no touch target of its own to pad the
            // row.
            Switch(checked = option.isChecked, onCheckedChange = null, enabled = option.enabled)
          }
        }
      }
    }
  }
}

/**
 * The container of a compact imagery list: one outlined surface holding an [item] per entry of
 * [items], separated by dividers. An item is usually a [CompactImageryRow], but can be any content
 * that takes the row's place (e.g. an inline edit form). Exposed to accessibility services as a
 * single-column collection.
 *
 * @param itemKey a stable identity for an item, so its state survives the list changing around it.
 */
@Composable
fun <T> CompactImageryList(
  items: List<T>,
  modifier: Modifier = Modifier,
  itemKey: ((T) -> Any)? = null,
  item: @Composable (T) -> Unit,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth().semantics {
          collectionInfo = CollectionInfo(rowCount = items.size, columnCount = 1)
        }
    ) {
      items.forEachIndexed { index, entry ->
        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        key(itemKey?.invoke(entry) ?: index) {
          Box(
            modifier =
              Modifier.fillMaxWidth().semantics {
                collectionItemInfo =
                  CollectionItemInfo(rowIndex = index, rowSpan = 1, columnIndex = 0, columnSpan = 1)
              }
          ) {
            item(entry)
          }
        }
      }
    }
  }
}

private val CompactImageryRowMinHeight = 48.dp
private val DenseImageryRowMinHeight = 40.dp

/**
 * A dense row of a [CompactImageryList] or [ImageryOptionList]: a title with an optional badge,
 * supporting text below it, and [trailing] content (a switch, actions) at the end.
 *
 * @param modifier applied to the whole row, inside its padding (e.g. to make the row clickable).
 * @param secondarySupportingText a second line of supporting text, or `null` for none.
 */
@Composable
fun CompactImageryRow(
  title: String,
  supportingText: String,
  modifier: Modifier = Modifier,
  secondarySupportingText: String? = null,
  badge: String? = null,
  badgeTone: BadgeTone = BadgeTone.NEUTRAL,
  minHeight: Dp = CompactImageryRowMinHeight,
  contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
  trailing: @Composable RowScope.() -> Unit = {},
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .then(modifier)
        // A badge is taller than the title, so the padding is kept small for rows with one, and the
        // minimum height keeps rows without one a comfortable touch target.
        .heightIn(min = minHeight)
        .padding(contentPadding),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        badge?.let { TonalBadge(text = it, tone = badgeTone) }
      }
      Text(
        text = supportingText,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      secondarySupportingText?.let {
        Text(
          text = it,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    trailing()
  }
}

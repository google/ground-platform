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
package org.openforis.collectone.v2.web.ui.dashboard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_collapse_side_panel
import org.openforis.collectone.v2.web.resources.web_expand_side_panel
import org.openforis.collectone.v2.web.resources.web_open_in_google_earth

/** Size of the collapse / expand tab on the side panel's right border. */
internal val DashboardSidePanelTabWidth = 20.dp

private val DashboardSidePanelTabHeight = 48.dp

/**
 * Left-hand panel holding [content] (the searchable list of map features and places) and, when
 * [onOpenInGoogleEarth] is given, an "Open in Google Earth" action pinned to the bottom.
 */
@Composable
internal fun DashboardSidePanel(
  modifier: Modifier = Modifier,
  onOpenInGoogleEarth: (() -> Unit)? = null,
  content: @Composable (Modifier) -> Unit,
) {
  Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface) {
    Column(modifier = Modifier.fillMaxSize()) {
      content(Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp))
      if (onOpenInGoogleEarth != null) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
          OutlinedButton(onClick = onOpenInGoogleEarth, modifier = Modifier.fillMaxWidth()) {
            Icon(
              imageVector = Icons.Outlined.Public,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = stringResource(Res.string.web_open_in_google_earth),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(6.dp))
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
    }
  }
}

/**
 * Small tab just right of the side panel's border, vertically centered: a left chevron collapses
 * the panel; once collapsed, the tab rests at the map's left edge with a right chevron to expand
 * it.
 */
@Composable
internal fun DashboardSidePanelToggleTab(
  isExpanded: Boolean,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val label =
    stringResource(
      if (isExpanded) Res.string.web_collapse_side_panel else Res.string.web_expand_side_panel
    )
  val shape = RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp)
  Surface(
    modifier = modifier.size(DashboardSidePanelTabWidth, DashboardSidePanelTabHeight),
    shape = shape,
    color = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    shadowElevation = 1.dp,
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize().clip(shape).clickable(onClickLabel = label, role = Role.Button) {
          onToggle()
        },
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector =
          if (isExpanded) {
            Icons.AutoMirrored.Outlined.KeyboardArrowLeft
          } else {
            Icons.AutoMirrored.Outlined.KeyboardArrowRight
          },
        contentDescription = label,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

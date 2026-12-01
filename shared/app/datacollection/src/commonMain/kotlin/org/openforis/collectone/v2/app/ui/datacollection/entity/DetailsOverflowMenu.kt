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
package org.openforis.collectone.v2.app.ui.datacollection.entity

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_more_actions
import org.openforis.collectone.v2.core.forms.ui.controls.DropdownMenuItem
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton

/** "More" ( ⋮ ) button opening a menu of secondary actions, e.g. QR code and Share PDF. */
@Composable
fun DetailsOverflowMenu(
  actions: List<DetailsMenuAction>,
  modifier: Modifier = Modifier,
  contentDescription: String = stringResource(Res.string.app_more_actions),
) {
  var isExpanded by remember { mutableStateOf(false) }
  Box(modifier = modifier) {
    IconButton(onClick = { isExpanded = true }, modifier = Modifier.size(32.dp)) {
      Icon(
        imageVector = Icons.Outlined.MoreVert,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
    }
    DropdownMenu(expanded = isExpanded, onDismissRequest = { isExpanded = false }) {
      actions.forEach { action ->
        DropdownMenuItem(
          text = { Text(action.labelResource?.let { stringResource(it) } ?: action.label) },
          leadingIcon = { Icon(imageVector = action.icon, contentDescription = null) },
          onClick = {
            isExpanded = false
            action.onClick()
          },
        )
      }
    }
  }
}

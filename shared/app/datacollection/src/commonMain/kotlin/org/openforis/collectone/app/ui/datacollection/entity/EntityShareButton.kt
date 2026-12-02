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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.QrCode
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_qr_code
import org.openforis.collectone.app.resources.app_share
import org.openforis.collectone.app.resources.app_share_pdf
import org.openforis.collectone.core.forms.ui.controls.DropdownMenuItem
import org.openforis.collectone.core.forms.ui.controls.OutlinedIconButton

/**
 * Mobile Share action of a map feature: a square button, as tall as the `Navigate` chip it sits
 * next to and outlined like it, that opens the ways to share the feature: its QR code
 * ([onShowQrCode]) and its PDF ([onSharePdf]).
 */
@Composable
internal fun EntityShareButton(
  onShowQrCode: () -> Unit,
  onSharePdf: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var isMenuExpanded by remember { mutableStateOf(false) }
  Box(modifier = modifier) {
    OutlinedIconButton(
      onClick = { isMenuExpanded = true },
      modifier = Modifier.size(AssistChipDefaults.Height),
      shape = AssistChipDefaults.shape,
      border = AssistChipDefaults.assistChipBorder(enabled = true),
    ) {
      Icon(
        imageVector = Icons.Outlined.Share,
        contentDescription = stringResource(Res.string.app_share),
        modifier = Modifier.size(AssistChipDefaults.IconSize),
      )
    }
    DropdownMenu(expanded = isMenuExpanded, onDismissRequest = { isMenuExpanded = false }) {
      DropdownMenuItem(
        text = { Text(stringResource(Res.string.app_qr_code)) },
        leadingIcon = { Icon(imageVector = Icons.Outlined.QrCode, contentDescription = null) },
        onClick = {
          isMenuExpanded = false
          onShowQrCode()
        },
      )
      DropdownMenuItem(
        text = { Text(stringResource(Res.string.app_share_pdf)) },
        leadingIcon = { Icon(imageVector = Icons.Outlined.Share, contentDescription = null) },
        onClick = {
          isMenuExpanded = false
          onSharePdf()
        },
      )
    }
  }
}

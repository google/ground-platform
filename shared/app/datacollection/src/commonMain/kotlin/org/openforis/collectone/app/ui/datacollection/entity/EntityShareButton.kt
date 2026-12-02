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

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_share
import org.openforis.collectone.core.forms.ui.controls.AssistChip

/**
 * Mobile Share action of a map feature: a chip labeled Share next to the `Navigate` chip, which
 * opens the feature's QR code ([onShowQrCode]). The QR code dialog offers the feature's PDF too, so
 * the chip needs no menu.
 */
@Composable
internal fun EntityShareButton(onShowQrCode: () -> Unit, modifier: Modifier = Modifier) {
  AssistChip(
    onClick = onShowQrCode,
    label = { Text(stringResource(Res.string.app_share)) },
    leadingIcon = {
      Icon(
        imageVector = Icons.Outlined.Share,
        contentDescription = null,
        modifier = Modifier.size(AssistChipDefaults.IconSize),
      )
    },
    modifier = modifier,
  )
}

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
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_navigate
import org.openforis.collectone.app.resources.app_share
import org.openforis.collectone.core.forms.ui.SheetCircleIconButton

/**
 * Mobile Share action of a map feature: a compact circular icon button placed to the left of the
 * sheet header's Close button, which opens the feature's QR code ([onShowQrCode]). The QR code
 * dialog offers the feature's PDF too, so the button needs no menu.
 */
@Composable
internal fun EntityShareButton(onShowQrCode: () -> Unit, modifier: Modifier = Modifier) {
  SheetCircleIconButton(onClick = onShowQrCode, modifier = modifier) {
    Icon(
      imageVector = Icons.Outlined.Share,
      contentDescription = stringResource(Res.string.app_share),
      tint = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.size(18.dp),
    )
  }
}

/**
 * Mobile Navigate action of a map feature: a compact circular icon button placed to the left of the
 * sheet header's Share button, which starts straight-line navigation to the feature ([onClick]) and
 * is disabled while [isNavigating] to it.
 */
@Composable
internal fun EntityNavigateButton(
  isNavigating: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  SheetCircleIconButton(onClick = onClick, modifier = modifier, enabled = !isNavigating) {
    Icon(
      imageVector = Icons.Outlined.Navigation,
      contentDescription = stringResource(Res.string.app_navigate),
      modifier = Modifier.size(18.dp),
    )
  }
}

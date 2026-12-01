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
package org.openforis.collectone.v2.app.ui.common.device

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AirplanemodeActive
import androidx.compose.material.icons.outlined.AirplanemodeInactive
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PhoneIphone
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_device_airplane_mode
import org.openforis.collectone.v2.app.resources.app_device_disable_airplane_mode
import org.openforis.collectone.v2.app.resources.app_device_enable_airplane_mode
import org.openforis.collectone.v2.app.resources.app_device_rotate
import org.openforis.collectone.v2.app.resources.app_device_rotate_description
import org.openforis.collectone.v2.app.resources.app_device_switch_to_dark_mode
import org.openforis.collectone.v2.app.resources.app_device_switch_to_light_mode
import org.openforis.collectone.v2.app.resources.app_device_theme_dark
import org.openforis.collectone.v2.app.resources.app_device_theme_light
import org.openforis.collectone.v2.app.resources.app_device_walk_closer
import org.openforis.collectone.v2.app.resources.app_device_walk_closer_description
import org.openforis.collectone.v2.app.ui.common.FlatFilterChip

private const val COPY_LINK_FEEDBACK_MS = 2000L

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DevicePreviewControlChips(
  isRotated: Boolean,
  isDarkTheme: Boolean,
  isAirplaneMode: Boolean,
  onRotateDevice: () -> Unit,
  onToggleDarkTheme: () -> Unit,
  onToggleAirplaneMode: (() -> Unit)?,
  onCopyApkLink: (() -> Unit)?,
  onCopyIosLink: (() -> Unit)?,
  onWalkCloser: (() -> Unit)?,
) {
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    PreviewActionChip(
      selected = isRotated,
      icon = Icons.Outlined.ScreenRotation,
      contentDescription = stringResource(Res.string.app_device_rotate_description),
      label = stringResource(Res.string.app_device_rotate),
      onClick = onRotateDevice,
    )
    PreviewActionChip(
      selected = isDarkTheme,
      icon = if (isDarkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
      contentDescription =
        stringResource(
          if (isDarkTheme) Res.string.app_device_switch_to_light_mode
          else Res.string.app_device_switch_to_dark_mode
        ),
      label =
        stringResource(
          if (isDarkTheme) Res.string.app_device_theme_dark else Res.string.app_device_theme_light
        ),
      onClick = onToggleDarkTheme,
    )
    if (onToggleAirplaneMode != null) {
      PreviewActionChip(
        selected = isAirplaneMode,
        icon =
          if (isAirplaneMode) Icons.Outlined.AirplanemodeActive
          else Icons.Outlined.AirplanemodeInactive,
        contentDescription =
          stringResource(
            if (isAirplaneMode) Res.string.app_device_disable_airplane_mode
            else Res.string.app_device_enable_airplane_mode
          ),
        label = stringResource(Res.string.app_device_airplane_mode),
        onClick = onToggleAirplaneMode,
      )
    }
    if (onCopyApkLink != null) {
      CopyDownloadLinkChip(
        label = "Copy APK Link",
        icon = Icons.Outlined.Android,
        onCopyLink = onCopyApkLink,
      )
    }
    if (onCopyIosLink != null) {
      CopyDownloadLinkChip(
        label = "Copy iOS Link",
        icon = Icons.Outlined.PhoneIphone,
        onCopyLink = onCopyIosLink,
      )
    }
    if (onWalkCloser != null) {
      PreviewActionChip(
        selected = false,
        icon = Icons.Outlined.Explore,
        contentDescription = stringResource(Res.string.app_device_walk_closer_description),
        label = stringResource(Res.string.app_device_walk_closer),
        onClick = onWalkCloser,
      )
    }
  }
}

@Composable
private fun PreviewActionChip(
  selected: Boolean,
  icon: ImageVector,
  contentDescription: String,
  label: String,
  onClick: () -> Unit,
) {
  FlatFilterChip(
    selected = selected,
    onClick = onClick,
    leadingIcon = {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        modifier = Modifier.size(14.dp),
      )
    },
    label = {
      Text(
        text = label,
        maxLines = 1,
        softWrap = false,
        style = MaterialTheme.typography.labelSmall,
      )
    },
  )
}

@Composable
private fun CopyDownloadLinkChip(
  label: String,
  icon: ImageVector,
  onCopyLink: () -> Unit,
) {
  var showCopied by remember { mutableStateOf(false) }
  LaunchedEffect(showCopied) {
    if (showCopied) {
      delay(COPY_LINK_FEEDBACK_MS)
      showCopied = false
    }
  }
  PreviewActionChip(
    selected = false,
    icon = if (showCopied) Icons.Outlined.Check else icon,
    contentDescription = label,
    label = if (showCopied) "Copied Link" else label,
    onClick = {
      onCopyLink()
      showCopied = true
    },
  )
}

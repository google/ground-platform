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
package org.openforis.collectone.app.ui.common.device

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AirplanemodeActive
import androidx.compose.material.icons.outlined.AirplanemodeInactive
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PhoneIphone
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_device_airplane_mode
import org.openforis.collectone.app.resources.app_device_disable_airplane_mode
import org.openforis.collectone.app.resources.app_device_enable_airplane_mode
import org.openforis.collectone.app.resources.app_device_rotate
import org.openforis.collectone.app.resources.app_device_rotate_description
import org.openforis.collectone.app.resources.app_device_switch_to_dark_mode
import org.openforis.collectone.app.resources.app_device_switch_to_light_mode
import org.openforis.collectone.app.resources.app_device_theme_dark
import org.openforis.collectone.app.resources.app_device_theme_light
import org.openforis.collectone.app.resources.app_device_walk_closer
import org.openforis.collectone.app.resources.app_device_walk_closer_description
import org.openforis.collectone.app.ui.common.FlatFilterChip

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DevicePreviewControlChips(
  isRotated: Boolean,
  isDarkTheme: Boolean,
  isAirplaneMode: Boolean,
  onRotateDevice: () -> Unit,
  onToggleDarkTheme: () -> Unit,
  onToggleAirplaneMode: (() -> Unit)?,
  onOpenApkBuilds: (() -> Unit)?,
  onOpenIosBuilds: (() -> Unit)?,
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
    if (onOpenApkBuilds != null) {
      PreviewActionChip(
        selected = false,
        icon = Icons.Outlined.Android,
        contentDescription = "Open Android APK builds",
        label = "Android APK",
        onClick = onOpenApkBuilds,
      )
    }
    if (onOpenIosBuilds != null) {
      PreviewActionChip(
        selected = false,
        icon = Icons.Outlined.PhoneIphone,
        contentDescription = "Open iOS Simulator IPA builds",
        label = "iOS IPA",
        onClick = onOpenIosBuilds,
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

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Tablet
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.DeviceFormFactor
import org.openforis.collectone.v2.app.domain.model.DeviceOrientation
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_device_form_factor_mobile
import org.openforis.collectone.v2.app.resources.app_device_form_factor_tablet
import org.openforis.collectone.v2.app.resources.app_device_frame_viewport
import org.openforis.collectone.v2.app.resources.app_device_orientation_landscape
import org.openforis.collectone.v2.app.resources.app_device_orientation_portrait
import org.openforis.collectone.v2.app.ui.common.DemoBadge
import org.openforis.collectone.v2.core.forms.ui.controls.ElevatedCard
import org.openforis.collectone.v2.core.forms.ui.controls.SegmentedButton

/**
 * [DeviceFrame] with a side card showing [deviceTitle] and the current viewport, plus preview
 * controls: a Mobile / Tablet switcher ([onSelectFormFactor]), rotate ([onRotateDevice]), a dark /
 * light theme toggle ([onToggleDarkTheme]), an airplane mode toggle ([onToggleAirplaneMode]), and
 * optional Android/iOS build link copy chips ([onCopyApkLink], [onCopyIosLink]).
 */
@Composable
fun DevicePreviewFrame(
  deviceTitle: String,
  isDarkTheme: Boolean,
  isScreenTransparent: Boolean = false,
  isTopInsetTransparent: Boolean = isScreenTransparent,
  statusBarColor: Color? = null,
  gestureBarColor: Color? = null,
  formFactor: DeviceFormFactor = DeviceFormFactor.MOBILE,
  orientation: DeviceOrientation = formFactor.defaultOrientation,
  onSelectFormFactor: (DeviceFormFactor) -> Unit = {},
  onRotateDevice: () -> Unit = {},
  onToggleDarkTheme: () -> Unit = {},
  isAirplaneMode: Boolean = false,
  onToggleAirplaneMode: (() -> Unit)? = null,
  onWalkCloser: (() -> Unit)? = null,
  onCopyApkLink: (() -> Unit)? = null,
  onCopyIosLink: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.Top,
  ) {
    DeviceFrame(
      isDarkTheme = isDarkTheme,
      formFactor = formFactor,
      orientation = orientation,
      isScreenTransparent = isScreenTransparent,
      isTopInsetTransparent = isTopInsetTransparent,
      statusBarColor = statusBarColor,
      gestureBarColor = gestureBarColor,
      content = content,
    )

    DevicePreviewControlsCard(
      deviceTitle = deviceTitle,
      isDarkTheme = isDarkTheme,
      formFactor = formFactor,
      orientation = orientation,
      onSelectFormFactor = onSelectFormFactor,
      onRotateDevice = onRotateDevice,
      onToggleDarkTheme = onToggleDarkTheme,
      isAirplaneMode = isAirplaneMode,
      onToggleAirplaneMode = onToggleAirplaneMode,
      onWalkCloser = onWalkCloser,
      onCopyApkLink = onCopyApkLink,
      onCopyIosLink = onCopyIosLink,
    )
  }
}

@Composable
private fun DevicePreviewControlsCard(
  deviceTitle: String,
  isDarkTheme: Boolean,
  formFactor: DeviceFormFactor,
  orientation: DeviceOrientation,
  onSelectFormFactor: (DeviceFormFactor) -> Unit,
  onRotateDevice: () -> Unit,
  onToggleDarkTheme: () -> Unit,
  isAirplaneMode: Boolean,
  onToggleAirplaneMode: (() -> Unit)?,
  onWalkCloser: (() -> Unit)?,
  onCopyApkLink: (() -> Unit)?,
  onCopyIosLink: (() -> Unit)?,
) {
  val dimensionsLabel = formFactor.dimensionsLabelForOrientation(orientation)
  val isRotated = orientation != formFactor.defaultOrientation

  ElevatedCard(
    modifier = Modifier.width(210.dp),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        DevicePreviewTitleBlock(
          deviceTitle = deviceTitle,
          formFactor = formFactor,
          orientation = orientation,
          dimensionsLabel = dimensionsLabel,
          modifier = Modifier.fillMaxWidth().padding(end = 36.dp),
        )
        DeviceFormFactorSwitcher(
          formFactor = formFactor,
          onSelectFormFactor = onSelectFormFactor,
        )
        DevicePreviewControlChips(
          isRotated = isRotated,
          isDarkTheme = isDarkTheme,
          isAirplaneMode = isAirplaneMode,
          onRotateDevice = onRotateDevice,
          onToggleDarkTheme = onToggleDarkTheme,
          onToggleAirplaneMode = onToggleAirplaneMode,
          onCopyApkLink = onCopyApkLink,
          onCopyIosLink = onCopyIosLink,
          onWalkCloser = onWalkCloser,
        )
      }
      DemoBadge(modifier = Modifier.align(Alignment.TopEnd))
    }
  }
}

@Composable
private fun DevicePreviewTitleBlock(
  deviceTitle: String,
  formFactor: DeviceFormFactor,
  orientation: DeviceOrientation,
  dimensionsLabel: String,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    if (deviceTitle.isNotBlank()) {
      Text(
        text = deviceTitle,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
      )
    }
    Text(
      text =
        stringResource(
          Res.string.app_device_frame_viewport,
          formFactor.displayLabel(),
          orientation.displayLabel(),
          dimensionsLabel,
        ),
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      style =
        MaterialTheme.typography.labelSmall.copy(
          color = MaterialTheme.colorScheme.onSurfaceVariant
        ),
    )
  }
}

@Composable
private fun DeviceFormFactorSwitcher(
  formFactor: DeviceFormFactor,
  onSelectFormFactor: (DeviceFormFactor) -> Unit,
) {
  SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
    DeviceFormFactor.entries.forEachIndexed { index, factor ->
      val isSelected = formFactor == factor
      val icon =
        if (factor == DeviceFormFactor.MOBILE) {
          Icons.Outlined.Smartphone
        } else {
          Icons.Outlined.Tablet
        }
      SegmentedButton(
        selected = isSelected,
        onClick = { onSelectFormFactor(factor) },
        shape =
          SegmentedButtonDefaults.itemShape(
            index = index,
            count = DeviceFormFactor.entries.size,
          ),
        icon = {
          Icon(
            imageVector = icon,
            contentDescription = factor.displayLabel(),
            modifier = Modifier.size(14.dp),
          )
        },
        label = {
          Text(
            text = factor.displayLabel(),
            maxLines = 1,
            softWrap = false,
            style = MaterialTheme.typography.labelSmall,
          )
        },
      )
    }
  }
}

/** Localized display label of this form factor. */
@Composable
private fun DeviceFormFactor.displayLabel(): String =
  stringResource(
    when (this) {
      DeviceFormFactor.MOBILE -> Res.string.app_device_form_factor_mobile
      DeviceFormFactor.TABLET -> Res.string.app_device_form_factor_tablet
    }
  )

/** Localized display label of this orientation. */
@Composable
private fun DeviceOrientation.displayLabel(): String =
  stringResource(
    when (this) {
      DeviceOrientation.PORTRAIT -> Res.string.app_device_orientation_portrait
      DeviceOrientation.LANDSCAPE -> Res.string.app_device_orientation_landscape
    }
  )

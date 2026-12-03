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
package org.openforis.collectone.mobile.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.ui.map.BasemapPreviewCard
import org.openforis.collectone.app.ui.map.DownloadedImageryLayersSection
import org.openforis.collectone.app.ui.map.LayersSelectorContent
import org.openforis.collectone.app.ui.map.SurveyMapImageryActions
import org.openforis.collectone.app.ui.map.SurveyMapImageryUiState
import org.openforis.collectone.app.ui.map.SurveyMapLayerActions
import org.openforis.collectone.app.ui.map.SurveyMapUiState
import org.openforis.collectone.core.forms.ui.ModalBottomSheetOverlay
import org.openforis.collectone.core.forms.ui.ModalBottomSheetOverlayDefaultMaxHeight
import org.openforis.collectone.core.forms.ui.SheetCircleIconButton
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_basemap_subtitle
import org.openforis.collectone.mobile.resources.mobile_basemap_title
import org.openforis.collectone.mobile.resources.mobile_close_layers

/**
 * Maximum height of [LayersControlSheet]: 25% shorter than
 * [ModalBottomSheetOverlayDefaultMaxHeight] so more of the map stays visible while switching
 * basemaps and imagery layers.
 */
internal val LayersControlSheetMaxHeight = ModalBottomSheetOverlayDefaultMaxHeight * 0.75f

internal const val LAYERS_CONTROL_SHEET_TAG = "layers_control_sheet"

/**
 * Material 3 modal bottom sheet opened by the mobile map's [BasemapPreviewCard] to select the
 * basemap (Satellite or Terrain), toggle imagery layers and the map areas saved for offline use,
 * and start saving another area ([onSaveArea]), on devices that can save areas.
 */
@Composable
internal fun LayersControlSheet(
  uiState: SurveyMapUiState,
  imagery: SurveyMapImageryUiState,
  actions: SurveyMapLayerActions,
  imageryActions: SurveyMapImageryActions,
  onSaveArea: () -> Unit,
) {
  ModalBottomSheetOverlay(
    onDismissRequest = { actions.updateLayersSheetOpen(false) },
    showDragHandle = false,
    maxHeight = LayersControlSheetMaxHeight,
    sheetModifier = Modifier.testTag(LAYERS_CONTROL_SHEET_TAG),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(Res.string.mobile_basemap_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = stringResource(Res.string.mobile_basemap_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        SheetCircleIconButton(onClick = { actions.updateLayersSheetOpen(false) }) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(Res.string.mobile_close_layers),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      LayersSelectorContent(
        uiState = imagery,
        actions = imageryActions,
        downloadedImagery =
          if (uiState.offline.canSaveMapAreas) {
            {
              DownloadedImageryLayersSection(
                uiState = uiState,
                imagery = imagery,
                actions = imageryActions,
                onSaveArea = onSaveArea,
              )
            }
          } else {
            null
          },
      )

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

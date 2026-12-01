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
package org.openforis.collectone.v2.mobile.ui.offlinemaps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.resources.Res as AppRes
import org.openforis.collectone.v2.app.resources.app_save_an_area
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.ExtendedFloatingActionButton
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.map.LngLatBounds
import org.openforis.collectone.v2.mobile.resources.Res
import org.openforis.collectone.v2.mobile.resources.mobile_back
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_empty_body
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_empty_title
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_simulated_banner
import org.openforis.collectone.v2.mobile.resources.mobile_offline_maps_title
import org.openforis.collectone.v2.mobile.ui.settings.DeviceStorageBreakdownCard

/**
 * Offline maps, a drawer page: the map areas saved on this device for offline use, each with a row
 * per imagery layer and its progress, the measured device storage, and Save an area.
 *
 * @param onSaveArea starts framing a new area on the main map.
 * @param onShowOnMap returns to the main map, framing a saved area's bounds.
 */
@Composable
internal fun ManageOfflineMapsSubScreen(
  viewModel: OfflineMapsViewModel,
  onBack: () -> Unit,
  onSaveArea: () -> Unit,
  onShowOnMap: (LngLatBounds) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsState()
  ManageOfflineMapsSubScreen(
    uiState = uiState,
    actions = viewModel,
    onBack = onBack,
    onSaveArea = onSaveArea,
    onShowOnMap = onShowOnMap,
  )
}

/** Stateless Offline maps, rendering [uiState] and forwarding intents to [actions]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ManageOfflineMapsSubScreen(
  uiState: OfflineMapsUiState,
  actions: OfflineMapsActions,
  onBack: () -> Unit,
  onSaveArea: () -> Unit,
  onShowOnMap: (LngLatBounds) -> Unit,
) {
  Scaffold(
    containerColor = MaterialTheme.colorScheme.surface,
    contentWindowInsets = WindowInsets(0),
    topBar = {
      TopAppBar(
        title = { Text(stringResource(Res.string.mobile_offline_maps_title)) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
              contentDescription = stringResource(Res.string.mobile_back),
            )
          }
        },
        windowInsets = WindowInsets(0),
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
      )
    },
    floatingActionButton = {
      if (uiState.canSaveAreas && uiState.areas.isNotEmpty()) {
        ExtendedFloatingActionButton(
          onClick = onSaveArea,
          icon = { Icon(Icons.Outlined.AddLocationAlt, contentDescription = null) },
          text = { Text(stringResource(AppRes.string.app_save_an_area)) },
        )
      }
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (uiState.isSimulated) {
        item { SimulatedNotice(stringResource(Res.string.mobile_offline_maps_simulated_banner)) }
      }
      uiState.storage?.let { storage -> item { DeviceStorageBreakdownCard(storage = storage) } }
      if (uiState.areas.isEmpty()) {
        item { EmptyOfflineMaps(onSaveArea = onSaveArea.takeIf { uiState.canSaveAreas }) }
      }
      items(uiState.areas, key = { it.id }) { area ->
        OfflineAreaCard(
          area = area,
          isSimulated = uiState.isSimulated,
          actions = actions,
          onShowOnMap = { onShowOnMap(area.bounds) },
        )
      }
    }
  }
  uiState.pendingRemovalArea?.let { area ->
    when (val removal = uiState.pendingRemoval) {
      is PendingOfflineRemoval.Area -> RemoveAreaDialog(area, actions)
      is PendingOfflineRemoval.Layer -> RemoveLayerDialog(area, removal.type, actions)
      null -> Unit
    }
  }
}

/** No saved areas yet; on devices that can save them, what saving one does and Save an area. */
@Composable
private fun EmptyOfflineMaps(onSaveArea: (() -> Unit)?) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = Icons.Outlined.CloudOff,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(40.dp),
    )
    Text(
      text = stringResource(Res.string.mobile_offline_maps_empty_title),
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
    )
    if (onSaveArea != null) {
      Text(
        text = stringResource(Res.string.mobile_offline_maps_empty_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Button(onClick = onSaveArea) {
        Icon(
          imageVector = Icons.Outlined.AddLocationAlt,
          contentDescription = null,
          modifier = Modifier.size(ButtonDefaults.IconSize),
        )
        Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(AppRes.string.app_save_an_area))
      }
    }
  }
}

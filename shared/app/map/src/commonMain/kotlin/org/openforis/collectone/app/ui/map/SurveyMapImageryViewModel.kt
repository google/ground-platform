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
package org.openforis.collectone.app.ui.map

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.openforis.collectone.app.domain.model.BasemapType
import org.openforis.collectone.app.domain.model.OfflineImageryType

/**
 * ViewModel of the survey map's basemap and saved imagery: the basemap type and whether saved
 * imagery shows. It is session state: what the user chose in this ViewModel's lifetime. None of it
 * is persisted.
 */
class SurveyMapImageryViewModel : ViewModel(), SurveyMapImageryActions {
  private val mutableUiState = MutableStateFlow(SurveyMapImageryUiState())

  val uiState: StateFlow<SurveyMapImageryUiState> = mutableUiState.asStateFlow()

  /** Returns the basemap and imagery choices to their defaults. */
  fun reset() {
    mutableUiState.value = SurveyMapImageryUiState()
  }

  override fun selectBasemapType(type: BasemapType) {
    mutableUiState.update { it.copy(selectedBasemapType = type) }
  }

  override fun toggleBasemapType() {
    selectBasemapType(
      if (uiState.value.selectedBasemapType == BasemapType.SATELLITE) BasemapType.NORMAL
      else BasemapType.SATELLITE
    )
  }

  override fun toggleDownloadedImagery(type: OfflineImageryType) {
    mutableUiState.update {
      when (type) {
        OfflineImageryType.SATELLITE ->
          it.copy(isDownloadedSatelliteVisible = !it.isDownloadedSatelliteVisible)
        OfflineImageryType.TERRAIN ->
          it.copy(isDownloadedTerrainVisible = !it.isDownloadedTerrainVisible)
      }
    }
  }
}

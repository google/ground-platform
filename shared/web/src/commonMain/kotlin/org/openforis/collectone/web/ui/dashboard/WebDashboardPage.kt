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
package org.openforis.collectone.web.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.ui.dashboard.DashboardUiState
import org.openforis.collectone.app.ui.datacollection.EntityQrCodeModalDialog
import org.openforis.collectone.app.ui.datacollection.PdfExportMessageSnackbar
import org.openforis.collectone.app.ui.datacollection.SharePdfToAppModalDialog
import org.openforis.collectone.app.ui.datacollection.SurveyMainMap
import org.openforis.collectone.app.ui.datacollection.form.CollectorConsentModalDialog
import org.openforis.collectone.app.ui.datacollection.searchablelist.BottomSheetSearchableListContent
import org.openforis.collectone.app.ui.map.BasemapPreviewCard
import org.openforis.collectone.app.ui.map.LayersControlDialog
import org.openforis.collectone.web.ui.common.SidePanelSeparator
import org.openforis.collectone.web.ui.common.SidePanelSeparatorWidth
import org.openforis.collectone.web.ui.datacollection.WebDataCollectionCard
import org.openforis.collectone.web.ui.datacollection.WebEntityDetailsCard
import org.openforis.collectone.web.ui.datacollection.WebMapDrawingHost

/** Wide enough for the consent dialog's two buttons to share a row, within Material 3's limit. */
private val WebConsentDialogMaxWidth = 480.dp

/** Test tag of the dashboard's floating details or data collection card. */
internal const val DASHBOARD_RIGHT_CARD_TAG = "dashboard-right-card"

/**
 * Main page of the Collect One web dashboard (`#dashboard`).
 * - **Left**: A collapsible side panel with the searchable list of map features (one line per
 *   record) and places ([BottomSheetSearchableListContent]). Drag its right border to resize it
 *   ([SidePanelSeparator], width kept in [DashboardUiState.sidePanelWidthDp]); the tab centered on
 *   that border collapses it, and the same tab at the map's left edge expands it again
 *   ([DashboardSidePanelToggleTab]).
 * - **Main area**: The live survey map ([SurveyMainMap]). Selecting a map feature pans and zooms to
 *   it and opens its details in a floating card in the upper-right corner (
 *   [WebEntityDetailsCard]). While a form is being filled in, that corner holds the data collection
 *   panel instead ([WebDataCollectionCard]). A basemap preview card in the upper-left corner (
 *   [BasemapPreviewCard]) opens the basemap selector in a modal dialog ([LayersControlDialog]).
 * - **Bottom of the map**: A collapsible panel of data tables, one per entity dataset (
 *   [DashboardDataTablesPanel]). Opening the data table docks the right-hand panel into a compact
 *   pill, and expanding the right-hand panel docks the data table, so only one is open at a time.
 *   Triggering Time series from a map feature's details card opens a dedicated "Time series &
 *   imagery" bottom sheet ([DashboardTimeSeriesSheet]) alongside the right-hand panel.
 *
 * Dashboard page driven by [uiState] and [actions]. The [toolbar], the side panel's [featureList],
 * and the floating [entityDetailsCard] and [submissionDetailsCard] are slots, because those parts
 * still read the app state themselves.
 */
@Composable
internal fun WebDashboardPage(
  uiState: WebDashboardUiState,
  actions: WebDashboardActions,
  drawingHost: WebMapDrawingHost,
  toolbar: @Composable () -> Unit,
  featureList: @Composable (Modifier) -> Unit,
  entityDetailsCard: DashboardRecordCard<GeospatialEntityItem>,
  submissionDetailsCard: DashboardRecordCard<SubmissionPreviewItem>,
  dataCollectionCard: @Composable (onCollapse: () -> Unit, modifier: Modifier) -> Unit,
  onOpenInGoogleEarth: (() -> Unit)? = null,
) {
  val dashboard = uiState.dashboard
  val isSidePanelExpanded = dashboard.layout.isSidePanelExpanded
  // One animated fraction scales the user-chosen width, so collapsing, expanding, and dragging all
  // drive the same layout and the panel's contents keep their full width while sliding.
  val expandedFraction by
    animateFloatAsState(
      targetValue = if (isSidePanelExpanded) 1f else 0f,
      label = "sidePanelExpandedFraction",
    )
  val fullPanelWidth = dashboard.layout.sidePanelWidthDp.dp
  val panelWidth = fullPanelWidth * expandedFraction
  val isPanelShown = expandedFraction > 0f
  val borderEnd = if (isPanelShown) panelWidth + SidePanelSeparatorWidth else 0.dp

  Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
      toolbar()
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
        Row(modifier = Modifier.fillMaxSize()) {
          if (isPanelShown) {
            Box(modifier = Modifier.width(panelWidth).fillMaxHeight().clipToBounds()) {
              DashboardSidePanel(
                modifier =
                  Modifier.wrapContentWidth(Alignment.End, unbounded = true)
                    .width(fullPanelWidth)
                    .fillMaxHeight(),
                onOpenInGoogleEarth = onOpenInGoogleEarth,
                content = featureList,
              )
            }
            SidePanelSeparator(
              widthDp = dashboard.layout.sidePanelWidthDp,
              onWidthChange = actions.dashboard::updateSidePanelWidth,
              enabled = isSidePanelExpanded,
              modifier = Modifier.width(SidePanelSeparatorWidth).fillMaxHeight(),
            )
          }
          DashboardMapArea(
            uiState = uiState,
            actions = actions,
            drawingHost = drawingHost,
            entityDetailsCard = entityDetailsCard,
            submissionDetailsCard = submissionDetailsCard,
            dataCollectionCard = dataCollectionCard,
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
        }
        DashboardSidePanelToggleTab(
          isExpanded = isSidePanelExpanded,
          onToggle = { actions.dashboard.toggleSidePanel() },
          modifier = Modifier.align(Alignment.CenterStart).offset(x = borderEnd),
        )
      }
    }

    DashboardDialogs(uiState = uiState, actions = actions)
  }
}

/**
 * The dashboard's modal dialogs (layers, GeoID QR code, PDF sharing, collector consent) and its PDF
 * export and impact download snackbars, over the whole page.
 */
@Composable
private fun BoxScope.DashboardDialogs(uiState: WebDashboardUiState, actions: WebDashboardActions) {
  val dataCollection = uiState.dataCollection
  val activeQrEntity = uiState.recordSharing.activeQrCodeEntity
  val activePdfSheet = uiState.recordSharing.activeSharedPdfSheet
  if (uiState.map.isLayersSheetOpen) {
    LayersControlDialog(
      imagery = uiState.mapImagery,
      imageryActions = actions.mapImagery,
      actions = actions.map,
    )
  }
  if (activeQrEntity != null) {
    EntityQrCodeModalDialog(
      actions = actions.recordSharing,
      entity = activeQrEntity,
      isWeb = true,
    )
  }
  if (activePdfSheet != null) {
    SharePdfToAppModalDialog(
      uiState = uiState.recordSharing,
      actions = actions.recordSharing,
      sheet = activePdfSheet,
    )
  }
  if (dataCollection.survey.pendingCollectorConsent != null) {
    CollectorConsentModalDialog(
      uiState = dataCollection.survey,
      actions = actions.dataCollection,
      maxWidth = WebConsentDialogMaxWidth,
    )
  }
  PdfExportMessageSnackbar(
    uiState = uiState.recordSharing,
    actions = actions.recordSharing,
    modifier = Modifier.align(Alignment.BottomCenter),
  )
  ImpactMessageSnackbar(
    message = uiState.impactMessage,
    onDismiss = actions.dismissImpactMessage,
    modifier = Modifier.align(Alignment.BottomCenter),
  )
}

/**
 * Floating details card of one selected record ([T]) in the dashboard's upper-right corner: it
 * receives the record, the click handler of its collapse button, and its modifier.
 */
internal typealias DashboardRecordCard<T> =
  @Composable (record: T, onCollapse: () -> Unit, modifier: Modifier) -> Unit

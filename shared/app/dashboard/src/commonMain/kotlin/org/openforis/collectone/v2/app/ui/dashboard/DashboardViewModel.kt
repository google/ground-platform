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
package org.openforis.collectone.v2.app.ui.dashboard

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.UploadStatusFilter
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.EntityTableRepository
import org.openforis.collectone.v2.app.domain.repository.ImpactEventRepository
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.app.domain.repository.MutationRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.v2.app.domain.usecase.ExportFile
import org.openforis.collectone.v2.app.domain.usecase.ExportSurveyDataUseCase
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.app.domain.usecase.SyncMutationsUseCase
import org.openforis.collectone.v2.app.ui.navigation.EntityDetailsPane
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn

/** Exporting the survey's data. */
interface DashboardExportActions {
  /** Records a CSV download of dataset [datasetId] as an export event. */
  fun recordCsvExport(datasetId: String) {}

  /** Dataset [datasetId] as GeoJSON (recorded as an export event), or `null` if it has no map. */
  fun exportGeoJson(datasetId: String): ExportFile? = null

  /**
   * Dataset [datasetId] as a KML 2.2 file with embedded web forms hosted at [balloonAppUrl]
   * (recorded as an export event), or `null` if it has no map.
   */
  fun exportKml(
    datasetId: String,
    balloonAppUrl: String = "",
    serviceUrl: String = "",
  ): ExportFile? = null

  /**
   * All map layers of the active survey as a single KML 2.2 file with one `<Folder>` per map layer
   * (recorded as an export event), or `null` if the survey has no map layers.
   */
  fun exportSurveyKml(balloonAppUrl: String = "", serviceUrl: String = ""): ExportFile? = null

  /**
   * Google Earth Web deep-link URL (`https://earth.google.com/web/c/<OpenKmlDocument>`) that opens
   * the active survey's live KML endpoint in Google Earth (recorded as an export event), or `null`
   * when no survey or backend [serviceUrl] is configured.
   */
  fun googleEarthOpenUrl(
    balloonAppUrl: String = "",
    serviceUrl: String = "",
  ): String? = null

  /**
   * Dataset [datasetId] exported through export profile [profileId] (recorded as an export event
   * with the profile), or `null` if the profile isn't available for it.
   */
  fun exportWithProfile(datasetId: String, profileId: String): ExportFile? = null

  /**
   * Repository for lazy-loading server-backed table tiles and entity details on demand, or `null`
   * when all entity properties are already local.
   */
  fun tableRepository(): EntityTableRepository? = null

  /** Fetches full unmasked entities of [datasetId] for CSV export when lazy loading is active. */
  suspend fun loadEntitiesForExport(datasetId: String): List<GeospatialEntityItem> = emptyList()

  /** Async GeoJSON export that hydrates full entity properties when lazy loading is active. */
  suspend fun exportGeoJsonAsync(datasetId: String): ExportFile? = exportGeoJson(datasetId)

  /** Async KML export that hydrates full entity properties when lazy loading is active. */
  suspend fun exportKmlAsync(
    datasetId: String,
    balloonAppUrl: String = "",
    serviceUrl: String = "",
  ): ExportFile? = exportKml(datasetId, balloonAppUrl, serviceUrl)

  /**
   * Async multi-layer KML export that hydrates full entity properties when lazy loading is active.
   */
  suspend fun exportSurveyKmlAsync(
    balloonAppUrl: String = "",
    serviceUrl: String = "",
  ): ExportFile? = exportSurveyKml(balloonAppUrl, serviceUrl)

  /** Async profile export that hydrates full entity properties when lazy loading is active. */
  suspend fun exportWithProfileAsync(datasetId: String, profileId: String): ExportFile? =
    exportWithProfile(datasetId, profileId)
}

/** Opening and creating surveys from the web console. */
interface DashboardSurveyActions {
  /**
   * Opens a survey in the web app (dashboard and Survey editor). Unlike the mobile flow, this
   * doesn't download the survey for offline use or move the mobile preview to the Main Survey UI.
   */
  fun openSurveyOnWeb(surveyId: String)

  /**
   * Creates a new, empty survey owned by the signed-in user, optionally in [organizationId], makes
   * it active, and returns its ID. The caller normally opens the Survey editor next.
   */
  fun createSurvey(
    title: String,
    organizationId: String? = null,
    purposeIds: List<String> = emptyList(),
    programIds: List<String> = emptyList(),
  ): String
}

/** The left-hand side panel. */
interface DashboardSidePanelActions {
  fun toggleSidePanel()

  fun expandSidePanel()

  fun collapseSidePanel()

  fun updateSidePanelExpanded(expanded: Boolean)

  /**
   * Sets the left-hand panel width to [widthDp], clamped to
   * [DashboardUiState.MIN_SIDE_PANEL_WIDTH_DP]..[DashboardUiState.MAX_SIDE_PANEL_WIDTH_DP].
   * Non-finite values are ignored.
   */
  fun updateSidePanelWidth(widthDp: Float)
}

/** The right-hand details panel. */
interface DashboardDetailsPanelActions {
  fun toggleDetailsPanel()

  fun expandDetailsPanel()

  fun collapseDetailsPanel()

  fun updateDetailsPanelExpanded(expanded: Boolean)
}

/** The bottom data table and the time series sheet. */
interface DashboardTableActions {
  /**
   * Expands or collapses the bottom data table. Expanding docks the right-hand panel, closes the
   * dedicated time series sheet (if open), and collapses the left-hand side panel; collapsing
   * restores the left-hand side panel to its prior state.
   */
  fun updateDashboardTableExpanded(expanded: Boolean)

  fun toggleDashboardTableExpanded()

  /** Activates the bottom data table tab for the dataset with [datasetId]. */
  fun selectDashboardTable(datasetId: String)

  /**
   * Opens the dedicated "Time series & imagery" bottom sheet (from a map feature's details card).
   */
  fun showTimeSeries() {}

  /** Closes the dedicated "Time series & imagery" bottom sheet. */
  fun closeTimeSeries() {}

  /** Expands or collapses the "Time series & imagery" bottom sheet while it is open. */
  fun updateTimeSeriesExpanded(expanded: Boolean) {}

  /** Toggles whether the open "Time series & imagery" bottom sheet is expanded or collapsed. */
  fun toggleTimeSeriesExpanded() {}

  /** "Show in table": expands the bottom data table on the selected layer. */
  fun showSelectedLayerInTable()

  /** "Show in table": expands the bottom data table on [datasetId] (the selected entity's). */
  fun showDatasetInTable(datasetId: String)
}

/** The selected layer and the tabs of the entity details pane. */
interface DashboardSelectionActions {
  /**
   * Selects the map layer or data table of the entity dataset with [datasetId], opening its details
   * card; `null` clears the layer selection. The shell clears the selected map feature, submission,
   * and place alongside.
   */
  fun selectLayer(datasetId: String?)

  /** Shows the selected entity's `1:N` submissions in its details surface. */
  fun showEntitySubmissions()

  /** Returns the selected entity's details surface to its properties. */
  fun showEntityProperties()

  /** Selects a tab of the entity details card (`Data` or `History`) without other side effects. */
  fun selectEntityDetailsTab(pane: EntityDetailsPane)
}

/** The searchable list. */
interface DashboardListActions {
  /** Collapses or expands the map features of the entity dataset with [datasetId] in the list. */
  fun toggleListDatasetCollapsed(datasetId: String)
}

/** The Uploads screen: pending changes and sending them. */
interface DashboardUploadsActions {
  /** Opens the `Uploads` screen showing every entity's mutations, filtered to [filter] if set. */
  fun showUploads(filter: UploadStatusFilter? = null)

  /** Opens the `Uploads` screen filtered to the mutations of the entity with [entityId]. */
  fun openUploadsForEntity(entityId: String)

  fun selectUploadStatusFilter(filter: UploadStatusFilter?)

  /** Toggles [filter] (selecting it, or clearing it if already active). */
  fun toggleUploadStatusFilter(filter: UploadStatusFilter)

  fun clearUploadsEntityFilter()

  /** Uploads a single Outbox mutation now. */
  fun syncMutationNow(mutationId: String)

  /** Uploads every pending, in-progress, or failed mutation of the active survey. */
  fun syncAllOutboxMutations()
}

/**
 * User intents of the web dashboard, the web Surveys page, the searchable list's filters, and the
 * `Uploads` drawer sub-screen. Implemented by [DashboardViewModel].
 */
interface DashboardActions :
  DashboardExportActions,
  DashboardSurveyActions,
  DashboardSidePanelActions,
  DashboardDetailsPanelActions,
  DashboardTableActions,
  DashboardSelectionActions,
  DashboardListActions,
  DashboardUploadsActions

/**
 * ViewModel of the survey dashboard: the panels around the map, the data tables, exports, and the
 * Uploads screen.
 *
 * This class only assembles the dashboard and exposes it. The screen state is [DashboardStore]'s;
 * each group of user intents in [DashboardActions] is implemented by its own handler:
 * [DashboardExportHandler], [DashboardSurveyHandler], [DashboardLayoutHandler] (panels, tables, and
 * selection), and [DashboardUploadsHandler]. Navigation is published as [DashboardEvent]s for the
 * app shell.
 *
 * Actions that return a value ([createSurvey], the exports) answer from the latest store snapshot
 * synchronously and write in the background, so the caller can navigate to the new survey (or save
 * the file) before the store has caught up.
 */
class DashboardViewModel private constructor(private val parts: DashboardParts) :
  ViewModel(parts.core.scope),
  DashboardActions,
  DashboardExportActions by parts.exports,
  DashboardSurveyActions by parts.surveys,
  DashboardSidePanelActions by parts.layout,
  DashboardDetailsPanelActions by parts.layout,
  DashboardTableActions by parts.layout,
  DashboardSelectionActions by parts.layout,
  DashboardListActions by parts.layout,
  DashboardUploadsActions by parts.uploads {

  constructor(
    surveyRepository: SurveyRepository,
    organizationRepository: OrganizationRepository,
    authRepository: AuthRepository,
    mutationRepository: MutationRepository,
    createSurveyUseCase: CreateSurveyUseCase,
    syncMutationsUseCase: SyncMutationsUseCase,
    dispatcher: CoroutineDispatcher = ViewModelDispatcher,
    /** Organization libraries, whose Purpose Packs the Create survey dialog offers. */
    libraryRepository: LibraryRepository? = null,
    resolveLibraryUseCase: ResolveLibraryUseCase,
    /** Activity records (e.g. receipts) waiting to upload, shown on the `Uploads` screen. */
    impactEventRepository: ImpactEventRepository? = null,
    /** The active survey's editor draft: dataset schemas and concept links for export profiles. */
    surveyEditorRepository: SurveyEditorRepository? = null,
    exportSurveyData: ExportSurveyDataUseCase,
    /** Lazy-loads remote entity table tiles, details, and full export rows on the web console. */
    entityTableRepository: EntityTableRepository? = null,
  ) : this(
    DashboardStore(
        scope = viewModelScopeOn(dispatcher),
        surveyRepository = surveyRepository,
        organizationRepository = organizationRepository,
        authRepository = authRepository,
        mutationRepository = mutationRepository,
        libraryRepository = libraryRepository,
        resolveLibraryUseCase = resolveLibraryUseCase,
        impactEventRepository = impactEventRepository,
        surveyEditorRepository = surveyEditorRepository,
        exportSurveyData = exportSurveyData,
        entityTableRepository = entityTableRepository,
      )
      .let { core ->
        val exports = DashboardExportHandler(core)
        val surveys =
          DashboardSurveyHandler(
            core,
            surveyRepository = surveyRepository,
            createSurveyUseCase = createSurveyUseCase,
          )
        val layout = DashboardLayoutHandler(core)
        val uploads = DashboardUploadsHandler(core, syncMutationsUseCase = syncMutationsUseCase)
        DashboardParts(core, exports, surveys, layout, uploads)
      }
  )

  /** Outcomes of dashboard actions that the app shell applies outside this slice. */
  val events: Flow<DashboardEvent>
    get() = parts.core.events

  val uiState: StateFlow<DashboardUiState>
    get() = parts.core.uiState

  /** Returns session state to its defaults (used by the workbench's Reset). */
  fun reset() = parts.core.reset()

  /**
   * Follows a map feature selection made on the map or in a list: clears the layer selection,
   * returns the details pane to the properties, switches the bottom table to the feature's dataset,
   * and shows the details panel.
   */
  fun onEntitySelected(entityId: String?) = parts.layout.onEntitySelected(entityId)

  /**
   * Follows a submission being opened for inspection: clears the layer selection, shows the
   * submissions pane (closing the submission returns to the feature's submissions list), switches
   * the bottom table to [tableDatasetId] when given, expands the right-hand panel, and docks the
   * bottom data table.
   */
  fun onSubmissionOpened(tableDatasetId: String? = null) =
    parts.layout.onSubmissionOpened(tableDatasetId)

  /**
   * Follows a data collection form opening in the right-hand panel: expands it, auto-collapses the
   * left-hand panel, and replaces the bottom data table with a collapsed Analyze imagery sheet.
   */
  fun onFormOpened() = parts.layout.onFormOpened()

  /**
   * Follows the active data collection form closing or completing: restores the normal bottom data
   * table and restores the left-hand panel if it was open before starting data collection.
   */
  fun onFormClosed() = parts.layout.onFormClosed()

  /** Clears the layer selection when the active survey changes outside this slice. */
  fun clearLayerSelection() = parts.layout.clearLayerSelection()
}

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
package org.openforis.collectone.web.ui.surveyeditor.dataset

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key as eventKey
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.PropertyType
import org.openforis.collectone.app.domain.model.editor.derivation.RuntimeEntityRows
import org.openforis.collectone.app.domain.model.editor.derivation.SurveyEditorDerivation
import org.openforis.collectone.app.ui.common.displayMessage
import org.openforis.collectone.web.domain.model.PagedEntityTableCache
import org.openforis.collectone.web.ui.surveyeditor.DatasetActions
import org.openforis.collectone.web.ui.surveyeditor.FormDatasetLinkActions
import org.openforis.collectone.web.ui.surveyeditor.PlotReviewActions
import org.openforis.collectone.web.ui.surveyeditor.SamplePlotActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyDatasetsUiState
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorActions
import org.openforis.collectone.web.ui.surveyeditor.SurveyEditorUiState
import org.openforis.collectone.web.ui.surveyeditor.SurveyNavigationActions
import org.openforis.collectone.web.ui.surveyeditor.layermap.InteractiveLayerMapCard
import org.openforis.collectone.web.ui.surveyeditor.toDatasetsUiState
import org.openforis.collectone.web.ui.text.resolve

private fun buildDatasetTableColumns(
  dataset: EntityDataset,
  remotePropertyKeys: List<String>,
): List<DatasetTableColumn> {
  val remoteKeySet = remotePropertyKeys.toSet()
  val declaredColumns =
    dataset.properties.map { prop ->
      val runtimeKey =
        when {
          prop.name in remoteKeySet -> prop.name
          prop.label in remoteKeySet -> prop.label
          else -> prop.name
        }
      DatasetTableColumn(property = prop, runtimeKey = runtimeKey, isRemoteOnly = false)
    }
  if (remotePropertyKeys.isEmpty()) return declaredColumns
  val covered = HashSet<String>(declaredColumns.size * 2)
  declaredColumns.forEach {
    covered += it.property.name
    covered += it.runtimeKey
    covered += it.property.label
  }
  covered += dataset.keyProperty
  covered += dataset.labelProperty
  val extras =
    remotePropertyKeys
      .filterNot { key ->
        key in SurveyEditorDerivation.NON_PROPERTY_KEYS ||
          key in covered ||
          RuntimeEntityRows.propertyName(key) in covered ||
          (dataset.keyProperty != SurveyEditorDerivation.ID_PROPERTY &&
            key == SurveyEditorDerivation.ID_PROPERTY)
      }
      .map { key ->
        DatasetTableColumn(
          property = EntityProperty(name = key, label = key, type = PropertyType.TEXT),
          runtimeKey = key,
          isRemoteOnly = true,
        )
      }
  return declaredColumns + extras
}

@Composable
private fun rememberDatasetTableCache(
  isMap: Boolean,
  surveyId: String,
  datasetId: String,
  tableRepo: org.openforis.collectone.app.domain.repository.EntityTableRepository?,
): PagedEntityTableCache? {
  val lazyRepo = tableRepo?.takeIf { isMap && it.isLazyLoadingEnabled }
  val hasIds = surveyId.isNotBlank() && datasetId.isNotBlank()
  val tableCache =
    remember(surveyId, datasetId, lazyRepo, hasIds) {
      if (lazyRepo != null && hasIds) {
        PagedEntityTableCache(surveyId = surveyId, datasetId = datasetId, repository = lazyRepo)
      } else {
        null
      }
    }
  DisposableEffect(tableCache) { onDispose { tableCache?.clear() } }
  LaunchedEffect(tableCache) { tableCache?.ensureSchemaLoaded(this) }
  return tableCache
}

/**
 * Entity editor for a Map layer (map preview + feature table + style) or a Data table (spreadsheet
 * of rows). Both share the schema (properties) and dataset settings panel.
 */
@Composable
fun EntityDatasetEditor(
  uiState: SurveyEditorUiState,
  actions: SurveyEditorActions,
  dataset: EntityDataset,
  showHeader: Boolean = true,
  undoRedoGeneration: Int = 0,
) =
  EntityDatasetEditor(
    uiState = uiState.toDatasetsUiState(),
    dataset = dataset,
    datasetActions = actions,
    samplePlotActions = actions,
    plotReviewActions = actions,
    formDatasetLinkActions = actions,
    navigationActions = actions,
    showHeader = showHeader,
    undoRedoGeneration = undoRedoGeneration,
  )

@Composable
fun EntityDatasetEditor(
  uiState: SurveyDatasetsUiState,
  dataset: EntityDataset,
  datasetActions: DatasetActions,
  samplePlotActions: SamplePlotActions,
  plotReviewActions: PlotReviewActions,
  formDatasetLinkActions: FormDatasetLinkActions,
  navigationActions: SurveyNavigationActions,
  /**
   * Whether to render the inline [DatasetHeader] above the editor body. Set to `false` when the
   * enclosing host (such as the Survey editor) renders the dataset's title, undo/redo, issues, and
   * overflow menu in its own consolidated top header bar.
   */
  showHeader: Boolean = true,
  /** Incremented by the host whenever a hoisted undo/redo action runs, to clear cached edits. */
  undoRedoGeneration: Int = 0,
) {
  var selectedRow by remember { mutableStateOf<String?>(null) }
  val generationError = uiState.generationError(dataset.key)?.resolve()
  val issues =
    uiState.datasetIssues(dataset).map { DatasetIssueText(it.displayMessage(), it.rowKey) } +
      listOfNotNull(generationError?.let { DatasetIssueText(it, rowKey = null) })
  val isMap = dataset.kind == DatasetKind.MAP_LAYER
  val surveyId = uiState.surveyId.ifBlank { uiState.details.surveyId }
  val tableCache =
    rememberDatasetTableCache(
      isMap = isMap,
      surveyId = surveyId,
      datasetId = dataset.id,
      tableRepo = datasetActions.tableRepository(),
    )
  LaunchedEffect(undoRedoGeneration) {
    if (undoRedoGeneration > 0) tableCache?.clearLocalOverrides()
  }
  val remoteSchema by (tableCache?.schema?.collectAsState() ?: remember { mutableStateOf(null) })
  val tableColumns =
    remember(dataset.properties, dataset.keyProperty, dataset.labelProperty, remoteSchema) {
      buildDatasetTableColumns(dataset, remoteSchema?.propertyKeys.orEmpty())
    }
  val extraRemoteColumns =
    remember(tableColumns) { tableColumns.filter { it.isRemoteOnly }.map { it.property } }
  val canUndo = uiState.canUndoDataset(dataset.key)
  val canRedo = uiState.canRedoDataset(dataset.key)
  val onUndo =
    rememberDatasetUndoRedoAction(canUndo, tableCache) { datasetActions.undoDataset(dataset.key) }
  val onRedo =
    rememberDatasetUndoRedoAction(canRedo, tableCache) { datasetActions.redoDataset(dataset.key) }

  NavigationBackHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = selectedRow != null,
    onBackCompleted = { selectedRow = null },
  )

  Column(modifier = Modifier.fillMaxSize().datasetUndoRedoShortcuts(onUndo, onRedo)) {
    if (showHeader) {
      DatasetHeader(
        uiState = uiState,
        actions = datasetActions,
        dataset = dataset,
        issueCount = issues.size,
        totalPropertyCount = tableColumns.size,
        canUndo = canUndo,
        canRedo = canRedo,
        onUndo = onUndo,
        onRedo = onRedo,
      )
    }
    DatasetEditorBody(
      uiState = uiState,
      actions =
        DatasetEditorActions(
          dataset = datasetActions,
          samplePlot = samplePlotActions,
          plotReview = plotReviewActions,
          formDatasetLink = formDatasetLinkActions,
          navigation = navigationActions,
        ),
      content =
        DatasetEditorContent(
          dataset = dataset,
          isMap = isMap,
          tableColumns = tableColumns,
          extraRemoteColumns = extraRemoteColumns,
          tableCache = tableCache,
          issues = issues,
        ),
      selectedRow = selectedRow,
      onSelectRow = { selectedRow = it },
    )
  }
}

private fun rememberDatasetUndoRedoAction(
  enabled: Boolean,
  tableCache: PagedEntityTableCache?,
  action: () -> Unit,
): () -> Unit = {
  if (enabled) {
    tableCache?.clearLocalOverrides()
    action()
  }
}

private data class DatasetEditorActions(
  val dataset: DatasetActions,
  val samplePlot: SamplePlotActions,
  val plotReview: PlotReviewActions,
  val formDatasetLink: FormDatasetLinkActions,
  val navigation: SurveyNavigationActions,
)

private data class DatasetEditorContent(
  val dataset: EntityDataset,
  val isMap: Boolean,
  val tableColumns: List<DatasetTableColumn>,
  val extraRemoteColumns: List<EntityProperty>,
  val tableCache: PagedEntityTableCache?,
  val issues: List<DatasetIssueText>,
)

@Composable
private fun DatasetEditorBody(
  uiState: SurveyDatasetsUiState,
  actions: DatasetEditorActions,
  content: DatasetEditorContent,
  selectedRow: String?,
  onSelectRow: (String?) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxSize().padding(16.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Column(
      modifier = Modifier.weight(1f).fillMaxHeight(),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      if (content.isMap) {
        InteractiveLayerMapCard(
          editor = actions.dataset,
          dataset = content.dataset,
          selectedRow = selectedRow,
          onSelectRow = onSelectRow,
          modifier = Modifier.fillMaxWidth().weight(1.4f),
          backdropPolygons = uiState.details.surveyArea?.parts.orEmpty(),
          geometryEditable = !content.dataset.isGenerated && !uiState.isReadOnly,
        )
      }
      RowsTableCard(
        uiState = uiState,
        actions = actions.dataset,
        dataset = content.dataset,
        tableColumns = content.tableColumns,
        tableCache = content.tableCache,
        issues = content.issues,
        selectedRow = selectedRow,
        onSelectRow = onSelectRow,
        modifier = Modifier.fillMaxWidth().weight(1f),
      )
    }
    DatasetSettingsPanel(
      uiState = uiState,
      datasetActions = actions.dataset,
      samplePlotActions = actions.samplePlot,
      plotReviewActions = actions.plotReview,
      formDatasetLinkActions = actions.formDatasetLink,
      navigationActions = actions.navigation,
      dataset = content.dataset,
      extraRemoteProperties = content.extraRemoteColumns,
      modifier = Modifier.width(380.dp).fillMaxHeight(),
    )
  }
}

private fun Modifier.datasetUndoRedoShortcuts(onUndo: () -> Unit, onRedo: () -> Unit): Modifier =
  onPreviewKeyEvent { event ->
    if (event.type != KeyEventType.KeyDown || (!event.isCtrlPressed && !event.isMetaPressed)) {
      return@onPreviewKeyEvent false
    }
    when {
      event.eventKey == Key.Z && event.isShiftPressed -> {
        onRedo()
        true
      }
      event.eventKey == Key.Z && !event.isShiftPressed -> {
        onUndo()
        true
      }
      event.eventKey == Key.Y && !event.isShiftPressed -> {
        onRedo()
        true
      }
      else -> false
    }
  }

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
package org.openforis.collectone.web.ui.surveyeditor

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.editor.DatasetIssue
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.model.editor.plotreview.PlotReviewOptions
import org.openforis.collectone.app.domain.model.editor.plotreview.PlotReviewWorkflow
import org.openforis.collectone.app.domain.repository.EntityTableRepository
import org.openforis.collectone.app.domain.repository.SettingsRepository
import org.openforis.collectone.app.domain.validation.EntityDatasetValidator
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.core.sampling.SampleEstimate
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.web.domain.model.editor.DataTableImportPlan
import org.openforis.collectone.web.domain.model.editor.DataTableImportPreview
import org.openforis.collectone.web.domain.model.editor.DatasetPropertyRename
import org.openforis.collectone.web.domain.model.editor.DateOrder
import org.openforis.collectone.web.domain.model.editor.DraftSampleGenerationResult
import org.openforis.collectone.web.domain.model.editor.MapLayerImportPlan
import org.openforis.collectone.web.domain.model.editor.MapLayerImportPreview
import org.openforis.collectone.web.domain.model.editor.SampleGenerationProgress
import org.openforis.collectone.web.domain.model.editor.SamplePlotLayers
import org.openforis.collectone.web.domain.model.editor.SamplingAreaResult
import org.openforis.collectone.web.domain.model.editor.SamplingAreas
import org.openforis.collectone.web.domain.model.editor.SurveyDraftDatasets
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.web.domain.model.editor.SurveyUndoRedoStack
import org.openforis.collectone.web.domain.model.editor.withCell
import org.openforis.collectone.web.domain.model.editor.withNewProperty
import org.openforis.collectone.web.domain.model.editor.withNewRow
import org.openforis.collectone.web.domain.model.editor.withNewSeed
import org.openforis.collectone.web.domain.model.editor.withRowGeometry
import org.openforis.collectone.web.domain.model.editor.withSampleDesign
import org.openforis.collectone.web.domain.model.editor.withoutProperty
import org.openforis.collectone.web.domain.model.editor.withoutRow
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.web.domain.usecase.DraftSamplePlotGenerator
import org.openforis.collectone.web.domain.usecase.GenerateSamplePlotsUseCase
import org.openforis.collectone.web.ui.surveyeditor.sampling.SampleGenerationOutcome
import org.openforis.collectone.web.ui.text.EditorDefaultNames
import org.openforis.collectone.web.ui.text.EditorText
import org.openforis.collectone.web.ui.text.loadEditorDefaultNames

/** Screen state of the Survey editor's Map layers, Data tables, and Sample plots panes. */
data class SurveyDatasetsUiState(
  val surveyId: String = "",
  val details: SurveyDetails = SurveyDetails(surveyId = "", title = "", description = ""),
  val forms: List<SurveyEditorForm> = emptyList(),
  val datasets: List<EntityDataset> = emptyList(),
  val submissionCountByDatasetId: Map<String, Int> = emptyMap(),
  val lifecycleState: SurveyLifecycleState = SurveyLifecycleState.PUBLISHED,
  val generation: SampleGenerationProgress? = null,
  val generationErrors: Map<String, EditorText> = emptyMap(),
  val lazyLoadedProperties: Boolean = false,
  val datasetUndoRedo: Map<String, SurveyUndoRedoStack> = emptyMap(),
) {
  val isReadOnly: Boolean
    get() =
      lifecycleState == SurveyLifecycleState.CLOSED ||
        lifecycleState == SurveyLifecycleState.ARCHIVED

  val mapLayers: List<EntityDataset>
    get() = datasets.filter { it.kind == DatasetKind.MAP_LAYER }

  val dataTables: List<EntityDataset>
    get() = datasets.filter { it.kind == DatasetKind.DATA_TABLE }

  fun form(key: String): SurveyEditorForm? = forms.firstOrNull { it.key == key }

  fun dataset(key: String): EntityDataset? = datasets.firstOrNull { it.key == key }

  private val datasetIssuesByKey: Map<String, List<DatasetIssue>> by lazy {
    val allIds = datasets.map { it.id }
    datasets.associate {
      it.key to EntityDatasetValidator.validate(it, allIds, lazyLoadedProperties)
    }
  }

  fun datasetIssues(dataset: EntityDataset): List<DatasetIssue> =
    datasetIssuesByKey[dataset.key]?.takeIf { dataset(dataset.key) === dataset }
      ?: EntityDatasetValidator.validate(dataset, datasets.map { it.id }, lazyLoadedProperties)

  fun canUndoDataset(key: String): Boolean = !isReadOnly && datasetUndoRedo[key]?.canUndo == true

  fun canRedoDataset(key: String): Boolean = !isReadOnly && datasetUndoRedo[key]?.canRedo == true

  fun datasetIssueCount(dataset: EntityDataset): Int =
    datasetIssues(dataset).size + if (dataset.key in generationErrors) 1 else 0

  fun formsUpdating(dataset: EntityDataset): List<SurveyEditorForm> = forms.filter {
    val saveTo = it.form.saveTo
    saveTo.mode == SaveToMode.UPDATE && saveTo.targetDatasetId == dataset.id
  }

  val strataLayers: List<EntityDataset>
    get() = mapLayers.filter {
      it.geometryType == GeometryType.POLYGON &&
        !it.isGenerated &&
        it.linkedFormKey == null &&
        formsUpdating(it).isEmpty() &&
        it.rows.isNotEmpty()
    }

  val canGenerateSamplePlots: Boolean
    get() = !details.surveyArea?.parts.isNullOrEmpty() || strataLayers.isNotEmpty()

  fun generationError(key: String): EditorText? = generationErrors[key]

  fun submissionsReferencing(dataset: EntityDataset): Int =
    submissionCountByDatasetId[dataset.id] ?: 0

  fun regenerateBlockedReason(dataset: EntityDataset): EditorText? {
    if (dataset.generator?.lastRun == null) return null
    val n = submissionsReferencing(dataset)
    if (n == 0) return null
    return regenerateBlockedText(n)
  }

  internal val asDraft: SurveyEditorDraft
    get() =
      SurveyEditorDraft(
        details = details,
        sharing = SharingSettings(ownerEmail = ""),
        forms = forms,
        datasets = datasets,
      )
}

/** ViewModel for Map layers, Data tables, Sample plots, and Plot review over [draftEditing]. */
class SurveyDatasetsViewModel(
  private val draftEditing: SurveyDraftEditingRepository,
  internal val sampleGenerator: DraftSamplePlotGenerator,
  private val generateSamplePlots: GenerateSamplePlotsUseCase = GenerateSamplePlotsUseCase(),
  private val entityTableRepository: EntityTableRepository? = null,
  settingsRepository: SettingsRepository? = null,
  loadDefaultNames: suspend (String) -> EditorDefaultNames = ::loadEditorDefaultNames,
  internal val coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
) : ViewModel(coroutineScope), DatasetActions, SamplePlotActions, PlotReviewActions {

  private val defaultNames =
    observeDefaultNames(settingsRepository, loadDefaultNames)
      .stateIn(coroutineScope, SharingStarted.Eagerly, EditorDefaultNames.ENGLISH)

  val uiState: StateFlow<SurveyDatasetsUiState> =
    combine(
        draftEditing.activeSurvey,
        draftEditing.session.distinctUntilChanged { old, new ->
          old.copy(forms = new.forms) == new
        },
      ) { active, editing ->
        val draft = editing.draft(active)
        SurveyDatasetsUiState(
          surveyId = active.surveyId,
          details = draft.details,
          forms = draft.forms,
          datasets = draft.datasets,
          submissionCountByDatasetId = active.submissionCounts,
          lifecycleState = active.survey?.state ?: SurveyLifecycleState.PUBLISHED,
          generation = editing.generation,
          generationErrors = editing.generationErrors.mapValues { (_, err) -> err.toEditorText() },
          lazyLoadedProperties = entityTableRepository != null,
          datasetUndoRedo = editing.datasetUndoRedo,
        )
      }
      .stateIn(coroutineScope, SharingStarted.Eagerly, SurveyDatasetsUiState())

  override fun tableRepository(): EntityTableRepository? = entityTableRepository

  override fun addDataset(kind: DatasetKind) =
    draftEditing.editWith(defaultNames.value) {
      val names = this.defaultNames
      val (updated, key) = SurveyDraftDatasets.addBlank(toDraft(), kind, names.dataset(kind))
      setDraft(updated)
      section = SurveyEditorSection.Dataset(key)
    }

  override fun deleteDataset(key: String) =
    draftEditing.editWith(defaultNames.value) {
      val dataset = dataset(key) ?: return@editWith
      val siblings = datasets.filter { it.kind == dataset.kind }
      val index = siblings.indexOf(dataset)
      setDraft(SurveyDraftDatasets.delete(toDraft(), key))
      val remaining = siblings.filterNot { it.key == key }
      section =
        remaining.getOrNull(index.coerceAtMost(remaining.lastIndex))?.let {
          SurveyEditorSection.Dataset(it.key)
        } ?: SurveyEditorSection.Details
    }

  override fun updateDataset(key: String, transform: (EntityDataset) -> EntityDataset) =
    draftEditing.editForDatasetWith(key, defaultNames.value) { updateDataset(key, transform) }

  override fun moveDataset(key: String, toIndex: Int) =
    draftEditing.editWith(defaultNames.value) {
      setDraft(SurveyDraftDatasets.move(toDraft(), key, toIndex))
    }

  override fun addProperty(key: String) =
    draftEditing.editForDatasetWith(key, defaultNames.value) {
      updateDataset(key) { it.withNewProperty(defaultNames.property) }
    }

  override fun updateProperty(key: String, index: Int, property: EntityProperty) =
    draftEditing.editForDatasetWith(key, defaultNames.value) {
      val updated = DatasetPropertyRename.apply(toDraft(), key, index, property)
      forms = updated.forms
      datasets = updated.datasets
    }

  override fun removeProperty(key: String, index: Int) =
    updateDataset(key) { it.withoutProperty(index) }

  override fun addRow(key: String, at: LatLng?, geometry: List<LatLng>?): String {
    var rowKey = ""
    draftEditing.editForDatasetWith(key, defaultNames.value) {
      rowKey = newKey("r")
      updateDataset(key) { it.withNewRow(rowKey, at, geometry) }
    }
    return rowKey
  }

  override fun updateCell(key: String, rowKey: String, property: String, value: String) =
    updateDataset(key) { it.withCell(rowKey, property, value) }

  override fun updateGeometry(key: String, rowKey: String, geometry: List<LatLng>) =
    updateDataset(key) { it.withRowGeometry(rowKey, geometry) }

  override fun removeRow(key: String, rowKey: String) = updateDataset(key) { it.withoutRow(rowKey) }

  override fun undoDataset(key: String) {
    draftEditing.rewindDataset(key, toUndo = true)
  }

  override fun redoDataset(key: String) {
    draftEditing.rewindDataset(key, toUndo = false)
  }

  override fun importMapLayer(plan: MapLayerImportPlan, selectAfterImport: Boolean): String {
    var datasetKey = ""
    draftEditing.editWith(defaultNames.value) {
      val (updated, key) = SurveyDraftDatasets.importMapLayer(toDraft(), plan)
      setDraft(updated)
      datasetKey = key
      if (selectAfterImport) {
        section = SurveyEditorSection.Dataset(key)
      }
    }
    return datasetKey
  }

  override fun importDataTable(plan: DataTableImportPlan): String {
    var datasetKey = ""
    draftEditing.editWith(defaultNames.value) {
      val (updated, key) = SurveyDraftDatasets.importDataTable(toDraft(), plan)
      setDraft(updated)
      datasetKey = key
      section = SurveyEditorSection.Dataset(key)
    }
    return datasetKey
  }

  override fun previewDataTableImport(
    fileName: String,
    text: String,
    dateOrder: DateOrder,
  ): DataTableImportPreview = DataTableImportPreview.of(fileName, text, dateOrder)

  override fun previewMapLayerImport(fileName: String, text: String): MapLayerImportPreview =
    MapLayerImportPreview.of(fileName, text)

  override fun addSamplePlotsLayer(): String {
    var key = ""
    draftEditing.editWith(defaultNames.value) {
      val (updated, layerKey) = SamplePlotLayers.newLayer(toDraft())
      setDraft(updated)
      key = layerKey
      section = SurveyEditorSection.Dataset(layerKey)
    }
    return key
  }

  override fun updateSampleDesign(
    key: String,
    transform: (SampleDesignConfig) -> SampleDesignConfig,
  ) =
    draftEditing.editWith(defaultNames.value) {
      updateDataset(key) { it.withSampleDesign(transform) }
    }

  override fun rerollSeed(key: String) = updateSampleDesign(key) { it.withNewSeed() }

  override fun samplingArea(config: SampleDesignConfig): SamplingAreaResult {
    val draft = draftEditing.draft
    return SamplingAreas.samplingArea(config, draft.details.surveyArea, draft.datasets)
  }

  override fun strataIds(config: SampleDesignConfig): List<String> =
    SamplingAreas.strataIds(config, draftEditing.draft.datasets)

  override fun estimateSample(key: String): SampleEstimate? {
    val draft = draftEditing.draft
    val dataset = draft.datasets.firstOrNull { it.key == key } ?: return null
    return generateSamplePlots.estimate(dataset, draft.details.surveyArea, draft.datasets)
  }

  override fun isDesignStale(dataset: EntityDataset): Boolean =
    sampleGenerator.isDesignStale(dataset)

  override fun generateSamplePlots(datasetKey: String) {
    coroutineScope.launch { generateSample(datasetKey) }
  }

  override fun cancelGeneration() = sampleGenerator.cancel()

  override fun updatePlotReview(datasetKey: String, options: PlotReviewOptions) = editPlotReview {
    PlotReviewWorkflow.apply(it, datasetKey, options)
  }

  override fun removePlotReview(datasetKey: String) = editPlotReview {
    PlotReviewWorkflow.remove(it, datasetKey)
  }

  private fun editPlotReview(transform: (SurveyEditorDraft) -> SurveyEditorDraft) {
    draftEditing.editWith(defaultNames.value) {
      val after = transform(toDraft())
      forms = after.forms
      datasets = after.datasets
      nextId = after.nextKeyId
    }
  }
}

/** Cancels this ViewModel's coroutine scope when used outside a ViewModelStore. */
fun SurveyDatasetsViewModel.close() = coroutineScope.cancel()

fun SurveyDatasetsViewModel.currentInputHash(dataset: EntityDataset): String? =
  sampleGenerator.currentInputHash(dataset)

suspend fun SurveyDatasetsViewModel.generateSample(datasetKey: String): SampleGenerationOutcome =
  when (val result = sampleGenerator.generate(datasetKey)) {
    is DraftSampleGenerationResult.Generated -> SampleGenerationOutcome.Generated(result.plotCount)
    DraftSampleGenerationResult.Cancelled -> SampleGenerationOutcome.Cancelled
    is DraftSampleGenerationResult.Failed ->
      SampleGenerationOutcome.Failed(result.failure.toEditorText())
    is DraftSampleGenerationResult.Blocked ->
      SampleGenerationOutcome.Blocked(regenerateBlockedText(result.submissions))
  }

suspend fun SurveyDatasetsViewModel.regenerateSample(datasetKey: String): SampleGenerationOutcome =
  generateSample(datasetKey)

internal fun SurveyEditorUiState.toDatasetsUiState(): SurveyDatasetsUiState =
  SurveyDatasetsUiState(
    surveyId = survey.surveyId,
    details = details,
    forms = forms,
    datasets = datasets,
    submissionCountByDatasetId = survey.submissionCountByDatasetId,
    lifecycleState = survey.lifecycleState,
    generation = sampling.generation,
    generationErrors = sampling.generationErrors,
    lazyLoadedProperties = context.lazyLoadedProperties,
    datasetUndoRedo = session.datasetUndoRedo,
  )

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
package org.openforis.collectone.web.domain.usecase

import org.openforis.collectone.app.domain.exporter.toEditorDataset
import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorFieldMapping
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.app.domain.model.editor.FormIds
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.LayerStyle
import org.openforis.collectone.app.domain.model.editor.PropertyType
import org.openforis.collectone.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.app.domain.model.editor.SamplePlotProperties
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.SaveToRules
import org.openforis.collectone.app.domain.model.editor.SubPlotMode
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.model.editor.SurveyFormTemplates
import org.openforis.collectone.app.domain.model.editor.TemplateOrigin
import org.openforis.collectone.app.domain.model.editor.derivation.SurveyEditorDerivation
import org.openforis.collectone.app.domain.model.editor.plotreview.PlotReviewOptions
import org.openforis.collectone.app.domain.model.editor.plotreview.PlotReviewWorkflow
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.domain.model.library.FormTemplate
import org.openforis.collectone.app.domain.usecase.ResolvedLibrary
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod

/** Result of synchronizing the wizard's working draft with selected purpose packs and mode. */
data class WizardDraftSyncResult(
  val draft: SurveyEditorDraft,
  val seededFormKeys: Set<String>,
)

/**
 * Pure domain transformations that configure and synchronize a [SurveyEditorDraft] as the user
 * progresses through the 6-step Survey Creation Wizard.
 */
class ConfigureWizardSurveyDraftUseCase {
  /**
   * Clones forms, map layer schemas, survey area, languages, and purpose/program selections from
   * [sourceDraft] into [targetDraft] without copying collected feature rows.
   */
  fun copyStructureFromSource(
    targetDraft: SurveyEditorDraft,
    sourceDraft: SurveyEditorDraft,
  ): SurveyEditorDraft {
    val copiedDatasets =
      sourceDraft.datasets.map { dataset ->
        dataset.copy(
          rows = emptyList(),
          generator = dataset.generator?.copy(lastRun = null),
        )
      }
    val copiedForms =
      sourceDraft.forms.map { entry ->
        entry.copy(form = entry.form.copy(formId = FormIds.newFormId()))
      }
    return targetDraft.copy(
      details =
        targetDraft.details.copy(
          defaultLanguage = sourceDraft.details.defaultLanguage,
          supportedLanguages = sourceDraft.details.supportedLanguages,
          surveyArea = sourceDraft.details.surveyArea ?: targetDraft.details.surveyArea,
          imagerySourceIds =
            (targetDraft.details.imagerySourceIds + sourceDraft.details.imagerySourceIds)
              .distinct(),
          purposeIds = (targetDraft.details.purposeIds + sourceDraft.details.purposeIds).distinct(),
          otherPurpose =
            sourceDraft.details.otherPurpose.ifBlank { targetDraft.details.otherPurpose },
          programIds = (targetDraft.details.programIds + sourceDraft.details.programIds).distinct(),
        ),
      forms = copiedForms,
      datasets = copiedDatasets,
      nextKeyId = maxOf(targetDraft.nextKeyId, sourceDraft.nextKeyId + 10),
    )
  }

  /**
   * Ensures [current] has a primary `MAP_LAYER` and a primary `EditorForm` configured according to
   * the selected Purpose Packs, [effectiveMode], and [mapFeatureSource], plus one Form (with its
   * own linked dataset) for each additional template of the selected Purpose Packs.
   */
  fun synchronizePrimaryLayerAndForms(
    current: SurveyEditorDraft,
    library: ResolvedLibrary,
    startMethod: WizardStartMethod,
    effectiveMode: SurveyCollectionMode,
    mapFeatureSource: WizardMapFeatureSource,
    isGeometryTypeOverridden: Boolean = false,
    isEudrPlotsUnderFourHaConfirmed: Boolean = false,
    hasPurposeSelectionChanged: Boolean = false,
    previousSeededFormKeys: Set<String> = emptySet(),
    /** Starter template chosen per selected purpose (others use their default). */
    starterTemplateIds: Map<String, String> = emptyMap(),
  ): WizardDraftSyncResult {
    val state =
      DraftSyncState(
        current = current,
        datasets = current.datasets,
        forms = current.forms,
        nextId = current.nextKeyId,
        seededFormKeys = previousSeededFormKeys,
        effectiveMode = effectiveMode,
        mapFeatureSource = mapFeatureSource,
        startMethod = startMethod,
      )
    val defaultGeomKind =
      SurveyWizardRules.defaultGeometryType(
        purposeIds = current.details.purposeIds,
        mapFeatureSource = mapFeatureSource,
        eudrPlotsUnderFourHaConfirmed = isEudrPlotsUnderFourHaConfirmed,
        starterTemplateIds = starterTemplateIds,
      )
    val extraTemplates =
      if (hasPurposeSelectionChanged && startMethod == WizardStartMethod.FROM_SCRATCH) {
        seedPurposeTemplates(state, library, previousSeededFormKeys, starterTemplateIds)
      } else {
        emptyList()
      }
    ensurePrimaryMapLayer(
      state = state,
      defaultGeomKind = defaultGeomKind,
      hasPurposeSelectionChanged = hasPurposeSelectionChanged,
      isGeometryTypeOverridden = isGeometryTypeOverridden,
    )
    ensureInitialFormAndExtraTemplates(state, extraTemplates)
    val activeLayer = state.datasets.first { it.kind == DatasetKind.MAP_LAYER }
    configureFormsForLayer(state, activeLayer)
    syncPrimaryLayerWithForm(state, activeLayer)
    return WizardDraftSyncResult(
      draft =
        current.copy(forms = state.forms, datasets = state.datasets, nextKeyId = state.nextId),
      seededFormKeys = state.seededFormKeys,
    )
  }

  private fun seedPurposeTemplates(
    state: DraftSyncState,
    library: ResolvedLibrary,
    previousSeededFormKeys: Set<String>,
    starterTemplateIds: Map<String, String>,
  ): List<FormTemplate> {
    val nonOtherIds =
      state.current.details.purposeIds.filter { it != SurveyWizardRules.OTHER_PURPOSE_ID }
    val templates = library.templatesForPurposes(nonOtherIds, starterTemplateIds)
    val primaryEntry = state.forms.firstOrNull()
    val staleKeys = previousSeededFormKeys - setOfNotNull(primaryEntry?.key)
    state.forms = state.forms.filterNot { it.key in staleKeys }
    state.datasets =
      state.datasets.filterNot { d -> d.linkedFormKey?.let { it in staleKeys } == true }
    if (templates.isEmpty()) {
      if (primaryEntry != null && primaryEntry.key in previousSeededFormKeys) {
        state.forms = state.forms.drop(1)
      }
      state.seededFormKeys = emptySet()
      return emptyList()
    }
    val language = state.current.details.defaultLanguage.ifBlank { "en" }
    val primaryTemplate = templates.first()
    val baseTitle =
      primaryTemplate.title
        .get(language)
        .ifBlank { primaryTemplate.form.title }
        .ifBlank { "Site assessment" }
    val questions = sanitizeChoiceDatasets(primaryTemplate.form.questions, state.datasets)
    val existingFormKey = primaryEntry?.key ?: state.newKey("f")
    val seededForm =
      primaryTemplate.form.copy(
        formId = primaryEntry?.form?.formId ?: FormIds.newFormId(),
        title = baseTitle,
        questions = questions,
        saveTo = EditorSaveTo(),
        templateOrigin = TemplateOrigin.of(primaryTemplate),
      )
    state.forms = listOf(SurveyEditorForm(existingFormKey, seededForm)) + state.forms.drop(1)
    state.seededFormKeys = setOf(existingFormKey)
    state.newlySeededFormKeys = state.newlySeededFormKeys + existingFormKey
    return templates.drop(1)
  }

  private fun sanitizeChoiceDatasets(
    questions: List<EditorQuestion>,
    datasets: List<EntityDataset>,
  ): List<EditorQuestion> = questions.map { q ->
    if (q.choiceDatasetId != null && datasets.none { it.id == q.choiceDatasetId }) {
      q.copy(
        choiceDatasetId = null,
        choiceSource = ChoiceSource.MANUAL,
        allowAddEntity = false,
      )
    } else {
      q
    }
  }

  private fun ensurePrimaryMapLayer(
    state: DraftSyncState,
    defaultGeomKind: GeometryType,
    hasPurposeSelectionChanged: Boolean,
    isGeometryTypeOverridden: Boolean,
  ) {
    val defaultSubPlot = SurveyWizardRules.defaultSubPlotMode(state.current.details.purposeIds)
    val existing = state.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER }
    if (existing == null) {
      val created = createPrimaryMapLayer(state, defaultSubPlot, defaultGeomKind)
      state.datasets = listOf(created) + state.datasets
      return
    }
    val updated =
      updatePrimaryMapLayer(
        existing = existing,
        state = state,
        defaultSubPlot = defaultSubPlot,
        defaultGeomKind = defaultGeomKind,
        hasPurposeSelectionChanged = hasPurposeSelectionChanged,
        isGeometryTypeOverridden = isGeometryTypeOverridden,
      )
    if (updated !== existing) {
      state.datasets = state.datasets.map { if (it.key == updated.key) updated else it }
    }
  }

  private fun createPrimaryMapLayer(
    state: DraftSyncState,
    defaultSubPlot: SubPlotMode,
    defaultGeomKind: GeometryType,
  ): EntityDataset {
    val layerTitle =
      when (state.mapFeatureSource) {
        WizardMapFeatureSource.SAMPLE_PLOTS -> WizardDraftEdits.DEFAULT_SAMPLE_PLOTS_LAYER_NAME
        else -> state.current.details.title.ifBlank { "" }
      }
    val layerKey = state.newKey("d")
    return if (state.mapFeatureSource == WizardMapFeatureSource.SAMPLE_PLOTS) {
      WizardStarterContent.samplePlotsLayer(
        layerKey,
        layerTitle,
        state.datasets,
        defaultSubPlot,
        state.effectiveMode,
      )
    } else {
      WizardStarterContent.surveySitesLayer(
        layerKey,
        layerTitle,
        state.datasets,
        defaultGeomKind,
        state.effectiveMode,
      )
    }
  }

  private fun updatePrimaryMapLayer(
    existing: EntityDataset,
    state: DraftSyncState,
    defaultSubPlot: SubPlotMode,
    defaultGeomKind: GeometryType,
    hasPurposeSelectionChanged: Boolean,
    isGeometryTypeOverridden: Boolean,
  ): EntityDataset {
    val isSamplePlots = state.mapFeatureSource == WizardMapFeatureSource.SAMPLE_PLOTS
    return when {
      isSamplePlots && !existing.isGenerated -> {
        val design = SampleDesignConfig(subPlot = defaultSubPlot)
        existing.copy(
          displayName =
            if (existing.displayName.isBlank() || existing.displayName == existing.id) {
              WizardDraftEdits.DEFAULT_SAMPLE_PLOTS_LAYER_NAME
            } else {
              existing.displayName
            },
          description = "Sample plots generated from a statistical sample design.",
          geometryType = design.geometryType,
          keyProperty = SamplePlotProperties.PLOT_ID,
          labelProperty = SamplePlotProperties.PLOT_ID,
          fieldCreationEnabled = false,
          linkedFormKey = null,
          properties = SamplePlotProperties.schema,
          style = LayerStyle(colorHex = "#F9A825", fillOpacity = 0.15),
          rows = emptyList(),
          generator = design,
        )
      }
      isSamplePlots && hasPurposeSelectionChanged && existing.isGeneratedButNotRun ->
        existing.copy(generator = existing.generator?.copy(subPlot = defaultSubPlot))
      !isSamplePlots && existing.isGenerated ->
        existing.copy(
          displayName = state.current.details.title.ifBlank { "" },
          geometryType = defaultGeomKind,
          keyProperty = "id",
          labelProperty = "id",
          fieldCreationEnabled = true,
          properties = listOf(EntityProperty("id", "ID", PropertyType.TEXT, required = true)),
          rows = emptyList(),
          generator = null,
        )
      !existing.isGenerated -> {
        val updatedName =
          existing.displayName.ifBlank { state.current.details.title.ifBlank { "" } }
        val updatedGeom = if (!isGeometryTypeOverridden) defaultGeomKind else existing.geometryType
        if (updatedName != existing.displayName || updatedGeom != existing.geometryType) {
          existing.copy(displayName = updatedName, geometryType = updatedGeom)
        } else {
          existing
        }
      }
      else -> existing
    }
  }

  private fun ensureInitialFormAndExtraTemplates(
    state: DraftSyncState,
    extraTemplates: List<FormTemplate>,
  ) {
    if (state.forms.isEmpty()) {
      val formKey = state.newKey("f")
      val formId = FormIds.newFormId()
      val formTitle =
        when (state.effectiveMode) {
          SurveyCollectionMode.VISUAL_CLASSIFICATION -> "Plot interpretation"
          else -> state.current.details.title.ifBlank { "Site assessment" }
        }
      val baseForm = WizardStarterContent.form(formId, formTitle, state.effectiveMode)
      state.forms = listOf(SurveyEditorForm(formKey, baseForm))
      state.newlySeededFormKeys = state.newlySeededFormKeys + formKey
    }
    if (extraTemplates.isEmpty()) return
    var seeded =
      state.current.copy(forms = state.forms, datasets = state.datasets, nextKeyId = state.nextId)
    extraTemplates.forEach { template ->
      val (next, formKey) = SurveyFormTemplates.addTemplate(seeded, template)
      seeded = next
      state.seededFormKeys = state.seededFormKeys + formKey
      state.newlySeededFormKeys = state.newlySeededFormKeys + formKey
    }
    state.forms = seeded.forms
    state.datasets = seeded.datasets
    state.nextId = seeded.nextKeyId
  }

  private fun configureFormsForLayer(state: DraftSyncState, activeLayer: EntityDataset) {
    val usesUpdateMode =
      state.mapFeatureSource == WizardMapFeatureSource.SAMPLE_PLOTS ||
        state.mapFeatureSource == WizardMapFeatureSource.IMPORT_FILE ||
        state.effectiveMode.defaultSaveToMode == SaveToMode.UPDATE
    // Plot review decides where its Forms are available, what they save, and their status rules.
    val reviewFormKeys =
      PlotReviewWorkflow.setup(
          state.current.copy(forms = state.forms, datasets = state.datasets),
          activeLayer.key,
        )
        .let { setOfNotNull(it.deskFormKey, it.fieldFormKey) }

    state.forms =
      state.forms.mapIndexed { index, entry ->
        if (entry.key in reviewFormKeys) return@mapIndexed entry
        configureFormEntry(state, entry, index == 0, usesUpdateMode, activeLayer)
      }
  }

  private fun configureFormEntry(
    state: DraftSyncState,
    entry: SurveyEditorForm,
    isPrimary: Boolean,
    usesUpdateMode: Boolean,
    activeLayer: EntityDataset,
  ): SurveyEditorForm {
    val isNewlySeeded = entry.key in state.newlySeededFormKeys
    var updatedForm =
      if (isNewlySeeded) entry.form.copy(availability = state.effectiveMode.formAvailability)
      else entry.form
    val needsInitialGeometry =
      isPrimary && !usesUpdateMode && state.startMethod == WizardStartMethod.FROM_SCRATCH
    if (needsInitialGeometry && !updatedForm.hasGeometry) {
      updatedForm = prependGeometryQuestion(state, updatedForm, activeLayer.geometryType)
    }
    if (isNewlySeeded && updatedForm.availability.includesWeb) {
      updatedForm = widenWebGeometryCapture(updatedForm)
    }
    if (isPrimary) {
      updatedForm = configurePrimarySaveTo(updatedForm, usesUpdateMode, activeLayer)
    }
    return entry.copy(form = updatedForm)
  }

  private fun prependGeometryQuestion(
    state: DraftSyncState,
    form: EditorForm,
    geometryType: GeometryType,
  ): EditorForm {
    val geomType =
      when (geometryType) {
        GeometryType.POINT -> EditorQuestionType.LOCATION
        GeometryType.LINE_STRING -> EditorQuestionType.LINE
        GeometryType.POLYGON -> EditorQuestionType.POLYGON
      }
    val geomLabel =
      when (geometryType) {
        GeometryType.POLYGON -> "Record plot boundary"
        GeometryType.LINE_STRING -> "Record transect line"
        GeometryType.POINT -> "Record site location"
      }
    val geomQuestion =
      EditorQuestion(
        key = state.newKey("q"),
        name = "location",
        type = geomType,
        label = geomLabel,
        required = true,
        capture =
          if (form.availability.includesWeb) GeometryCapture.GPS_OR_MAP
          else state.effectiveMode.defaultGeometryCapture,
      )
    return form.copy(questions = listOf(geomQuestion) + form.questions)
  }

  private fun widenWebGeometryCapture(form: EditorForm): EditorForm =
    form.copy(
      questions =
        form.questions.map { q ->
          if (q.type.isGeometry && q.capture == GeometryCapture.GPS_ONLY) {
            q.copy(capture = GeometryCapture.GPS_OR_MAP)
          } else {
            q
          }
        }
    )

  private fun configurePrimarySaveTo(
    form: EditorForm,
    usesUpdateMode: Boolean,
    activeLayer: EntityDataset,
  ): EditorForm {
    if (!usesUpdateMode) {
      return form.copy(saveTo = form.saveTo.copy(mode = SaveToMode.CREATE))
    }
    val geometryKey = form.primaryGeometryQuestion?.key
    val mappings =
      SaveToRules.savableQuestions(form).mapNotNull { q ->
        val property =
          when {
            q.key == geometryKey ->
              if (activeLayer.isGenerated) null else SaveToRules.GEOMETRY_PROPERTY
            q.type.isGeometry -> null
            else -> q.name
          }
        property?.let { EditorFieldMapping(q.key, it) }
      }
    return form.copy(
      saveTo =
        EditorSaveTo(
          mode = SaveToMode.UPDATE,
          targetDatasetId = activeLayer.id,
          mappings = mappings,
        )
    )
  }

  private fun syncPrimaryLayerWithForm(state: DraftSyncState, activeLayer: EntityDataset) {
    val firstForm = state.forms.first()
    state.datasets =
      state.datasets.map { d ->
        if (d.key != activeLayer.key) d
        else if (firstForm.form.saveTo.mode == SaveToMode.CREATE && !d.isGenerated) {
          FormDatasetLinks.syncedWithForm(
              d.copy(
                linkedFormKey = firstForm.key,
                fieldCreationEnabled = state.effectiveMode.defaultFieldCreationEnabled,
              ),
              firstForm.form,
            )
            .copy(
              kind = DatasetKind.MAP_LAYER,
              geometryType =
                if (firstForm.form.hasGeometry) FormDatasetLinks.geometryTypeFor(firstForm.form)
                else activeLayer.geometryType,
            )
        } else {
          val withMapped = SurveyEditorDerivation.withMappedProperties(d, firstForm.form)
          withMapped.copy(
            kind = DatasetKind.MAP_LAYER,
            linkedFormKey = null,
            fieldCreationEnabled = state.effectiveMode.defaultFieldCreationEnabled,
          )
        }
      }
    state.datasets = SaveToRules.inheritConcepts(firstForm.form, firstForm.key, state.datasets)
    state.forms =
      state.forms.map { entry ->
        val catalog = state.datasets.map { it.toEditorDataset(entry.key, state.forms) }
        if (entry.form.openInGoogleEarth && !entry.form.canOpenInGoogleEarth(catalog)) {
          entry.copy(form = entry.form.copy(openInGoogleEarth = false))
        } else {
          entry
        }
      }
  }

  private class DraftSyncState(
    val current: SurveyEditorDraft,
    var datasets: List<EntityDataset>,
    var forms: List<SurveyEditorForm>,
    var nextId: Int,
    var seededFormKeys: Set<String>,
    val effectiveMode: SurveyCollectionMode,
    val mapFeatureSource: WizardMapFeatureSource,
    val startMethod: WizardStartMethod,
  ) {
    var newlySeededFormKeys: Set<String> = emptySet()

    fun newKey(prefix: String): String = "$prefix${nextId++}"
  }

  /**
   * The key of [draft]'s primary Map layer and its review options while field validation of its
   * sample plots is on, else `null`.
   */
  fun activePlotReview(draft: SurveyEditorDraft): Pair<String, PlotReviewOptions>? {
    val layer = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return null
    val options = PlotReviewWorkflow.setup(draft, layer.key).options
    return if (options.fieldValidation) layer.key to options else null
  }

  /**
   * [draft] without the plot review of layer [layerKey]. The Form the review adopted as its desk
   * check stays, available where collection mode [effectiveMode] makes Forms available.
   */
  fun withoutPlotReview(
    draft: SurveyEditorDraft,
    layerKey: String,
    effectiveMode: SurveyCollectionMode,
  ): SurveyEditorDraft {
    val deskKey = PlotReviewWorkflow.setup(draft, layerKey).deskFormKey
    val removed = PlotReviewWorkflow.remove(draft, layerKey)
    return if (deskKey == null) {
      removed
    } else {
      removed.copy(
        forms =
          removed.forms.map { entry ->
            if (entry.key == deskKey) {
              entry.copy(form = entry.form.copy(availability = effectiveMode.formAvailability))
            } else {
              entry
            }
          }
      )
    }
  }

  /** [draft] without Forms and datasets, as before a Form is imported into it. */
  fun clearedForImport(draft: SurveyEditorDraft): SurveyEditorDraft =
    draft.copy(forms = emptyList(), datasets = emptyList())

  /** [draft] with [plots], the sample plots of an imported project, as its only dataset. */
  fun withImportedPlots(draft: SurveyEditorDraft, plots: EntityDataset): SurveyEditorDraft =
    draft.copy(datasets = listOf(plots))
}

/** Whether this layer has a sample design whose plots haven't been generated yet. */
private val EntityDataset.isGeneratedButNotRun: Boolean
  get() = isGenerated && generator?.lastRun == null

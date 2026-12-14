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

import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorFieldMapping
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.app.domain.model.editor.FormIds
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.SaveToRules
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.model.editor.SurveyFormTemplates
import org.openforis.collectone.app.domain.model.editor.TemplateOrigin
import org.openforis.collectone.app.domain.model.editor.derivation.SurveyEditorDerivation
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.domain.model.library.FormTemplate
import org.openforis.collectone.app.domain.usecase.ResolvedLibrary
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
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
    val copiedDatasets = sourceDraft.datasets.map { dataset -> dataset.copy(rows = emptyList()) }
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
    isGeometryTypeOverridden: Boolean,
  ) {
    val existing = state.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER }
    if (existing == null) {
      val created = createPrimaryMapLayer(state, defaultGeomKind)
      state.datasets = listOf(created) + state.datasets
      return
    }
    val updated =
      updatePrimaryMapLayer(
        existing = existing,
        state = state,
        defaultGeomKind = defaultGeomKind,
        isGeometryTypeOverridden = isGeometryTypeOverridden,
      )
    if (updated !== existing) {
      state.datasets = state.datasets.map { if (it.key == updated.key) updated else it }
    }
  }

  private fun createPrimaryMapLayer(
    state: DraftSyncState,
    defaultGeomKind: GeometryType,
  ): EntityDataset {
    val layerTitle = state.current.details.title.ifBlank { "" }
    val layerKey = state.newKey("d")
    return WizardStarterContent.surveySitesLayer(
      layerKey,
      layerTitle,
      state.datasets,
      defaultGeomKind,
      state.effectiveMode,
    )
  }

  private fun updatePrimaryMapLayer(
    existing: EntityDataset,
    state: DraftSyncState,
    defaultGeomKind: GeometryType,
    isGeometryTypeOverridden: Boolean,
  ): EntityDataset {
    val updatedName = existing.displayName.ifBlank { state.current.details.title.ifBlank { "" } }
    val updatedGeom = if (!isGeometryTypeOverridden) defaultGeomKind else existing.geometryType
    return if (updatedName != existing.displayName || updatedGeom != existing.geometryType) {
      existing.copy(displayName = updatedName, geometryType = updatedGeom)
    } else {
      existing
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
      state.mapFeatureSource == WizardMapFeatureSource.IMPORT_FILE ||
        state.effectiveMode.defaultSaveToMode == SaveToMode.UPDATE

    state.forms =
      state.forms.mapIndexed { index, entry ->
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
            q.key == geometryKey -> SaveToRules.GEOMETRY_PROPERTY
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
        else if (firstForm.form.saveTo.mode == SaveToMode.CREATE) {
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
}

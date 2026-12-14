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
import org.openforis.collectone.app.domain.model.editor.derivation.SurveyEditorDerivation
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod

/**
 * Pure domain transformations that configure and synchronize a [SurveyEditorDraft] as the user
 * progresses through the 5-step Survey Creation Wizard.
 */
class ConfigureWizardSurveyDraftUseCase {
  /**
   * Clones forms, map layer schemas, survey area, and languages from [sourceDraft] into
   * [targetDraft] without copying collected feature rows.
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
        ),
      forms = copiedForms,
      datasets = copiedDatasets,
      nextKeyId = maxOf(targetDraft.nextKeyId, sourceDraft.nextKeyId + 10),
    )
  }

  /**
   * Ensures [current] has a primary `MAP_LAYER` and a primary `EditorForm` configured according to
   * [mapFeatureSource].
   */
  fun synchronizePrimaryLayerAndForms(
    current: SurveyEditorDraft,
    startMethod: WizardStartMethod,
    mapFeatureSource: WizardMapFeatureSource,
    isGeometryTypeOverridden: Boolean = false,
  ): SurveyEditorDraft {
    val state =
      DraftSyncState(
        current = current,
        datasets = current.datasets,
        forms = current.forms,
        nextId = current.nextKeyId,
        mapFeatureSource = mapFeatureSource,
        startMethod = startMethod,
      )
    val defaultGeomKind = GeometryType.POINT
    ensurePrimaryMapLayer(
      state = state,
      defaultGeomKind = defaultGeomKind,
      isGeometryTypeOverridden = isGeometryTypeOverridden,
    )
    ensureInitialForm(state)
    val activeLayer = state.datasets.first { it.kind == DatasetKind.MAP_LAYER }
    configureFormsForLayer(state, activeLayer)
    syncPrimaryLayerWithForm(state, activeLayer)
    return current.copy(forms = state.forms, datasets = state.datasets, nextKeyId = state.nextId)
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
      state.mapFeatureSource == WizardMapFeatureSource.FIELD_FREEFORM,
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

  private fun ensureInitialForm(state: DraftSyncState) {
    if (state.forms.isEmpty()) {
      val formKey = state.newKey("f")
      val formId = FormIds.newFormId()
      val formTitle = state.current.details.title.ifBlank { "Site assessment" }
      val baseForm = WizardStarterContent.form(formId, formTitle)
      state.forms = listOf(SurveyEditorForm(formKey, baseForm))
    }
  }

  private fun configureFormsForLayer(state: DraftSyncState, activeLayer: EntityDataset) {
    val usesUpdateMode = state.mapFeatureSource == WizardMapFeatureSource.IMPORT_FILE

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
    var updatedForm = entry.form
    val needsInitialGeometry =
      isPrimary && !usesUpdateMode && state.startMethod == WizardStartMethod.FROM_SCRATCH
    if (needsInitialGeometry && !updatedForm.hasGeometry) {
      updatedForm = prependGeometryQuestion(state, updatedForm, activeLayer.geometryType)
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
        capture = GeometryCapture.GPS_OR_MAP,
      )
    return form.copy(questions = listOf(geomQuestion) + form.questions)
  }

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
    val fieldCreationEnabled = state.mapFeatureSource == WizardMapFeatureSource.FIELD_FREEFORM
    state.datasets =
      state.datasets.map { d ->
        if (d.key != activeLayer.key) d
        else if (firstForm.form.saveTo.mode == SaveToMode.CREATE) {
          FormDatasetLinks.syncedWithForm(
              d.copy(
                linkedFormKey = firstForm.key,
                fieldCreationEnabled = fieldCreationEnabled,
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
            fieldCreationEnabled = fieldCreationEnabled,
          )
        }
      }
  }

  private class DraftSyncState(
    val current: SurveyEditorDraft,
    var datasets: List<EntityDataset>,
    var forms: List<SurveyEditorForm>,
    var nextId: Int,
    val mapFeatureSource: WizardMapFeatureSource,
    val startMethod: WizardStartMethod,
  ) {
    fun newKey(prefix: String): String = "$prefix${nextId++}"
  }
}

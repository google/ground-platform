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
package org.openforis.collectone.v2.web.data.repository

import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.importer.ImportedForm
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.PlotReviewOptions
import org.openforis.collectone.v2.app.domain.model.editor.PlotReviewWorkflow
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.withDataset
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.web.domain.model.editor.FormEditingState
import org.openforis.collectone.v2.web.domain.model.editor.ImportMatchState
import org.openforis.collectone.v2.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.v2.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.v2.web.domain.model.editor.WizardStartMethod
import org.openforis.collectone.v2.web.domain.usecase.ConfigureWizardSurveyDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.ImportFormIntoDraftUseCase
import org.openforis.collectone.v2.web.domain.usecase.SearchConceptsUseCase
import org.openforis.collectone.v2.web.domain.usecase.SuggestImportConceptMatchesUseCase

/**
 * Seeds and synchronizes the working survey draft in [wizardSession.draftEditing] from the wizard's
 * current choices (copying an existing survey, importing XForms/CEP, applying Purpose Pack
 * templates, and adopting the primary Form for plot review).
 */
internal class WizardDraftSeeder(
  private val wizardSession: WizardSessionRepository,
  private val surveyEditorRepository: SurveyEditorRepository,
  private val configureWizardSurveyDraft: ConfigureWizardSurveyDraftUseCase,
) {
  private val importFormIntoDraft = ImportFormIntoDraftUseCase()
  private val suggestImportConceptMatches =
    SuggestImportConceptMatchesUseCase(SearchConceptsUseCase())

  private val viewModelScope
    get() = wizardSession.scope

  private val session
    get() = wizardSession.session

  private val uiState
    get() = wizardSession.uiState

  fun applyOverviewStartMethodIfNeeded() {
    val s = session.value
    when (s.startMethod) {
      WizardStartMethod.FROM_SCRATCH -> {
        wizardSession.update { it.copy(appliedStartMethod = WizardStartMethod.FROM_SCRATCH) }
      }
      WizardStartMethod.COPY_EXISTING -> {
        val sourceId = s.copySourceSurveyId ?: uiState.value.existingSurveys.firstOrNull()?.id
        if (
          sourceId != null &&
            (s.appliedStartMethod != WizardStartMethod.COPY_EXISTING ||
              s.appliedCopySourceId != sourceId)
        ) {
          viewModelScope.launch {
            val sourceDraft = surveyEditorRepository.getDraft(sourceId)
            wizardSession.replaceWorkingDraft({ current ->
              configureWizardSurveyDraft.copyStructureFromSource(current, sourceDraft)
            })
            wizardSession.update {
              it.copy(
                appliedStartMethod = WizardStartMethod.COPY_EXISTING,
                appliedCopySourceId = sourceId,
                seededPurposeIds = sourceDraft.details.purposeIds.toSet(),
              )
            }
          }
        }
      }
      WizardStartMethod.IMPORT_XFORMS -> {
        val imported = s.importedXForms
        val selectedCep = s.selectedCepProject
        if (
          imported != null &&
            (s.appliedStartMethod != WizardStartMethod.IMPORT_XFORMS ||
              s.appliedImportedXFormsFileName != s.importedXFormsFileName)
        ) {
          wizardSession.replaceWorkingDraft(configureWizardSurveyDraft::clearedForImport)
          val formKey = importFormIntoSession(imported)
          selectedCep?.plotDataset?.let { plotDataset ->
            wizardSession.replaceWorkingDraft({ current ->
              configureWizardSurveyDraft.withImportedPlots(current, plotDataset)
            })
          }
          wizardSession.selectSection(SurveyEditorSection.Form(formKey))
          wizardSession.update {
            it.copy(
              appliedStartMethod = WizardStartMethod.IMPORT_XFORMS,
              appliedImportedXFormsFileName = s.importedXFormsFileName,
            )
          }
        }
      }
    }
  }

  private fun importFormIntoSession(imported: ImportedForm): String {
    val library = uiState.value.library
    var formKey = ""
    wizardSession.editDraftWithSection { before ->
      val (updated, key) =
        importFormIntoDraft(before.draft, imported) { library.concept(it) != null }
      formKey = key
      before.copy(draft = updated, section = SurveyEditorSection.Form(key))
    }
    if (formKey.isNotEmpty()) {
      val form = wizardSession.draft.forms.firstOrNull { it.key == formKey }?.form
      val matches =
        form
          ?.let {
            suggestImportConceptMatches(
                questions = it.questions,
                concepts = library.concepts,
                organizationId = library.organizationId,
                boostedConceptIds = emptySet(),
              )
              .map { match ->
                ImportMatchState(
                  questionKey = match.question.key,
                  concept = match.concept,
                  isStrong = match.isStrong,
                )
              }
          }
          .orEmpty()
      if (matches.isNotEmpty()) {
        wizardSession.draftEditing.update { editing ->
          val current = editing.forms[formKey] ?: FormEditingState()
          editing.copy(forms = editing.forms + (formKey to current.copy(importMatches = matches)))
        }
      }
    }
    return formKey
  }

  fun ensurePrimaryLayerAndForm() {
    val s = session.value
    val library = uiState.value.library
    val currentPurposeIds = wizardSession.draft.details.purposeIds
    val effectiveMode = s.effectiveCollectionMode(currentPurposeIds)
    val hasPurposeSelectionChanged =
      currentPurposeIds.toSet() != s.seededPurposeIds ||
        s.starterTemplateId != s.seededStarterTemplateId
    var seededFormKeys = s.seededFormKeys

    val review = activePlotReview()
    val keepsReview = SurveyWizardRules.offersPlotFieldValidation(s.mapFeatureSource, effectiveMode)
    if (review != null && !keepsReview) {
      wizardSession.replaceWorkingDraft({ removePlotReview(it, review.first, effectiveMode) })
    }

    wizardSession.replaceWorkingDraft({ current ->
      val syncResult =
        configureWizardSurveyDraft.synchronizePrimaryLayerAndForms(
          current = current,
          library = library,
          startMethod = s.startMethod,
          effectiveMode = effectiveMode,
          mapFeatureSource = s.mapFeatureSource,
          isGeometryTypeOverridden = s.isGeometryTypeOverridden,
          isEudrPlotsUnderFourHaConfirmed = s.isEudrPlotsUnderFourHaConfirmed,
          hasPurposeSelectionChanged = hasPurposeSelectionChanged,
          previousSeededFormKeys = s.seededFormKeys,
          starterTemplateIds = starterTemplateIds(currentPurposeIds, s.starterTemplateId),
        )
      seededFormKeys = syncResult.seededFormKeys
      syncResult.draft
    })

    if (hasPurposeSelectionChanged) {
      wizardSession.update {
        it.copy(
          seededPurposeIds = currentPurposeIds.toSet(),
          seededStarterTemplateId = s.starterTemplateId,
          seededFormKeys = seededFormKeys,
        )
      }
    }
    if (review != null && keepsReview) applyPlotReview(review.second)
  }

  private fun activePlotReview(): Pair<String, PlotReviewOptions>? =
    configureWizardSurveyDraft.activePlotReview(wizardSession.draft)

  fun applyPlotReview(options: PlotReviewOptions) {
    val draft = wizardSession.draft
    val layer = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return
    val primaryFormKey = draft.forms.firstOrNull()?.key ?: return
    wizardSession.replaceWorkingDraft({ current ->
      PlotReviewWorkflow.apply(current, layer.key, options, deskFormKey = primaryFormKey)
    })
  }

  fun removePlotReview(
    draft: SurveyEditorDraft,
    layerKey: String,
    effectiveMode: SurveyCollectionMode,
  ): SurveyEditorDraft =
    configureWizardSurveyDraft.withoutPlotReview(draft, layerKey, effectiveMode)

  fun starterTemplateIds(
    purposeIds: List<String>,
    starterTemplateId: String,
  ): Map<String, String> = SurveyWizardRules.starterTemplateIds(purposeIds, starterTemplateId)

  fun updatePrimaryLayerGeometryType(kind: GeometryType) {
    wizardSession.update { it.copy(isGeometryTypeOverridden = true) }
    val draft = wizardSession.draft
    val primary = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return
    wizardSession.editDraft {
      it.withDataset(primary.key) { layer -> layer.copy(geometryType = kind) }
    }
    val primaryForm = draft.forms.firstOrNull() ?: return
    wizardSession.updateForm(primaryForm.key) { form ->
      WizardDraftEdits.withPrimaryGeometryType(form, kind)
    }
  }
}

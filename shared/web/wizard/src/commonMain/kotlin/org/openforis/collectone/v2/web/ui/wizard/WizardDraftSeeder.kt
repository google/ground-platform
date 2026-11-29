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
package org.openforis.collectone.v2.web.ui.wizard

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.PlotReviewOptions
import org.openforis.collectone.v2.app.domain.model.editor.PlotReviewWorkflow
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.v2.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.v2.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.v2.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.v2.web.domain.model.editor.WizardStartMethod
import org.openforis.collectone.v2.web.domain.usecase.ConfigureWizardSurveyDraftUseCase
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorSection
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModel

/**
 * Applies to the working draft what the wizard's choices call for: the Step 1 start method (copy or
 * import), the primary Map layer and the Forms of the selected purposes, and field validation of
 * sample plots.
 */
internal class WizardDraftSeeder(
  private val core: CreateSurveyWizardStore,
  private val surveyEditorRepository: SurveyEditorRepository,
  private val surveyEditor: SurveyEditorViewModel,
  private val configureWizardSurveyDraft: ConfigureWizardSurveyDraftUseCase,
) {
  private val session
    get() = core.session

  private val uiState
    get() = core.uiState

  private val viewModelScope
    get() = core.scope

  /**
   * Materializes the organizer's Step 1 start method (`FROM_SCRATCH`, `COPY_EXISTING`, or
   * `IMPORT_XFORMS`) into the working draft once, tracking the applied source on [session] so
   * navigating back to Step 1 and forward again does not overwrite later edits unless the chosen
   * source survey or imported file actually changed.
   */
  fun applyOverviewStartMethodIfNeeded() {
    val s = session.value
    when (s.startMethod) {
      WizardStartMethod.FROM_SCRATCH -> {
        core.update { it.copy(appliedStartMethod = WizardStartMethod.FROM_SCRATCH) }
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
            surveyEditor.replaceWorkingDraft({ current ->
              configureWizardSurveyDraft.copyStructureFromSource(current, sourceDraft)
            })
            core.update {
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
          // Clear previously auto-seeded forms before importing the selected XForms or CEP file.
          surveyEditor.replaceWorkingDraft({ current ->
            current.copy(forms = emptyList(), datasets = emptyList())
          })
          val formKey = surveyEditor.importForm(imported)
          selectedCep?.plotDataset?.let { plotDataset ->
            surveyEditor.replaceWorkingDraft({ current ->
              current.copy(datasets = listOf(plotDataset))
            })
          }
          surveyEditor.select(SurveyEditorSection.Form(formKey))
          core.update {
            it.copy(
              appliedStartMethod = WizardStartMethod.IMPORT_XFORMS,
              appliedImportedXFormsFileName = s.importedXFormsFileName,
            )
          }
        }
      }
    }
  }

  /**
   * Ensures the working draft has a primary `MAP_LAYER` and a primary `EditorForm` configured
   * according to the selected Purpose Packs and [WizardMapFeatureSource], plus one Form (with its
   * own linked dataset) for each further template of the selected Purpose Packs.
   *
   * Field validation of sample plots (see [setPlotFieldValidation]) carries over: it's set up again
   * on the primary Form when a purpose or starter template replaces it, and removed when the survey
   * no longer uses sample plots for visual interpretation.
   */
  fun ensurePrimaryLayerAndForm() {
    val s = session.value
    val library = uiState.value.library
    val currentPurposeIds = surveyEditor.uiState.value.draft.details.purposeIds
    val effectiveMode = s.effectiveCollectionMode(currentPurposeIds)
    val hasPurposeSelectionChanged =
      currentPurposeIds.toSet() != s.seededPurposeIds ||
        s.starterTemplateId != s.seededStarterTemplateId
    var seededFormKeys = s.seededFormKeys

    val review = activePlotReview()
    val keepsReview = SurveyWizardRules.offersPlotFieldValidation(s.mapFeatureSource, effectiveMode)
    if (review != null && !keepsReview) {
      surveyEditor.replaceWorkingDraft({ removePlotReview(it, review.first, effectiveMode) })
    }

    surveyEditor.replaceWorkingDraft({ current ->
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
      core.update {
        it.copy(
          seededPurposeIds = currentPurposeIds.toSet(),
          seededStarterTemplateId = s.starterTemplateId,
          seededFormKeys = seededFormKeys,
        )
      }
    }
    if (review != null && keepsReview) applyPlotReview(review.second)
  }

  /** The primary layer's key and review options while field validation is on, else `null`. */
  private fun activePlotReview(): Pair<String, PlotReviewOptions>? {
    val draft = surveyEditor.uiState.value.draft
    val layer = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return null
    val options = PlotReviewWorkflow.setup(draft, layer.key).options
    return if (options.fieldValidation) layer.key to options else null
  }

  /** Sets up the review for [options] with the primary Form as its desk check. */
  fun applyPlotReview(options: PlotReviewOptions) {
    val draft = surveyEditor.uiState.value.draft
    val layer = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER } ?: return
    val primaryFormKey = draft.forms.firstOrNull()?.key ?: return
    surveyEditor.replaceWorkingDraft({ current ->
      PlotReviewWorkflow.apply(current, layer.key, options, deskFormKey = primaryFormKey)
    })
  }

  /** Removes plot review from [layerKey] and restores the adopted desk Form's availability. */
  fun removePlotReview(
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

  /** The chosen [starterTemplateId] keyed by the selected purpose in [purposeIds], if any. */
  fun starterTemplateIds(
    purposeIds: List<String>,
    starterTemplateId: String,
  ): Map<String, String> =
    purposeIds
      .firstOrNull()
      ?.takeIf { starterTemplateId.isNotBlank() }
      ?.let {
        mapOf(it to starterTemplateId)
      }
      .orEmpty()
}

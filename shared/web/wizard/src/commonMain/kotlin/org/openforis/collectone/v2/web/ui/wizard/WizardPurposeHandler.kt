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

import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.v2.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.v2.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModels

/** Step 2 (Mode and purpose): collection mode, purposes, programs, and starter template. */
internal class WizardPurposeHandler(
  private val core: CreateSurveyWizardStore,
  private val mapFeaturesHandler: WizardMapFeaturesHandler,
  private val seederHandler: WizardDraftSeeder,
  private val surveyEditor: SurveyEditorViewModels,
) : WizardPurposeActions {
  private val session
    get() = core.session

  private val uiState
    get() = core.uiState

  private fun ensurePrimaryLayerAndForm() = seederHandler.ensurePrimaryLayerAndForm()

  private fun starterTemplateIds(
    purposeIds: List<String>,
    starterTemplateId: String,
  ): Map<String, String> = seederHandler.starterTemplateIds(purposeIds, starterTemplateId)

  private fun updatePrimaryLayerGeometryType(kind: GeometryType) =
    mapFeaturesHandler.updatePrimaryLayerGeometryType(kind)

  override fun selectCollectionMode(mode: SurveyCollectionMode) {
    core.update {
      it.copy(
        collectionMode = mode,
        mapFeatureSource = mode.defaultFeatureSource,
        isMapFeatureSourceOverridden = true,
      )
    }
  }

  override fun togglePurposePack(packId: String) {
    val details = surveyEditor.uiState.value.draft.details
    // A new purpose starts with its default (first) starter template, which presets the programs.
    val selection =
      SurveyWizardRules.purposeSelection(packId, details.purposeIds, uiState.value.library)
    val newPurposeIds = selection.purposeIds
    val alreadySelected = newPurposeIds.isEmpty()
    surveyEditor.updateDetails {
      it.copy(purposeIds = newPurposeIds, programIds = selection.programIds)
    }
    core.update {
      it.copy(pendingStarterTemplateId = null, starterTemplateId = selection.starterTemplateId)
    }
    core.update { current ->
      val (nextSource, nextMode) =
        SurveyWizardRules.sourceAndModeFor(
          newPurposeIds,
          isOverridden = current.isMapFeatureSourceOverridden,
          source = current.mapFeatureSource,
          mode = current.collectionMode,
        )
      current.copy(
        mapFeatureSource = nextSource,
        collectionMode = nextMode,
        isGeometryTypeOverridden = false,
      )
    }
    if (
      !alreadySelected &&
        packId == SurveyWizardRules.EUDR_PURPOSE_ID &&
        !session.value.isEudrPlotsUnderFourHaConfirmed
    ) {
      updatePrimaryLayerGeometryType(GeometryType.POLYGON)
    }
    if (surveyEditor.uiState.value.draft.datasets.any { it.kind == DatasetKind.MAP_LAYER }) {
      ensurePrimaryLayerAndForm()
    }
  }

  override fun updateOtherPurpose(text: String) {
    surveyEditor.updateOtherPurpose(text)
  }

  override fun toggleProgram(programId: String) {
    surveyEditor.toggleProgram(programId)
  }

  override fun selectStarterTemplate(starterTemplateId: String) {
    if (starterTemplateId == session.value.starterTemplateId) return
    if (haveSeededFormsBeenEdited()) {
      core.update { it.copy(pendingStarterTemplateId = starterTemplateId) }
    } else {
      applyStarterTemplate(starterTemplateId, replaceForms = true)
    }
  }

  override fun resolveStarterTemplateChange(replaceForms: Boolean?) {
    val pending = session.value.pendingStarterTemplateId ?: return
    core.update { it.copy(pendingStarterTemplateId = null) }
    if (replaceForms != null) applyStarterTemplate(pending, replaceForms)
  }

  /**
   * Chooses starter template [starterTemplateId], presetting its programs, and either re-seeds the
   * Forms from its templates ([replaceForms]) or keeps the current ones.
   */
  private fun applyStarterTemplate(starterTemplateId: String, replaceForms: Boolean) {
    val details = surveyEditor.uiState.value.draft.details
    val pack = details.purposeIds.firstNotNullOfOrNull(uiState.value.library::purposePack) ?: return
    val starter = pack.starterTemplate(starterTemplateId)
    surveyEditor.updateDetails { d -> d.copy(programIds = starter.programIds) }
    core.update { it.copy(starterTemplateId = starterTemplateId) }
    if (!replaceForms) {
      // Treat the kept Forms as seeded for the new template, so they aren't replaced later.
      core.update { it.copy(seededStarterTemplateId = starterTemplateId) }
      return
    }
    if (
      SurveyWizardRules.requiresEudrPolygonGuardrail(
        details.purposeIds,
        starterTemplateIds(details.purposeIds, starterTemplateId),
      ) && !session.value.isEudrPlotsUnderFourHaConfirmed
    ) {
      updatePrimaryLayerGeometryType(GeometryType.POLYGON)
    }
    if (surveyEditor.uiState.value.draft.datasets.any { it.kind == DatasetKind.MAP_LAYER }) {
      ensurePrimaryLayerAndForm()
    }
  }

  /**
   * Whether any Form seeded from the purpose's templates was edited (its template origin is marked
   * modified) or removed since seeding.
   */
  private fun haveSeededFormsBeenEdited(): Boolean =
    WizardDraftEdits.haveSeededFormsBeenEdited(
      surveyEditor.uiState.value.draft,
      session.value.seededFormKeys,
    )
}

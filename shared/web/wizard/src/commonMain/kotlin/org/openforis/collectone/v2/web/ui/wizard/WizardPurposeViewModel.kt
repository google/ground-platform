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

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.withProgramToggled
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.map.GeometryType
import org.openforis.collectone.v2.web.data.repository.WizardDraftSeeder
import org.openforis.collectone.v2.web.data.repository.WizardSessionRepository
import org.openforis.collectone.v2.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.v2.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.v2.web.domain.model.editor.WizardDraftEdits

/**
 * Step 2 (Mode and purpose) ViewModel: collection mode, purposes, programs, and starter template.
 */
class WizardPurposeViewModel
internal constructor(
  private val wizardSession: WizardSessionRepository,
  private val seeder: WizardDraftSeeder,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), WizardPurposeActions {
  private val session
    get() = wizardSession.session

  private val uiState
    get() = wizardSession.uiState

  override fun selectCollectionMode(mode: SurveyCollectionMode) {
    wizardSession.update {
      it.copy(
        collectionMode = mode,
        mapFeatureSource = mode.defaultFeatureSource,
        isMapFeatureSourceOverridden = true,
      )
    }
  }

  override fun togglePurposePack(packId: String) {
    val details = wizardSession.draft.details
    // A new purpose starts with its default (first) starter template, which presets the programs.
    val selection =
      SurveyWizardRules.purposeSelection(packId, details.purposeIds, uiState.value.library)
    val newPurposeIds = selection.purposeIds
    val alreadySelected = newPurposeIds.isEmpty()
    wizardSession.editDraft {
      it.copy(
        details = it.details.copy(purposeIds = newPurposeIds, programIds = selection.programIds)
      )
    }
    wizardSession.update {
      it.copy(pendingStarterTemplateId = null, starterTemplateId = selection.starterTemplateId)
    }
    wizardSession.update { current ->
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
      seeder.updatePrimaryLayerGeometryType(GeometryType.POLYGON)
    }
    if (wizardSession.draft.datasets.any { it.kind == DatasetKind.MAP_LAYER }) {
      seeder.ensurePrimaryLayerAndForm()
    }
  }

  override fun updateOtherPurpose(text: String) {
    wizardSession.editDraft { it.copy(details = it.details.copy(otherPurpose = text)) }
  }

  override fun toggleProgram(programId: String) {
    wizardSession.editDraft { it.copy(details = it.details.withProgramToggled(programId)) }
  }

  override fun selectStarterTemplate(starterTemplateId: String) {
    if (starterTemplateId == session.value.starterTemplateId) return
    if (haveSeededFormsBeenEdited()) {
      wizardSession.update { it.copy(pendingStarterTemplateId = starterTemplateId) }
    } else {
      applyStarterTemplate(starterTemplateId, replaceForms = true)
    }
  }

  override fun resolveStarterTemplateChange(replaceForms: Boolean?) {
    val pending = session.value.pendingStarterTemplateId ?: return
    wizardSession.update { it.copy(pendingStarterTemplateId = null) }
    if (replaceForms != null) applyStarterTemplate(pending, replaceForms)
  }

  private fun applyStarterTemplate(starterTemplateId: String, replaceForms: Boolean) {
    val details = wizardSession.draft.details
    val pack = details.purposeIds.firstNotNullOfOrNull(uiState.value.library::purposePack) ?: return
    val starter = pack.starterTemplate(starterTemplateId)
    wizardSession.editDraft { it.copy(details = it.details.copy(programIds = starter.programIds)) }
    wizardSession.update { it.copy(starterTemplateId = starterTemplateId) }
    if (!replaceForms) {
      wizardSession.update { it.copy(seededStarterTemplateId = starterTemplateId) }
      return
    }
    if (
      SurveyWizardRules.requiresEudrPolygonGuardrail(
        details.purposeIds,
        seeder.starterTemplateIds(details.purposeIds, starterTemplateId),
      ) && !session.value.isEudrPlotsUnderFourHaConfirmed
    ) {
      seeder.updatePrimaryLayerGeometryType(GeometryType.POLYGON)
    }
    if (wizardSession.draft.datasets.any { it.kind == DatasetKind.MAP_LAYER }) {
      seeder.ensurePrimaryLayerAndForm()
    }
  }

  private fun haveSeededFormsBeenEdited(): Boolean =
    WizardDraftEdits.haveSeededFormsBeenEdited(
      wizardSession.draft,
      session.value.seededFormKeys,
    )
}

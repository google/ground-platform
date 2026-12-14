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
package org.openforis.collectone.web.data.repository

import kotlinx.coroutines.flow.update
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.withDataset
import org.openforis.collectone.app.domain.repository.SurveyEditorRepository
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod
import org.openforis.collectone.web.domain.usecase.ConfigureWizardSurveyDraftUseCase

/**
 * Seeds and synchronizes the working survey draft in [wizardSession.draftEditing] from the wizard's
 * current choices (copying an existing survey and configuring the primary map layer and form).
 */
internal class WizardDraftSeeder(
  private val wizardSession: WizardSessionRepository,
  private val surveyEditorRepository: SurveyEditorRepository,
  private val configureWizardSurveyDraft: ConfigureWizardSurveyDraftUseCase,
) {

  private val session
    get() = wizardSession.session

  private val uiState
    get() = wizardSession.uiState

  suspend fun applyOverviewStartMethodIfNeeded() {
    val s = session.value
    when (s.start.startMethod) {
      WizardStartMethod.FROM_SCRATCH -> {
        wizardSession.update {
          it.copy(start = it.start.copy(appliedStartMethod = WizardStartMethod.FROM_SCRATCH))
        }
      }
      WizardStartMethod.COPY_EXISTING -> {
        val sourceId =
          s.start.copySourceSurveyId ?: uiState.value.overview.existingSurveys.firstOrNull()?.id
        if (
          sourceId != null &&
            (s.start.appliedStartMethod != WizardStartMethod.COPY_EXISTING ||
              s.start.appliedCopySourceId != sourceId)
        ) {
          val sourceDraft = surveyEditorRepository.getDraft(sourceId)
          wizardSession.replaceWorkingDraft({ current ->
            configureWizardSurveyDraft.copyStructureFromSource(current, sourceDraft)
          })
          wizardSession.update {
            it.copy(
              start =
                it.start.copy(
                  appliedStartMethod = WizardStartMethod.COPY_EXISTING,
                  appliedCopySourceId = sourceId,
                )
            )
          }
        }
      }
    }
  }

  fun ensurePrimaryLayerAndForm() {
    val s = session.value
    wizardSession.replaceWorkingDraft({ current ->
      configureWizardSurveyDraft.synchronizePrimaryLayerAndForms(
        current = current,
        startMethod = s.start.startMethod,
        mapFeatureSource = s.mapFeatures.mapFeatureSource,
        isGeometryTypeOverridden = s.mapFeatures.isGeometryTypeOverridden,
      )
    })
  }

  fun updatePrimaryLayerGeometryType(kind: GeometryType) {
    wizardSession.update {
      it.copy(mapFeatures = it.mapFeatures.copy(isGeometryTypeOverridden = true))
    }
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

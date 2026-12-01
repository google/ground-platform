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
import org.openforis.collectone.v2.app.domain.importer.ImportedForm
import org.openforis.collectone.v2.app.domain.importer.idm.CollectEarthProjectImport
import org.openforis.collectone.v2.app.ui.text.toUiText
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.web.data.repository.WizardSessionRepository
import org.openforis.collectone.v2.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.v2.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.v2.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.v2.web.domain.model.editor.WizardStartMethod
import org.openforis.collectone.v2.web.domain.usecase.ImportWizardFormUseCase
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_import_parse_failed

/** Step 1 (Overview) ViewModel: title, description, organization, and how the survey starts. */
class WizardOverviewViewModel
internal constructor(
  private val wizardSession: WizardSessionRepository,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), WizardOverviewActions {
  /** Reads the file a survey is started from. */
  private val importWizardForm = ImportWizardFormUseCase()

  private val session
    get() = wizardSession.session

  override fun updateTitle(title: String) {
    wizardSession.update { it.copy(title = title, showOverviewValidationErrors = true) }
    wizardSession.editDraft { it.copy(details = it.details.copy(title = title)) }
  }

  override fun updateDescription(description: String) {
    wizardSession.editDraft { it.copy(details = it.details.copy(description = description)) }
  }

  override fun selectOrganization(organizationId: String?) {
    wizardSession.cancelDefaultOrganizationJob()
    wizardSession.update { it.copy(isOrganizationChosen = true) }
    wizardSession.applyOrganization(organizationId)
  }

  override fun selectStartMethod(method: WizardStartMethod) {
    wizardSession.update { it.copy(startMethod = method, importErrorMessage = null) }
  }

  override fun selectCopySourceSurvey(surveyId: String?) {
    wizardSession.update { it.copy(copySourceSurveyId = surveyId) }
  }

  override fun importXFormsXml(fileName: String, xmlText: String) {
    val availability = session.value.collectionMode.formAvailability
    when (val result = importWizardForm(fileName, xmlText, availability)) {
      is ImportWizardFormUseCase.Result.CollectEarthProjects -> {
        val firstProject = result.projects.first()
        wizardSession.update {
          it.copy(
            importedCepProjects = result.projects,
            selectedCepProject = firstProject,
          )
        }
        applySelectedCepProject(firstProject)
      }
      ImportWizardFormUseCase.Result.Unreadable ->
        wizardSession.update {
          it.copy(
            importedXFormsFileName = fileName,
            importedXForms = null,
            importedCepProjects = emptyList(),
            selectedCepProject = null,
            importErrorMessage = Res.string.wizard_import_parse_failed.toUiText(fileName),
          )
        }
      is ImportWizardFormUseCase.Result.Form -> applyImportedForm(fileName, result.imported)
    }
  }

  private fun applyImportedForm(fileName: String, imported: ImportedForm) {
    val shouldUpdateTitle = wizardSession.draft.details.title.isBlank()
    wizardSession.update {
      it.copy(
        title = if (shouldUpdateTitle) imported.form.title else it.title,
        importedXFormsFileName = fileName,
        importedXForms = imported,
        importedCepProjects = emptyList(),
        selectedCepProject = null,
        importErrorMessage = null,
      )
    }
    if (shouldUpdateTitle) {
      wizardSession.editDraft { it.copy(details = it.details.copy(title = imported.form.title)) }
    }
  }

  override fun selectImportedCepProject(fileName: String) {
    val project =
      session.value.importedCepProjects.firstOrNull { it.fileName == fileName } ?: return
    applySelectedCepProject(project)
  }

  private fun applySelectedCepProject(project: CollectEarthProjectImport) {
    val hasPlotGrid = project.plotDataset != null
    wizardSession.update {
      it.copy(
        title = project.projectTitle,
        importedXFormsFileName = project.fileName,
        importedXForms = project.importedForm,
        selectedCepProject = project,
        importErrorMessage = null,
        collectionMode =
          if (hasPlotGrid) SurveyCollectionMode.VISUAL_CLASSIFICATION else it.collectionMode,
        mapFeatureSource =
          if (hasPlotGrid) WizardMapFeatureSource.IMPORT_FILE else it.mapFeatureSource,
        isMapFeatureSourceOverridden = hasPlotGrid || it.isMapFeatureSourceOverridden,
        isGeometryTypeOverridden = hasPlotGrid || it.isGeometryTypeOverridden,
        appliedImportedXFormsFileName = null,
      )
    }
    wizardSession.editDraft {
      it.copy(details = WizardDraftEdits.withCepProject(it.details, project))
    }
  }

  override fun clearImportedXForms() {
    wizardSession.update {
      it.copy(
        importedXFormsFileName = null,
        importedXForms = null,
        importedCepProjects = emptyList(),
        selectedCepProject = null,
        importErrorMessage = null,
      )
    }
  }
}

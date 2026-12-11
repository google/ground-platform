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
package org.openforis.collectone.web.ui.wizard

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import org.openforis.collectone.app.domain.importer.ImportedForm
import org.openforis.collectone.app.domain.importer.idm.CollectEarthProjectImport
import org.openforis.collectone.app.ui.text.toUiText
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.data.repository.WizardSessionRepository
import org.openforis.collectone.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod
import org.openforis.collectone.web.domain.usecase.ImportWizardFormUseCase
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_import_parse_failed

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
    wizardSession.update {
      it.copy(
        start = it.start.copy(title = title),
        validation = it.validation.copy(showOverviewValidationErrors = true),
      )
    }
    wizardSession.editDraft { it.copy(details = it.details.copy(title = title)) }
  }

  override fun updateDescription(description: String) {
    wizardSession.editDraft { it.copy(details = it.details.copy(description = description)) }
  }

  override fun selectOrganization(organizationId: String?) {
    wizardSession.cancelDefaultOrganizationJob()
    wizardSession.update { it.copy(start = it.start.copy(isOrganizationChosen = true)) }
    wizardSession.applyOrganization(organizationId)
  }

  override fun selectStartMethod(method: WizardStartMethod) {
    wizardSession.update {
      it.copy(
        start = it.start.copy(startMethod = method),
        progress = it.progress.copy(importErrorMessage = null),
      )
    }
  }

  override fun selectCopySourceSurvey(surveyId: String?) {
    wizardSession.update { it.copy(start = it.start.copy(copySourceSurveyId = surveyId)) }
  }

  override fun importXFormsXml(fileName: String, xmlText: String) {
    val availability = session.value.purpose.collectionMode.formAvailability
    when (val result = importWizardForm(fileName, xmlText, availability)) {
      is ImportWizardFormUseCase.Result.CollectEarthProjects -> {
        val firstProject = result.projects.first()
        wizardSession.update {
          it.copy(
            start =
              it.start.copy(
                importedCepProjects = result.projects,
                selectedCepProject = firstProject,
              )
          )
        }
        applySelectedCepProject(firstProject)
      }
      ImportWizardFormUseCase.Result.Unreadable ->
        wizardSession.update {
          it.copy(
            start =
              it.start.copy(
                importedXFormsFileName = fileName,
                importedXForms = null,
                importedCepProjects = emptyList(),
                selectedCepProject = null,
              ),
            progress =
              it.progress.copy(
                importErrorMessage = Res.string.wizard_import_parse_failed.toUiText(fileName)
              ),
          )
        }
      is ImportWizardFormUseCase.Result.Form -> applyImportedForm(fileName, result.imported)
    }
  }

  private fun applyImportedForm(fileName: String, imported: ImportedForm) {
    val shouldUpdateTitle = wizardSession.draft.details.title.isBlank()
    wizardSession.update {
      it.copy(
        start =
          it.start.copy(
            title = if (shouldUpdateTitle) imported.form.title else it.start.title,
            importedXFormsFileName = fileName,
            importedXForms = imported,
            importedCepProjects = emptyList(),
            selectedCepProject = null,
          ),
        progress = it.progress.copy(importErrorMessage = null),
      )
    }
    if (shouldUpdateTitle) {
      wizardSession.editDraft { it.copy(details = it.details.copy(title = imported.form.title)) }
    }
  }

  override fun selectImportedCepProject(fileName: String) {
    val project =
      session.value.start.importedCepProjects.firstOrNull { it.fileName == fileName } ?: return
    applySelectedCepProject(project)
  }

  private fun applySelectedCepProject(project: CollectEarthProjectImport) {
    val hasPlotGrid = project.plotDataset != null
    wizardSession.update {
      it.copy(
        start =
          it.start.copy(
            title = project.projectTitle,
            importedXFormsFileName = project.fileName,
            importedXForms = project.importedForm,
            selectedCepProject = project,
            appliedImportedXFormsFileName = null,
          ),
        progress = it.progress.copy(importErrorMessage = null),
        purpose =
          it.purpose.copy(
            collectionMode =
              if (hasPlotGrid) SurveyCollectionMode.VISUAL_CLASSIFICATION
              else it.purpose.collectionMode
          ),
        mapFeatures =
          it.mapFeatures.copy(
            mapFeatureSource =
              if (hasPlotGrid) WizardMapFeatureSource.IMPORT_FILE
              else it.mapFeatures.mapFeatureSource,
            isMapFeatureSourceOverridden =
              hasPlotGrid || it.mapFeatures.isMapFeatureSourceOverridden,
            isGeometryTypeOverridden = hasPlotGrid || it.mapFeatures.isGeometryTypeOverridden,
          ),
      )
    }
    wizardSession.editDraft {
      it.copy(details = WizardDraftEdits.withCepProject(it.details, project))
    }
  }

  override fun clearImportedXForms() {
    wizardSession.update {
      it.copy(
        start =
          it.start.copy(
            importedXFormsFileName = null,
            importedXForms = null,
            importedCepProjects = emptyList(),
            selectedCepProject = null,
          ),
        progress = it.progress.copy(importErrorMessage = null),
      )
    }
  }
}

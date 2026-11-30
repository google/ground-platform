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

import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.importer.CollectEarthProjectImport
import org.openforis.collectone.v2.app.domain.importer.ImportedForm
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.editor.withOrganization
import org.openforis.collectone.v2.app.ui.text.toUiText
import org.openforis.collectone.v2.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftNotice
import org.openforis.collectone.v2.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.v2.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.v2.web.domain.model.editor.WizardStartMethod
import org.openforis.collectone.v2.web.domain.usecase.ImportWizardFormUseCase
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_import_parse_failed

/** Step 1 (Overview): title, description, organization, and how the survey starts. */
internal class WizardOverviewHandler(private val core: CreateSurveyWizardStore) :
  WizardOverviewActions {
  /** Applies the default organization once organizations load; cancelled when one is chosen. */
  private var defaultOrganizationJob: Job? = null

  /** Stops waiting to apply the default organization. */
  fun cancelDefaultOrganizationJob() {
    defaultOrganizationJob?.cancel()
  }

  /** Remembers [job], which applies the default organization, so that a choice can cancel it. */
  fun trackDefaultOrganizationJob(job: Job) {
    defaultOrganizationJob = job
  }

  private val session
    get() = core.session

  /** Reads the file a survey is started from. */
  private val importWizardForm = ImportWizardFormUseCase()

  override fun updateTitle(title: String) {
    core.update { it.copy(title = title, showOverviewValidationErrors = true) }
    core.editDraft { it.copy(details = it.details.copy(title = title)) }
  }

  override fun updateDescription(description: String) {
    core.editDraft { it.copy(details = it.details.copy(description = description)) }
  }

  override fun selectOrganization(organizationId: String?) {
    defaultOrganizationJob?.cancel()
    core.update { it.copy(isOrganizationChosen = true) }
    applyOrganization(organizationId)
  }

  /**
   * Sets the working survey's organization to [organizationId] ([known] when the editor's list may
   * not have it yet), moving its survey area along if it was the previous organization's default.
   */
  fun applyOrganization(organizationId: String?, known: Organization? = null) {
    val orgs = core.organizations.value
    val previousOrgId = core.draft.details.organizationId
    val previousOrg = previousOrgId?.let { id -> orgs.firstOrNull { it.id == id } }
    core.editDraftWithSection { before ->
      val updated = before.draft.withOrganization(organizationId)
      val fellBack = updated.sharing.policy != before.draft.sharing.policy
      val nextNotice =
        if (fellBack) SurveyDraftNotice.AccessRestrictedWithoutOrganization else before.notice
      before.copy(draft = updated, notice = nextNotice)
    }
    val org =
      known?.takeIf { it.id == organizationId }
        ?: organizationId?.let { id -> orgs.firstOrNull { it.id == id } }
    val currentArea = core.draft.details.surveyArea
    if (WizardDraftEdits.followsOrganizationArea(currentArea, previousOrg)) {
      core.editDraft { it.copy(details = it.details.copy(surveyArea = org?.defaultSurveyArea())) }
    }
    if (org != null) {
      core.editDraft {
        it.copy(sharing = WizardDraftEdits.organizationSharing(it.sharing, org.organizationType))
      }
    }
  }

  override fun selectStartMethod(method: WizardStartMethod) {
    core.update { it.copy(startMethod = method, importErrorMessage = null) }
  }

  override fun selectCopySourceSurvey(surveyId: String?) {
    core.update { it.copy(copySourceSurveyId = surveyId) }
  }

  override fun importXFormsXml(fileName: String, xmlText: String) {
    val availability = session.value.collectionMode.formAvailability
    when (val result = importWizardForm(fileName, xmlText, availability)) {
      is ImportWizardFormUseCase.Result.CollectEarthProjects -> {
        val firstProject = result.projects.first()
        core.update {
          it.copy(
            importedCepProjects = result.projects,
            selectedCepProject = firstProject,
          )
        }
        applySelectedCepProject(firstProject)
      }
      ImportWizardFormUseCase.Result.Unreadable ->
        core.update {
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

  /**
   * Keeps [imported], read from file [fileName], as the Form to start from, and takes its title.
   */
  private fun applyImportedForm(fileName: String, imported: ImportedForm) {
    val shouldUpdateTitle = core.draft.details.title.isBlank()
    core.update {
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
      core.editDraft { it.copy(details = it.details.copy(title = imported.form.title)) }
    }
  }

  override fun selectImportedCepProject(fileName: String) {
    val project =
      session.value.importedCepProjects.firstOrNull { it.fileName == fileName } ?: return
    applySelectedCepProject(project)
  }

  /**
   * Applies the chosen Collect Earth `.cep` project's title, description, languages, survey area,
   * and imported form to the wizard session and draft, switching to `VISUAL_CLASSIFICATION` +
   * `IMPORT_FILE` when the archive includes a sample plot CSV grid.
   */
  private fun applySelectedCepProject(project: CollectEarthProjectImport) {
    val hasPlotGrid = project.plotDataset != null
    core.update {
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
    core.editDraft { it.copy(details = WizardDraftEdits.withCepProject(it.details, project)) }
  }

  override fun clearImportedXForms() {
    core.update {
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

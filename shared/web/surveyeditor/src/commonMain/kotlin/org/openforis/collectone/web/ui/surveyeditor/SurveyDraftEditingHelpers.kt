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
package org.openforis.collectone.web.ui.surveyeditor

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.app.domain.model.editor.SurveyAccess
import org.openforis.collectone.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.hasPlatformAdmin
import org.openforis.collectone.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.app.domain.repository.SettingsRepository
import org.openforis.collectone.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.app.ui.text.toUiText
import org.openforis.collectone.web.domain.model.editor.ActiveSurveyDraft
import org.openforis.collectone.web.domain.model.editor.SurveyDraftEdit
import org.openforis.collectone.web.domain.model.editor.SurveyDraftEditingSession
import org.openforis.collectone.web.domain.model.editor.SurveyDraftNotice
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_access_changed_no_organization
import org.openforis.collectone.web.ui.formeditor.FormLibraryContext
import org.openforis.collectone.web.ui.text.EditorDefaultNames
import org.openforis.collectone.web.ui.text.EditorText

internal fun SurveyDraftEditingRepository.applyEdit(
  defaultNames: EditorDefaultNames,
  block: SurveyDraftEdits.() -> Unit,
): (SurveyDraftEdit) -> SurveyDraftEdit = { before ->
  val edits =
    SurveyDraftEdits(before.draft, before.section, before.notice, defaultNames).apply(block)
  SurveyDraftEdit(edits.toDraft(), edits.section, edits.organizationNotice)
}

internal fun SurveyDraftEditingRepository.editWith(
  defaultNames: EditorDefaultNames,
  block: SurveyDraftEdits.() -> Unit,
) = edit(applyEdit(defaultNames, block))

internal fun SurveyDraftEditingRepository.editForDatasetWith(
  datasetKey: String,
  defaultNames: EditorDefaultNames,
  block: SurveyDraftEdits.() -> Unit,
) = editForDataset(datasetKey, applyEdit(defaultNames, block))

internal fun SurveyDraftEditingRepository.editForFormWith(
  formKey: String,
  defaultNames: EditorDefaultNames,
  block: SurveyDraftEdits.() -> Unit,
) = editForForm(formKey, transform = applyEdit(defaultNames, block))

internal fun observeDefaultNames(
  settingsRepository: SettingsRepository?,
  loadDefaultNames: suspend (String) -> EditorDefaultNames,
): Flow<EditorDefaultNames> =
  settingsRepository
    ?.observeUserSettings()
    ?.map { it.language }
    ?.distinctUntilChanged()
    ?.map(loadDefaultNames) ?: flowOf(EditorDefaultNames.ENGLISH)

internal fun resolveLibraryContextFor(
  details: SurveyDetails,
  organizations: List<Organization>,
  email: String,
  libraries: Map<String, OrganizationLibrary>,
  resolveLibraryUseCase: ResolveLibraryUseCase,
  canManageLibrary: Boolean,
): FormLibraryContext {
  val library = resolveLibraryUseCase.forOrganization(libraries, details.organizationId)
  val organization = organizations.firstOrNull { it.id == details.organizationId }
  val isPlatformAdmin = organizations.hasPlatformAdmin(email)
  val defaultLanguage = details.defaultLanguage.ifEmpty { "en" }
  val supportedLanguages =
    (listOf(defaultLanguage) + details.supportedLanguages)
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .distinctBy { it.lowercase() }
  return FormLibraryContext(
    library = library,
    organizationName = organization?.name,
    canAddToDictionary =
      canManageLibrary &&
        organization != null &&
        (isPlatformAdmin || organization.isManager(email)),
    canSaveToGlobalLibrary = canManageLibrary && isPlatformAdmin,
    language = defaultLanguage,
    supportedLanguages = supportedLanguages,
    purposeConceptIds = library.conceptIdsForPurposes(details.purposeIds),
  )
}

internal fun canManageSurveyFor(
  activeSurvey: ActiveSurveyDraft,
  editing: SurveyDraftEditingSession,
  draft: SurveyEditorDraft,
  email: String,
  organizations: List<Organization>,
): Boolean {
  val dataMatchesSession = editing.surveyId == null || editing.surveyId == activeSurvey.surveyId
  return !dataMatchesSession ||
    SurveyAccess.canManage(
      email = email,
      sharing = draft.sharing,
      organization = organizations.firstOrNull { it.id == draft.details.organizationId },
      isPlatformAdmin = organizations.hasPlatformAdmin(email),
    )
}

internal fun SurveyDraftNotice.toEditorText(): EditorText =
  when (this) {
    SurveyDraftNotice.AccessRestrictedWithoutOrganization ->
      EditorText.Resource(
        Res.string.surveyeditor_access_changed_no_organization,
        listOf(SharingPolicy.RESTRICTED.labelRes),
      )
    is SurveyDraftNotice.QuotaExceeded -> EditorText.Localized(message.toUiText())
  }

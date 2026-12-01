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
package org.openforis.collectone.v2.web.ui.surveyeditor

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.v2.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.v2.app.domain.model.editor.SurveyAccess
import org.openforis.collectone.v2.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.hasPlatformAdmin
import org.openforis.collectone.v2.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.v2.app.domain.repository.SettingsRepository
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.app.ui.text.toUiText
import org.openforis.collectone.v2.web.domain.model.editor.ActiveSurveyDraft
import org.openforis.collectone.v2.web.domain.model.editor.FormEditingState
import org.openforis.collectone.v2.web.domain.model.editor.SampleGenerationFailure
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftEdit
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftEditingSession
import org.openforis.collectone.v2.web.domain.model.editor.SurveyDraftNotice
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorMutation
import org.openforis.collectone.v2.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_access_changed_no_organization
import org.openforis.collectone.v2.web.resources.surveyeditor_read_only_archived
import org.openforis.collectone.v2.web.resources.surveyeditor_read_only_closed
import org.openforis.collectone.v2.web.resources.surveyeditor_sampling_already_generating
import org.openforis.collectone.v2.web.resources.surveyeditor_sampling_layer_missing
import org.openforis.collectone.v2.web.ui.formeditor.FormLibraryContext
import org.openforis.collectone.v2.web.ui.text.EditorDefaultNames
import org.openforis.collectone.v2.web.ui.text.EditorText
import org.openforis.collectone.v2.web.ui.text.toEditorText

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
) {
  val before = draft
  editWith(defaultNames, block)
  val after = draft
  if (after == before || after.forms.none { it.key == formKey }) return
  val formBefore = before.forms.firstOrNull { it.key == formKey }?.form
  val formAfter = after.forms.firstOrNull { it.key == formKey }?.form
  val editing = session.value.forms[formKey] ?: FormEditingState()
  val selectedBefore = editing.selectedKey?.takeIf { formBefore?.indexOf(it) ?: -1 >= 0 }
  val selectedAfter = editing.selectedKey?.takeIf { formAfter?.indexOf(it) ?: -1 >= 0 }
  val mutation =
    SurveyEditorMutation.between(
      before = before,
      after = after,
      formKey = formKey,
      selectedQuestionKeyBefore = selectedBefore,
      selectedQuestionKeyAfter = selectedAfter,
    ) ?: return
  update { s ->
    val current = s.forms[formKey] ?: FormEditingState()
    s.copy(
      forms =
        s.forms +
          (formKey to
            current.copy(selectedKey = selectedAfter, undoRedo = current.undoRedo.record(mutation)))
    )
  }
}

internal fun observeDefaultNames(
  settingsRepository: SettingsRepository?,
  loadDefaultNames: suspend (String) -> EditorDefaultNames,
): Flow<EditorDefaultNames> =
  settingsRepository
    ?.observeUserSettings()
    ?.map { it.language }
    ?.distinctUntilChanged()
    ?.map(loadDefaultNames) ?: flowOf(EditorDefaultNames.ENGLISH)

internal fun SurveyDraftEditingSession.isReadOnlyState(
  lifecycleState: SurveyLifecycleState
): Boolean =
  lifecycleState == SurveyLifecycleState.CLOSED || lifecycleState == SurveyLifecycleState.ARCHIVED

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

internal fun SampleGenerationFailure.toEditorText(): EditorText =
  when (this) {
    SampleGenerationFailure.AlreadyGenerating ->
      EditorText.Resource(Res.string.surveyeditor_sampling_already_generating)
    is SampleGenerationFailure.SurveyReadOnly ->
      EditorText.Resource(
        if (state == SurveyLifecycleState.ARCHIVED) Res.string.surveyeditor_read_only_archived
        else Res.string.surveyeditor_read_only_closed
      )
    SampleGenerationFailure.LayerMissing ->
      EditorText.Resource(Res.string.surveyeditor_sampling_layer_missing)
    is SampleGenerationFailure.Message -> message.toEditorText()
    is SampleGenerationFailure.DesignRejected -> EditorText.Verbatim(explanation)
    is SampleGenerationFailure.QuotaExceeded ->
      EditorText.Verbatim(
        "Sample design generated $totalPlots plots, exceeding the limit of $limit."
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

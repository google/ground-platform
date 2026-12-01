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
package org.openforis.collectone.v2.web.ui.organization

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.library.FormTemplate
import org.openforis.collectone.v2.app.domain.model.library.ImpactPillar
import org.openforis.collectone.v2.app.domain.model.library.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.library.LibraryStatus
import org.openforis.collectone.v2.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.v2.web.domain.model.LibraryCatalogEntry
import org.openforis.collectone.v2.web.domain.model.OrganizationNotice
import org.openforis.collectone.v2.web.domain.repository.OpenOrganizationRepository
import org.openforis.collectone.v2.web.domain.usecase.ListOrganizationLibraryUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageLibraryUseCase
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_error_library_managers_only
import org.openforis.collectone.v2.web.resources.org_error_not_found
import org.openforis.collectone.v2.web.resources.org_error_question_labels
import org.openforis.collectone.v2.web.ui.text.OrganizationMessage
import org.openforis.collectone.v2.web.ui.text.organizationMessage
import org.openforis.collectone.v2.web.ui.text.toOrganizationMessage

/**
 * ViewModel of the organization page's library tabs (Dictionary, Templates, and Purposes).
 *
 * It lists the library of the organization the page shows ([OpenOrganizationRepository]) through
 * [ListOrganizationLibraryUseCase], keeps the Dictionary tab's search text, and edits the library
 * through [ManageLibraryUseCase]. On the synthetic "All users" organization that is the global
 * library.
 *
 * Validation runs before anything is launched, so dialogs get their error back synchronously and
 * stay open; a `null` result means the write was started. [OrganizationLibraryUiState.isSaving] is
 * set while a write is in flight.
 */
class OrganizationLibraryViewModel(
  organizationRepository: OrganizationRepository,
  authRepository: AuthRepository,
  libraryRepository: LibraryRepository,
  private val openOrganizationRepository: OpenOrganizationRepository,
  private val manageLibraryUseCase: ManageLibraryUseCase,
  private val listLibraryUseCase: ListOrganizationLibraryUseCase,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), OrganizationLibraryActions {

  /** What library edits and the library tabs read from the local data store. */
  private data class LibraryData(
    val organizations: List<Organization> = emptyList(),
    val libraries: Map<String, OrganizationLibrary> = emptyMap(),
    val isSignedIn: Boolean = false,
    val signedInEmail: String = "",
  )

  /** Session (non-persisted) state of the library tabs. */
  private data class Session(val dictionaryQuery: String = "", val isSaving: Boolean = false)

  private val data: StateFlow<LibraryData> =
    combine(
        organizationRepository.observeOrganizations(),
        authRepository.observeSession(),
        libraryRepository.observeLibraries(),
      ) { organizations, auth, libraries ->
        LibraryData(
          organizations = organizations,
          libraries = libraries,
          isSignedIn = auth.isSignedIn,
          signedInEmail = auth.profile.email,
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, LibraryData())

  private val mutableSession = MutableStateFlow(Session())

  val uiState: StateFlow<OrganizationLibraryUiState> =
    combine(data, openOrganizationRepository.openOrganizationId, mutableSession, ::buildUiState)
      .stateIn(viewModelScope, SharingStarted.Eagerly, OrganizationLibraryUiState())

  /**
   * The library tabs of [openOrganizationId] (empty while none is open): its own entries first,
   * then the global ones. On the synthetic "All users" organization the global library is the one
   * being edited, so it lists only global entries and they're editable; elsewhere global entries
   * are read-only and can only be hidden from the organization's pickers. Hidden entries stay
   * listed so they can be shown again.
   */
  private fun buildUiState(
    data: LibraryData,
    openOrganizationId: String?,
    session: Session,
  ): OrganizationLibraryUiState {
    val organization =
      data.organizations.firstOrNull { it.id == openOrganizationId }
        ?: return OrganizationLibraryUiState(
          dictionaryQuery = session.dictionaryQuery,
          isSaving = session.isSaving,
        )
    val catalog =
      listLibraryUseCase(
        organization = organization,
        libraries = data.libraries,
        canEdit =
          manageLibraryUseCase.editRefusal(organization, data.isSignedIn, data.signedInEmail) ==
            null,
        conceptQuery = session.dictionaryQuery,
      )
    return OrganizationLibraryUiState(
      organizationId = catalog.organizationId,
      isGlobalLibrary = catalog.isGlobalLibrary,
      canEdit = catalog.canEdit,
      dictionaryQuery = session.dictionaryQuery,
      concepts = catalog.concepts.map { it.toRow() },
      totalConceptCount = catalog.totalConceptCount,
      formTemplates = catalog.formTemplates.map { it.toRow() },
      purposePacks = catalog.purposePacks.map { it.toRow() },
      templateTitles = catalog.formTemplates.associate { it.entry.id to it.entry.title.text },
      resolvedLibrary = catalog.resolvedLibrary,
      isSaving = session.isSaving,
    )
  }

  /**
   * Runs [block] on [viewModelScope] while [OrganizationLibraryUiState.isSaving] is set, so the UI
   * can show that a library write is in flight.
   */
  private fun launchSaving(block: suspend () -> Unit): Job = viewModelScope.launch {
    mutableSession.update { it.copy(isSaving = true) }
    try {
      block()
    } finally {
      mutableSession.update { it.copy(isSaving = false) }
    }
  }

  private fun checkLibraryEditable(organizationId: String): Boolean {
    val current = data.value
    val organization = current.organizations.firstOrNull { it.id == organizationId }
    val notice =
      when (
        manageLibraryUseCase.editRefusal(organization, current.isSignedIn, current.signedInEmail)
      ) {
        null -> return true
        ManageLibraryUseCase.EditRefusal.ORGANIZATION_NOT_FOUND -> OrganizationNotice.NotFound
        ManageLibraryUseCase.EditRefusal.MANAGERS_ONLY ->
          OrganizationNotice.LibraryManagersOnly(organization?.name.orEmpty())
      }
    openOrganizationRepository.update { it.copy(notice = notice) }
    return false
  }

  /** Returns session state to its defaults (used by session resets). */
  fun reset() {
    mutableSession.value = Session()
  }

  /** Why the signed-in user can't edit [organizationId]'s library, or `null` if they can. */
  private fun libraryEditError(organizationId: String): OrganizationMessage? {
    val current = data.value
    val organization = current.organizations.firstOrNull { it.id == organizationId }
    val refusal =
      manageLibraryUseCase.editRefusal(organization, current.isSignedIn, current.signedInEmail)
    return when (refusal) {
      null -> null
      ManageLibraryUseCase.EditRefusal.ORGANIZATION_NOT_FOUND ->
        organizationMessage(Res.string.org_error_not_found)
      ManageLibraryUseCase.EditRefusal.MANAGERS_ONLY ->
        organizationMessage(
          Res.string.org_error_library_managers_only,
          organization?.name.orEmpty(),
        )
    }
  }

  /** [ManageLibraryUseCase.titleError] for [title], as an [OrganizationMessage]. */
  private fun titleError(title: String): OrganizationMessage? =
    manageLibraryUseCase.titleError(title)?.let { OrganizationMessage.Text(it) }

  private fun library(organizationId: String): OrganizationLibrary =
    data.value.libraries[organizationId] ?: OrganizationLibrary(organizationId)

  override fun setDictionaryQuery(query: String) {
    mutableSession.update { it.copy(dictionaryQuery = query) }
  }

  override fun saveConcept(concept: LibraryConcept, isNew: Boolean): OrganizationMessage? {
    libraryEditError(concept.organizationId)?.let {
      return it
    }
    manageLibraryUseCase.conceptError(concept, library(concept.organizationId), isNew)?.let {
      return OrganizationMessage.Text(it)
    }
    launchSaving { manageLibraryUseCase.saveConcept(concept) }
    return null
  }

  override fun deleteConcept(organizationId: String, conceptId: String): OrganizationMessage? {
    libraryEditError(organizationId)?.let {
      return it
    }
    manageLibraryUseCase.deleteConceptError(library(organizationId), conceptId)?.let {
      return it.toOrganizationMessage()
    }
    launchSaving { manageLibraryUseCase.deleteConcept(organizationId, conceptId) }
    return null
  }

  override fun createTemplate(
    organizationId: String,
    title: String,
    description: String,
    questions: List<EditorQuestion>,
  ): OrganizationMessage? =
    createTemplate(organizationId, title, description, questions, emptyList())

  override fun createTemplate(
    organizationId: String,
    title: String,
    description: String,
    questions: List<EditorQuestion>,
    purposePackIds: List<String>,
  ): OrganizationMessage? {
    (libraryEditError(organizationId) ?: titleError(title))?.let {
      return it
    }
    val template =
      manageLibraryUseCase.newTemplate(
        library(organizationId),
        organizationId,
        title,
        description,
        questions,
      )
    launchSaving { manageLibraryUseCase.createTemplate(template, purposePackIds) }
    return null
  }

  override fun saveTemplate(template: FormTemplate): OrganizationMessage? {
    (libraryEditError(template.organizationId) ?: titleError(template.title.text))?.let {
      return it
    }
    launchSaving { manageLibraryUseCase.saveTemplate(template) }
    return null
  }

  override fun saveTemplateForm(
    organizationId: String,
    templateId: String?,
    form: EditorForm,
    description: String,
    purposePackIds: List<String>,
  ): OrganizationMessage? {
    val validationError =
      libraryEditError(organizationId)
        ?: when (manageLibraryUseCase.templateFormError(form)) {
          ManageLibraryUseCase.TemplateFormError.MISSING_TITLE -> titleError(form.title)
          ManageLibraryUseCase.TemplateFormError.UNLABELED_QUESTION ->
            organizationMessage(Res.string.org_error_question_labels)
          null -> null
        }
    if (validationError != null) return validationError
    val template =
      manageLibraryUseCase.editedTemplate(
        library(organizationId),
        organizationId,
        templateId,
        form,
        description,
      )
    launchSaving { manageLibraryUseCase.saveTemplate(template, purposePackIds) }
    return null
  }

  override fun updateTemplateDetails(
    organizationId: String,
    templateId: String,
    title: String,
    description: String,
    purposePackIds: List<String>?,
  ): OrganizationMessage? {
    (libraryEditError(organizationId) ?: titleError(title))?.let {
      return it
    }
    launchSaving {
      manageLibraryUseCase.updateTemplateDetails(
        organizationId,
        templateId,
        title,
        description,
        purposePackIds,
      )
    }
    return null
  }

  override fun setTemplatePurposePacks(
    organizationId: String,
    templateId: String,
    purposePackIds: List<String>,
  ) {
    if (!checkLibraryEditable(organizationId)) return
    launchSaving {
      manageLibraryUseCase.setTemplatePurposePacks(organizationId, templateId, purposePackIds)
    }
  }

  override fun renameTemplate(
    organizationId: String,
    templateId: String,
    title: String,
    description: String,
  ): OrganizationMessage? {
    (libraryEditError(organizationId) ?: titleError(title))?.let {
      return it
    }
    launchSaving {
      manageLibraryUseCase.renameTemplate(organizationId, templateId, title, description)
    }
    return null
  }

  override fun deleteTemplate(organizationId: String, templateId: String) {
    if (!checkLibraryEditable(organizationId)) return
    launchSaving { manageLibraryUseCase.deleteTemplate(organizationId, templateId) }
  }

  override fun createPurposePack(
    organizationId: String,
    title: String,
    description: String,
    icon: String,
    pillar: ImpactPillar?,
    formTemplateIds: List<String>,
  ): OrganizationMessage? {
    (libraryEditError(organizationId) ?: titleError(title))?.let {
      return it
    }
    val pack =
      manageLibraryUseCase.newPurposePack(
        library = library(organizationId),
        organizationId = organizationId,
        title = title,
        description = description,
        icon = icon,
        pillar = pillar,
        formTemplateIds = formTemplateIds,
      )
    launchSaving { manageLibraryUseCase.savePurposePack(pack) }
    return null
  }

  override fun updatePurposePack(
    organizationId: String,
    packId: String,
    title: String,
    description: String,
    icon: String,
    pillar: ImpactPillar?,
    status: LibraryStatus,
    formTemplateIds: List<String>,
  ): OrganizationMessage? {
    (libraryEditError(organizationId) ?: titleError(title))?.let {
      return it
    }
    // A pack that's no longer in the library (deleted meanwhile) is saved again as a new one.
    val existing =
      manageLibraryUseCase.purposePackToEdit(library(organizationId), organizationId, packId, title)
    val pack =
      manageLibraryUseCase.editedPurposePack(
        pack = existing,
        title = title,
        description = description,
        icon = icon,
        pillar = pillar,
        status = status,
        formTemplateIds = formTemplateIds,
      )
    launchSaving { manageLibraryUseCase.savePurposePack(pack) }
    return null
  }

  override fun renamePurposePack(
    organizationId: String,
    packId: String,
    title: String,
    description: String,
  ): OrganizationMessage? {
    (libraryEditError(organizationId) ?: titleError(title))?.let {
      return it
    }
    launchSaving {
      manageLibraryUseCase.renamePurposePack(organizationId, packId, title, description)
    }
    return null
  }

  override fun deletePurposePack(organizationId: String, packId: String) {
    if (!checkLibraryEditable(organizationId)) return
    launchSaving { manageLibraryUseCase.deletePurposePack(organizationId, packId) }
  }

  override fun setGlobalEntryHidden(
    organizationId: String,
    globalEntryId: String,
    hidden: Boolean,
  ) {
    if (!checkLibraryEditable(organizationId)) return
    launchSaving {
      manageLibraryUseCase.setGlobalEntryHidden(organizationId, globalEntryId, hidden)
    }
  }
}

private fun <T> LibraryCatalogEntry<T>.toRow() =
  LibraryEntryRow(
    entry = entry,
    isGlobal = isGlobal,
    canEdit = canEdit,
    canHide = canHide,
    isHidden = isHidden,
  )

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

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.model.AuthProfile
import org.openforis.collectone.v2.app.domain.model.CachedProfile
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationLibrary
import org.openforis.collectone.v2.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.v2.app.domain.repository.AuthRepository
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.app.domain.repository.OrganizationRepository
import org.openforis.collectone.v2.app.domain.repository.SurveyRepository
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.web.domain.usecase.ManageLibraryUseCase
import org.openforis.collectone.v2.web.domain.usecase.SearchConceptsUseCase
import org.openforis.collectone.v2.web.ui.text.OrganizationMessage

/**
 * The state of the organization pages, for their ViewModel's parts: what they read from the local
 * data store, the pages' own session, the screen state derived from both, and the events they
 * publish. The session is immutable; parts read it and replace it through [update].
 */
internal class OrganizationStore(
  val scope: CoroutineScope,
  private val organizationRepository: OrganizationRepository,
  private val surveyRepository: SurveyRepository,
  private val authRepository: AuthRepository,
  private val libraryRepository: LibraryRepository,
  private val manageLibraryUseCase: ManageLibraryUseCase,
  private val resolveLibraryUseCase: ResolveLibraryUseCase,
  private val searchConceptsUseCase: SearchConceptsUseCase,
) {
  private val viewModelScope
    get() = scope

  /** Everything the organization pages read from the local data store. */
  data class Data(
    val organizations: List<Organization> = emptyList(),
    val surveys: List<SurveyPreviewItem> = emptyList(),
    val activeSurveyId: String = "",
    val isSignedIn: Boolean = false,
    val profile: AuthProfile = AuthProfile("", "", ""),
    val libraries: Map<String, OrganizationLibrary> = emptyMap(),
  ) {
    fun toLibraryData() =
      OrganizationLibraryEditor.LibraryData(
        organizations = organizations,
        libraries = libraries,
        isSignedIn = isSignedIn,
        signedInEmail = profile.email,
      )
  }

  /** Session (non-persisted) state of the organization pages. */
  data class Session(
    val openOrganizationId: String? = null,
    val notice: OrganizationMessage? = null,
    val dictionaryQuery: String = "",
    val isSaving: Boolean = false,
  )

  val data: StateFlow<Data> =
    combine(
        organizationRepository.observeOrganizations(),
        surveyRepository.observeSurveys(),
        surveyRepository.observeActiveSurveyId(),
        authRepository.observeSession(),
        libraryRepository.observeLibraries(),
      ) { organizations, surveys, activeSurveyId, auth, libraries ->
        Data(
          organizations = organizations,
          surveys = surveys,
          activeSurveyId = activeSurveyId,
          isSignedIn = auth.isSignedIn,
          profile = auth.profile,
          libraries = libraries,
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, Data())

  private val mutableSession = MutableStateFlow(Session())

  /** The session state, which only [update] replaces. */
  val session: StateFlow<Session> = mutableSession.asStateFlow()

  /** Replaces the session state with [transform] of it. */
  fun update(transform: (Session) -> Session) = mutableSession.update(transform)

  val libraryEditor =
    OrganizationLibraryEditor(
      manageLibraryUseCase = manageLibraryUseCase,
      resolveLibraryUseCase = resolveLibraryUseCase,
      searchConceptsUseCase = searchConceptsUseCase,
      data = { data.value.toLibraryData() },
      onDictionaryQueryChange = { query ->
        mutableSession.update { it.copy(dictionaryQuery = query) }
      },
      launchSaving = ::launchSaving,
    )

  private val mutableEvents =
    MutableSharedFlow<OrganizationEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of organization actions that the app shell applies outside this slice. */
  val events: Flow<OrganizationEvent> = mutableEvents.asSharedFlow()

  /** Publishes [event]. */
  fun emit(event: OrganizationEvent) {
    mutableEvents.tryEmit(event)
  }

  val uiState: StateFlow<OrganizationUiState> =
    combine(data, session, ::buildUiState)
      .stateIn(viewModelScope, SharingStarted.Eagerly, OrganizationUiState())

  private fun buildUiState(data: Data, session: Session) =
    OrganizationUiState(
      organizations = data.organizations,
      surveys = data.surveys,
      activeSurveyId = data.activeSurveyId,
      isSignedIn = data.isSignedIn,
      signedInUserEmail = data.profile.email,
      signedInUserName = data.profile.displayName,
      openOrganizationId = session.openOrganizationId,
      notice = session.notice,
      library =
        libraryEditor.uiState(
          data.toLibraryData(),
          session.openOrganizationId,
          session.dictionaryQuery,
        ),
      isSaving = session.isSaving,
    )

  /**
   * Runs [block] on [viewModelScope] while toggling [Session.isSaving] so the UI can disable
   * duplicate submit actions while a repository write is in flight.
   */
  fun launchSaving(block: suspend () -> Unit): Job = viewModelScope.launch {
    mutableSession.update { it.copy(isSaving = true) }
    try {
      block()
    } finally {
      mutableSession.update { it.copy(isSaving = false) }
    }
  }

  /** Returns session state to its defaults (used by session resets). */
  fun reset() {
    mutableSession.value = Session()
  }

  fun organization(organizationId: String): Organization? =
    data.value.organizations.firstOrNull { it.id == organizationId }

  val signedInEmail: String
    get() = data.value.profile.email

  /** The signed-in user's cached profile, as recorded on memberships they create or request. */
  val signedInProfile: CachedProfile
    get() =
      CachedProfile(
        data.value.profile.displayName,
        data.value.profile.photoUrl ?: "avatar:2",
        "",
      )

  /**
   * Clears the open organization, posts an optional feedback [notice] banner on the Organizations
   * list, and emits [OrganizationEvent.OrganizationsOpened] so the router updates the browser URL.
   */
  fun returnToOrganizations(notice: OrganizationMessage?) {
    mutableSession.update { it.copy(openOrganizationId = null, notice = notice) }
    mutableEvents.tryEmit(OrganizationEvent.OrganizationsOpened)
  }
}

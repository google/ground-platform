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
package org.openforis.collectone.web.ui.organization

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.openforis.collectone.app.domain.model.ImagerySourceType
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.repository.OrganizationRepository
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.domain.usecase.ManageImagerySourcesUseCase
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_error_not_found
import org.openforis.collectone.web.ui.text.OrganizationMessage
import org.openforis.collectone.web.ui.text.organizationMessage
import org.openforis.collectone.web.ui.text.toOrganizationMessage

/** The imagery sources an organization offers its surveys. */
interface OrganizationImageryActions {
  /** Adds an imagery source to [organizationId]. Returns a validation error message, or `null`. */
  fun addImagerySource(
    organizationId: String,
    name: String,
    urlTemplate: String = "",
    type: ImagerySourceType = ImagerySourceType.XYZ_TILES,
    allowOfflineDownload: Boolean = false,
    expression: org.openforis.collectone.proto.earthengine.Expression? = null,
  ): OrganizationMessage?

  /** Edits an imagery source of [organizationId]. Returns a validation error message, or `null`. */
  fun updateImagerySource(
    organizationId: String,
    sourceId: String,
    name: String,
    urlTemplate: String,
    allowOfflineDownload: Boolean,
  ): OrganizationMessage?

  /** Toggles whether offline download on mobile is permitted for [sourceId] in [organizationId]. */
  fun setImagerySourceOfflineAllowed(
    organizationId: String,
    sourceId: String,
    allowOfflineDownload: Boolean,
  )

  /** Removes the imagery source with [sourceId] from [organizationId]. */
  fun removeImagerySource(organizationId: String, sourceId: String)
}

/** Screen state of the organization page's Imagery tab beyond the organization's own sources. */
data class OrganizationImageryUiState(
  /** Whether a write to an organization's imagery sources is in flight. */
  val isSaving: Boolean = false
)

/**
 * ViewModel of the organization page's Imagery tab: adds, edits, and removes the imagery sources an
 * organization offers its surveys, through [ManageImagerySourcesUseCase].
 *
 * Validation runs before anything is launched, so the tab gets its error back synchronously; a
 * `null` result means the write was started. Removing a source publishes
 * [OrganizationEvent.ImagerySourceRemoved], so the app shell can turn it off on the map.
 */
class OrganizationImageryViewModel(
  organizationRepository: OrganizationRepository,
  private val manageImagerySourcesUseCase: ManageImagerySourcesUseCase,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
) : ViewModel(viewModelScopeOn(dispatcher)), OrganizationImageryActions {
  private val organizations: StateFlow<List<Organization>> =
    organizationRepository
      .observeOrganizations()
      .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  private val mutableUiState = MutableStateFlow(OrganizationImageryUiState())

  val uiState: StateFlow<OrganizationImageryUiState> = mutableUiState.asStateFlow()

  private val mutableEvents =
    MutableSharedFlow<OrganizationEvent>(
      extraBufferCapacity = 64,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

  /** Outcomes of imagery source actions that the app shell applies outside this slice. */
  val events: Flow<OrganizationEvent> = mutableEvents.asSharedFlow()

  /**
   * Runs [block] on [viewModelScope] while [OrganizationImageryUiState.isSaving] is set, so the UI
   * can show that a write is in flight.
   */
  private fun launchSaving(block: suspend () -> Unit): Job = viewModelScope.launch {
    mutableUiState.update { it.copy(isSaving = true) }
    try {
      block()
    } finally {
      mutableUiState.update { it.copy(isSaving = false) }
    }
  }

  private fun organization(organizationId: String): Organization? =
    organizations.value.firstOrNull { it.id == organizationId }

  override fun addImagerySource(
    organizationId: String,
    name: String,
    urlTemplate: String,
    type: ImagerySourceType,
    allowOfflineDownload: Boolean,
    expression: org.openforis.collectone.proto.earthengine.Expression?,
  ): OrganizationMessage? {
    manageImagerySourcesUseCase.validationError(name, urlTemplate, type)?.let {
      return it.toOrganizationMessage()
    }
    val organization =
      organization(organizationId) ?: return organizationMessage(Res.string.org_error_not_found)
    val source =
      manageImagerySourcesUseCase.newSource(
        organization = organization,
        allOrganizations = organizations.value,
        name = name,
        urlTemplate = urlTemplate,
        type = type,
        allowOfflineDownload = allowOfflineDownload,
        expression = expression,
      )
    launchSaving { manageImagerySourcesUseCase.add(organizationId, source) }
    return null
  }

  override fun updateImagerySource(
    organizationId: String,
    sourceId: String,
    name: String,
    urlTemplate: String,
    allowOfflineDownload: Boolean,
  ): OrganizationMessage? {
    manageImagerySourcesUseCase
      .updateError(organization(organizationId), sourceId, name, urlTemplate)
      ?.let {
        return it.toOrganizationMessage()
      }
    launchSaving {
      manageImagerySourcesUseCase.update(
        organizationId,
        sourceId,
        name,
        urlTemplate,
        allowOfflineDownload,
      )
    }
    return null
  }

  override fun setImagerySourceOfflineAllowed(
    organizationId: String,
    sourceId: String,
    allowOfflineDownload: Boolean,
  ) {
    launchSaving {
      manageImagerySourcesUseCase.setOfflineAllowed(organizationId, sourceId, allowOfflineDownload)
    }
  }

  override fun removeImagerySource(organizationId: String, sourceId: String) {
    mutableEvents.tryEmit(OrganizationEvent.ImagerySourceRemoved(sourceId))
    launchSaving { manageImagerySourcesUseCase.remove(organizationId, sourceId) }
  }
}

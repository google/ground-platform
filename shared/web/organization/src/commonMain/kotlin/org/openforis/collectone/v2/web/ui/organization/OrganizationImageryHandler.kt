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

import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.domain.model.ImagerySourceType
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_error_not_found
import org.openforis.collectone.v2.web.ui.text.OrganizationMessage
import org.openforis.collectone.v2.web.ui.text.organizationMessage

/** The imagery sources an organization offers its surveys. */
internal class OrganizationImageryHandler(private val core: OrganizationState) :
  OrganizationImageryActions {
  private val data
    get() = core.data

  private fun launchSaving(block: suspend () -> Unit): Job = core.launchSaving(block)

  private val manageImagerySourcesUseCase
    get() = core.manageImagerySourcesUseCase

  private val mutableEvents
    get() = core.mutableEvents

  private fun organization(organizationId: String): Organization? =
    core.organization(organizationId)

  // --- Imagery sources ---

  override fun addImagerySource(
    organizationId: String,
    name: String,
    urlTemplate: String,
    type: ImagerySourceType,
    allowOfflineDownload: Boolean,
    expression: google.earthengine.v1main.Expression?,
  ): OrganizationMessage? {
    manageImagerySourcesUseCase.validationError(name, urlTemplate, type)?.let {
      return OrganizationMessage.Text(it)
    }
    val organization =
      organization(organizationId) ?: return organizationMessage(Res.string.org_error_not_found)
    val source =
      manageImagerySourcesUseCase.newSource(
        organization = organization,
        allOrganizations = data.value.organizations,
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
    // Earth Engine sources have no URL to validate; only their name is editable here.
    val type =
      organization(organizationId)?.imagerySources?.firstOrNull { it.id == sourceId }?.type
        ?: ImagerySourceType.XYZ_TILES
    manageImagerySourcesUseCase.validationError(name, urlTemplate, type)?.let {
      return OrganizationMessage.Text(it)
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

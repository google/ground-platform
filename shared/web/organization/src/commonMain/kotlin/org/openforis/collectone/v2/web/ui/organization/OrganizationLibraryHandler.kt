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

import org.openforis.collectone.v2.app.domain.model.FormTemplate
import org.openforis.collectone.v2.app.domain.model.ImpactPillar
import org.openforis.collectone.v2.app.domain.model.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.LibraryStatus
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion

/**
 * The organization's library tabs (dictionary, templates, purposes), through
 * [OrganizationLibraryEditor].
 */
internal class OrganizationLibraryHandler(private val core: OrganizationStore) :
  OrganizationLibraryActions {
  private val libraryEditor
    get() = core.libraryEditor

  // --- Library: see OrganizationLibraryEditor ---

  override fun setDictionaryQuery(query: String) = libraryEditor.setDictionaryQuery(query)

  override fun saveConcept(concept: LibraryConcept, isNew: Boolean) =
    libraryEditor.saveConcept(concept, isNew)

  override fun deleteConcept(organizationId: String, conceptId: String) =
    libraryEditor.deleteConcept(organizationId, conceptId)

  override fun createTemplate(
    organizationId: String,
    title: String,
    description: String,
    questions: List<EditorQuestion>,
  ) = libraryEditor.createTemplate(organizationId, title, description, questions)

  override fun createTemplate(
    organizationId: String,
    title: String,
    description: String,
    questions: List<EditorQuestion>,
    purposePackIds: List<String>,
  ) = libraryEditor.createTemplate(organizationId, title, description, questions, purposePackIds)

  override fun saveTemplate(template: FormTemplate) = libraryEditor.saveTemplate(template)

  override fun saveTemplateForm(
    organizationId: String,
    templateId: String?,
    form: EditorForm,
    description: String,
    purposePackIds: List<String>,
  ) = libraryEditor.saveTemplateForm(organizationId, templateId, form, description, purposePackIds)

  override fun updateTemplateDetails(
    organizationId: String,
    templateId: String,
    title: String,
    description: String,
    purposePackIds: List<String>?,
  ) =
    libraryEditor.updateTemplateDetails(
      organizationId,
      templateId,
      title,
      description,
      purposePackIds,
    )

  override fun setTemplatePurposePacks(
    organizationId: String,
    templateId: String,
    purposePackIds: List<String>,
  ) = libraryEditor.setTemplatePurposePacks(organizationId, templateId, purposePackIds)

  override fun renameTemplate(
    organizationId: String,
    templateId: String,
    title: String,
    description: String,
  ) = libraryEditor.renameTemplate(organizationId, templateId, title, description)

  override fun deleteTemplate(organizationId: String, templateId: String) =
    libraryEditor.deleteTemplate(organizationId, templateId)

  override fun createPurposePack(
    organizationId: String,
    title: String,
    description: String,
    icon: String,
    pillar: ImpactPillar?,
    formTemplateIds: List<String>,
  ) =
    libraryEditor.createPurposePack(
      organizationId,
      title,
      description,
      icon,
      pillar,
      formTemplateIds,
    )

  override fun updatePurposePack(
    organizationId: String,
    packId: String,
    title: String,
    description: String,
    icon: String,
    pillar: ImpactPillar?,
    status: LibraryStatus,
    formTemplateIds: List<String>,
  ) =
    libraryEditor.updatePurposePack(
      organizationId,
      packId,
      title,
      description,
      icon,
      pillar,
      status,
      formTemplateIds,
    )

  override fun renamePurposePack(
    organizationId: String,
    packId: String,
    title: String,
    description: String,
  ) = libraryEditor.renamePurposePack(organizationId, packId, title, description)

  override fun deletePurposePack(organizationId: String, packId: String) =
    libraryEditor.deletePurposePack(organizationId, packId)

  override fun setGlobalEntryHidden(
    organizationId: String,
    globalEntryId: String,
    hidden: Boolean,
  ) = libraryEditor.setGlobalEntryHidden(organizationId, globalEntryId, hidden)
}

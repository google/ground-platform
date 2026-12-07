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

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.SurveyFormTemplates
import org.openforis.collectone.app.domain.model.library.LibraryConcept
import org.openforis.collectone.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.web.domain.usecase.ManageLibraryUseCase
import org.openforis.collectone.web.ui.formeditor.FormLibraryContext
import org.openforis.collectone.web.ui.text.toFallbackEnglish

/**
 * Saves what the Form editors add to a library: a new organization concept, or a Form as a
 * template. The ViewModel passes its [ManageLibraryUseCase] with each call.
 */
internal class FormLibraryContributions(
  private val librariesState: StateFlow<Map<String, OrganizationLibrary>>,
  private val libraryContext: StateFlow<FormLibraryContext>,
  private val scope: CoroutineScope,
) {
  fun addOrganizationConcept(
    manageLibraryUseCase: ManageLibraryUseCase?,
    concept: LibraryConcept,
  ): String? {
    val manage = manageLibraryUseCase ?: return "This survey has no organization dictionary."
    val organizationLibrary =
      librariesState.value[concept.organizationId] ?: OrganizationLibrary(concept.organizationId)
    manage.conceptError(concept, organizationLibrary, isNew = true)?.let {
      return it.toFallbackEnglish()
    }
    scope.launch { manage.saveConcept(concept) }
    return null
  }

  fun saveFormAsTemplate(
    manageLibraryUseCase: ManageLibraryUseCase?,
    form: EditorForm,
    title: String,
    description: String,
    toGlobal: Boolean,
  ): String? {
    val manage = manageLibraryUseCase ?: return "Templates can't be saved here."
    val (organizationId, refusal) = templateLibrary(manage, title, toGlobal)
    if (organizationId == null) return refusal
    val library = librariesState.value[organizationId] ?: OrganizationLibrary(organizationId)
    val template =
      SurveyFormTemplates.templateFrom(
        form = form,
        id = manage.newTemplateId(library, title),
        organizationId = organizationId,
        title = title,
        description = description,
      )
    scope.launch { manage.saveTemplate(template) }
    return null
  }

  private fun templateLibrary(
    manage: ManageLibraryUseCase,
    title: String,
    toGlobal: Boolean,
  ): Pair<String?, String?> {
    val context = libraryContext.value
    val organizationId =
      if (toGlobal) Organization.ALL_USERS_ID.takeIf { context.canSaveToGlobalLibrary }
      else context.library.organizationId.takeIf { context.canAddToDictionary }
    val refusal =
      when {
        organizationId == null && toGlobal ->
          "Only Managers of All users can add to the global library."
        organizationId == null -> "Only Managers of this survey's organization can save templates."
        else -> manage.titleError(title)?.toFallbackEnglish()
      }
    return if (refusal == null) organizationId to null else null to refusal
  }
}

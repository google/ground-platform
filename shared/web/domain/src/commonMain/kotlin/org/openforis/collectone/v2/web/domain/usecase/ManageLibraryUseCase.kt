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
package org.openforis.collectone.v2.web.domain.usecase

import org.openforis.collectone.v2.app.domain.model.DomainMessage
import org.openforis.collectone.v2.app.domain.model.FormTemplate
import org.openforis.collectone.v2.app.domain.model.ImpactPillar
import org.openforis.collectone.v2.app.domain.model.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.LibraryIds
import org.openforis.collectone.v2.app.domain.model.LibraryStatus
import org.openforis.collectone.v2.app.domain.model.LocalizedText
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationLibrary
import org.openforis.collectone.v2.app.domain.model.PurposePack
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.SurveyFormTemplates
import org.openforis.collectone.v2.app.domain.model.message
import org.openforis.collectone.v2.app.domain.repository.LibraryRepository
import org.openforis.collectone.v2.web.domain.model.OrganizationError

/**
 * Edits an organization's library in the organization editor's **Dictionary**, **Templates**, and
 * **Purposes** tabs. On the `"All users"` organization these edit the global library.
 *
 * Validation is pure so dialogs can show problems inline; writes go through
 * [LibraryRepository.updateLibrary], which also enforces the ownership rules. Callers check
 * [canEdit] first: only active Managers of the organization may edit its library.
 */
class ManageLibraryUseCase(private val libraryRepository: LibraryRepository) {
  /** Whether [email] may edit [organization]'s library (its active Managers only). */
  fun canEdit(organization: Organization, email: String): Boolean = organization.isManager(email)

  /**
   * Why the person signed in as [email] (nobody, unless [isSignedIn]) can't edit [organization]'s
   * library, or `null` if they can: the organization must exist and they must be signed in and one
   * of its active Managers (see [canEdit]).
   */
  fun editRefusal(organization: Organization?, isSignedIn: Boolean, email: String): EditRefusal? =
    when {
      organization == null -> EditRefusal.ORGANIZATION_NOT_FOUND
      isSignedIn && canEdit(organization, email) -> null
      else -> EditRefusal.MANAGERS_ONLY
    }

  /** Why [editRefusal] refuses an edit to an organization's library. */
  enum class EditRefusal {
    ORGANIZATION_NOT_FOUND,
    MANAGERS_ONLY,
  }

  /**
   * The ID of a new concept named [name] in [organizationId]'s library: `org.<organizationId>.
   * <name>`, or `<vocabulary>.<name>` in the global library.
   */
  fun conceptId(organizationId: String, name: String, vocabulary: String = ""): String =
    if (LibraryIds.isGlobalLibrary(organizationId)) {
      LibraryIds.globalConceptId(vocabulary.trim(), name.trim())
    } else {
      LibraryIds.organizationEntryId(organizationId, name.trim())
    }

  /**
   * Why [concept] can't be saved to [library], or `null` if it can. [isNew] is true when creating.
   *
   * Besides the ID and label, enforces the versioning rules: removing a code-list value isn't
   * allowed, and a stable concept's data type, unit, or aggregation can't change (that changes its
   * meaning, which needs a new concept).
   */
  fun conceptError(concept: LibraryConcept, library: OrganizationLibrary, isNew: Boolean): String? {
    LibraryIds.conceptIdError(concept.id, library.organizationId)?.let {
      return it
    }
    if (concept.label.isBlank) return "Enter a label."
    val existing = library.concept(concept.id)
    if (isNew && existing != null) return "A concept with the ID ${concept.id} already exists."
    if (!isNew && existing == null) return "This concept no longer exists."
    if (concept.dataType.hasCodeList && concept.codeList.isEmpty()) {
      return "Add at least one value to the list."
    }
    val codes = concept.codeList.map { it.code }
    if (codes.any { !LibraryIds.isValidName(it) }) {
      return "List values use lowercase letters, numbers, and underscores, for example oil_palm."
    }
    if (codes.toSet().size != codes.size) return "List values must be unique."
    if (concept.codeList.any { it.label.isBlank }) return "Enter a label for every list value."
    if (existing != null) {
      val removed = existing.codeList.map { it.code } - codes.toSet()
      if (removed.isNotEmpty()) {
        return "List values can't be removed (${removed.joinToString()}). Deprecate the concept " +
          "and create a new one instead."
      }
      val changesMeaning =
        existing.dataType != concept.dataType ||
          existing.unit != concept.unit ||
          existing.aggregation != concept.aggregation
      if (existing.status != LibraryStatus.DRAFT && changesMeaning) {
        return "Changing the data type, unit, or aggregation changes what the concept means. " +
          "Create a new concept instead."
      }
    }
    return null
  }

  /**
   * Creates or updates [concept] in its organization's library (after [conceptError]). Updates that
   * change anything but the status increment the version.
   */
  suspend fun saveConcept(concept: LibraryConcept): OrganizationLibrary? =
    libraryRepository.updateLibrary(concept.organizationId) { library ->
      val existing = library.concept(concept.id)
      if (existing == null) {
        library.copy(
          concepts = library.concepts + concept.copy(version = concept.version.coerceAtLeast(1))
        )
      } else {
        val contentChanged =
          existing.copy(status = concept.status, version = concept.version) != concept
        val saved = concept.copy(version = existing.version + if (contentChanged) 1 else 0)
        library.copy(concepts = library.concepts.map { if (it.id == concept.id) saved else it })
      }
    }

  /** Why [conceptId] can't be deleted from [library], or `null` if it can (drafts only). */
  fun deleteConceptError(library: OrganizationLibrary, conceptId: String): DomainMessage? {
    val concept = library.concept(conceptId) ?: return OrganizationError.CONCEPT_MISSING.message()
    return if (concept.status == LibraryStatus.DRAFT) null
    else OrganizationError.CONCEPT_NOT_DRAFT.message()
  }

  /** Deletes the draft concept [conceptId] from [organizationId]'s library. */
  suspend fun deleteConcept(organizationId: String, conceptId: String): OrganizationLibrary? =
    libraryRepository.updateLibrary(organizationId) { library ->
      if (deleteConceptError(library, conceptId) != null) library
      else library.copy(concepts = library.concepts.filterNot { it.id == conceptId })
    }

  /** Sets the lifecycle status of [conceptId]. */
  suspend fun setConceptStatus(
    organizationId: String,
    conceptId: String,
    status: LibraryStatus,
  ): OrganizationLibrary? =
    libraryRepository.updateLibrary(organizationId) { library ->
      library.copy(
        concepts = library.concepts.map { if (it.id == conceptId) it.copy(status = status) else it }
      )
    }

  /** Why [title] isn't a valid template or Purpose Pack title, or `null`. */
  fun titleError(title: String): String? = if (title.isBlank()) "Enter a title." else null

  /**
   * The ID of a new template titled [title] in [library]: `org.<organizationId>.<name>` (or
   * `<name>` in the global library), with `_2`, `_3`, … added when a template or Purpose Pack
   * already uses it (they share hidden-entry IDs).
   */
  fun newTemplateId(library: OrganizationLibrary, title: String): String =
    newEntryId(library, LibraryIds.nameFrom(title, "template"))

  /**
   * The ID of a new Purpose Pack titled [title] in [library]: `org.<organizationId>.<name>` (or
   * `<name>` in the global library), with `_2`, `_3`, … added when a template or Purpose Pack
   * already uses it.
   */
  fun newPurposePackId(library: OrganizationLibrary, title: String): String =
    newEntryId(library, LibraryIds.nameFrom(title, "purpose"))

  /** The first free entry ID of [library] for [name], `name`, `name_2`, `name_3`, …. */
  private fun newEntryId(library: OrganizationLibrary, name: String): String {
    val taken = (library.formTemplates.map { it.id } + library.purposePacks.map { it.id }).toSet()
    fun idFor(candidate: String) =
      if (library.isGlobal) candidate
      else LibraryIds.organizationEntryId(library.organizationId, candidate)
    var candidate = name
    var n = 2
    // "org" is reserved for organization IDs, so it can't be a global entry ID.
    while (
      idFor(candidate) in taken ||
        LibraryIds.entryIdError(idFor(candidate), library.organizationId) != null
    ) {
      candidate = "${name}_${n++}"
    }
    return idFor(candidate)
  }

  /**
   * A new English-only template for [organizationId] titled [title] (trimmed), with a fresh ID in
   * [library] and a Form holding [questions]. A blank [description] stays empty rather than
   * becoming an empty English translation.
   */
  fun newTemplate(
    library: OrganizationLibrary,
    organizationId: String,
    title: String,
    description: String,
    questions: List<EditorQuestion>,
  ): FormTemplate {
    val trimmedTitle = title.trim()
    return FormTemplate(
      id = newTemplateId(library, title),
      organizationId = organizationId,
      title = LocalizedText.en(trimmedTitle),
      description = englishOrEmpty(description),
      form =
        EditorForm(
          formId = "form-${LibraryIds.nameFrom(trimmedTitle, "template")}",
          title = trimmedTitle,
          questions = questions,
        ),
    )
  }

  /**
   * A new stable, English-only Purpose Pack for [organizationId] titled [title] (trimmed), with a
   * fresh ID in [library], offering [formTemplateIds].
   */
  fun newPurposePack(
    library: OrganizationLibrary,
    organizationId: String,
    title: String,
    description: String,
    icon: String,
    pillar: ImpactPillar?,
    formTemplateIds: List<String>,
  ): PurposePack =
    PurposePack(
      id = newPurposePackId(library, title),
      organizationId = organizationId,
      title = LocalizedText.en(title.trim()),
      description = englishOrEmpty(description),
      icon = icon.trim(),
      pillar = pillar,
      status = LibraryStatus.STABLE,
      formTemplateIds = formTemplateIds,
    )

  /**
   * [pack] with the given fields. Editing replaces its title and description with English-only text
   * (other translations are dropped) and keeps everything not edited here, such as its programs and
   * starter templates.
   */
  fun editedPurposePack(
    pack: PurposePack,
    title: String,
    description: String,
    icon: String,
    pillar: ImpactPillar?,
    status: LibraryStatus,
    formTemplateIds: List<String>,
  ): PurposePack =
    pack.copy(
      title = LocalizedText.en(title.trim()),
      description = englishOrEmpty(description),
      icon = icon.trim(),
      pillar = pillar,
      status = status,
      formTemplateIds = formTemplateIds,
    )

  /**
   * The Purpose Pack [packId] of [library] to apply an edit to. A pack that's no longer in the
   * library (deleted meanwhile) is started again for [organizationId] with the same ID and the
   * English [title] (trimmed), so saving the edit stores it as a new pack.
   */
  fun purposePackToEdit(
    library: OrganizationLibrary,
    organizationId: String,
    packId: String,
    title: String,
  ): PurposePack =
    library.purposePack(packId)
      ?: PurposePack(
        id = packId,
        organizationId = organizationId,
        title = LocalizedText.en(title.trim()),
      )

  private fun englishOrEmpty(text: String): LocalizedText =
    text.trim().let { if (it.isEmpty()) LocalizedText() else LocalizedText.en(it) }

  /** Adds or updates [pack] in its organization's library. */
  suspend fun savePurposePack(pack: PurposePack): OrganizationLibrary? =
    libraryRepository.updateLibrary(pack.organizationId) { library ->
      val existing = library.purposePack(pack.id)
      if (existing == null) {
        library.copy(purposePacks = library.purposePacks + pack)
      } else {
        library.copy(purposePacks = library.purposePacks.map { if (it.id == pack.id) pack else it })
      }
    }

  /**
   * Adds [template] (a new ID from [newTemplateId]) or updates an existing template with the same
   * ID in its organization's library. Returns the stored library, or `null` if it couldn't be
   * saved.
   */
  suspend fun saveTemplate(template: FormTemplate): OrganizationLibrary? =
    libraryRepository.updateLibrary(template.organizationId) { it.withTemplate(template) }

  /**
   * Saves [template] like [saveTemplate] and, in the same write, lists it in exactly the Purpose
   * Packs [purposePackIds] of its library (adding it to those and removing it from the others).
   */
  suspend fun saveTemplate(
    template: FormTemplate,
    purposePackIds: List<String>,
  ): OrganizationLibrary? =
    libraryRepository.updateLibrary(template.organizationId) { library ->
      val updated = library.withTemplate(template)
      updated.copy(
        purposePacks = updated.purposePacks.withTemplateIn(template.id, purposePackIds.toSet())
      )
    }

  /**
   * Stores the new [template] (from [newTemplate]) like [saveTemplate], then, unless
   * [purposePackIds] is empty, lists it in exactly those Purpose Packs of its library in a second
   * write (see [setTemplatePurposePacks]). Returns the library as last stored, or `null` if the
   * last write failed.
   */
  suspend fun createTemplate(
    template: FormTemplate,
    purposePackIds: List<String>,
  ): OrganizationLibrary? {
    val saved = saveTemplate(template)
    return if (purposePackIds.isEmpty()) {
      saved
    } else {
      setTemplatePurposePacks(template.organizationId, template.id, purposePackIds)
    }
  }

  private fun OrganizationLibrary.withTemplate(template: FormTemplate): OrganizationLibrary =
    if (formTemplate(template.id) == null) {
      copy(formTemplates = formTemplates + template)
    } else {
      copy(formTemplates = formTemplates.map { if (it.id == template.id) template else it })
    }

  /** These packs with [templateId] listed in exactly those of [packIds]. */
  private fun List<PurposePack>.withTemplateIn(
    templateId: String,
    packIds: Set<String>,
  ): List<PurposePack> = map { pack ->
    val hasTemplate = templateId in pack.formTemplateIds
    when {
      pack.id in packIds && !hasTemplate ->
        pack.copy(formTemplateIds = pack.formTemplateIds + templateId)
      pack.id !in packIds && hasTemplate ->
        pack.copy(formTemplateIds = pack.formTemplateIds - templateId)
      else -> pack
    }
  }

  /**
   * Template [templateId] of [library] after its Form was edited in the Form editor, or a new
   * template for [organizationId] when [templateId] is `null` (or no longer in [library]): [form]
   * made portable (see [SurveyFormTemplates.edited]), titled after the Form and described by
   * [description]. Validate with [templateFormError] first.
   */
  fun editedTemplate(
    library: OrganizationLibrary,
    organizationId: String,
    templateId: String?,
    form: EditorForm,
    description: String,
  ): FormTemplate {
    val base =
      templateId?.let(library::formTemplate)
        ?: newTemplate(library, organizationId, form.title, description, emptyList())
    return SurveyFormTemplates.edited(base, form, form.title, description)
  }

  /**
   * Why a template Form edited in the Form editor can't be saved (it needs a title, and every
   * question a label), or `null` if it can.
   */
  fun templateFormError(form: EditorForm): TemplateFormError? =
    when {
      form.title.isBlank() -> TemplateFormError.MISSING_TITLE
      form.questions.any { it.label.isBlank() } -> TemplateFormError.UNLABELED_QUESTION
      else -> null
    }

  /** Why [templateFormError] rejects a template Form. */
  enum class TemplateFormError {
    MISSING_TITLE,
    UNLABELED_QUESTION,
  }

  /** Renames the template [templateId] and replaces its English description. */
  suspend fun renameTemplate(
    organizationId: String,
    templateId: String,
    title: String,
    description: String,
  ): OrganizationLibrary? = updateTemplateDetails(organizationId, templateId, title, description)

  /**
   * Updates [templateId]'s title, description, and optionally syncs its associated Purpose Packs
   * bidirectionally.
   */
  suspend fun updateTemplateDetails(
    organizationId: String,
    templateId: String,
    title: String,
    description: String,
    purposePackIds: List<String>? = null,
  ): OrganizationLibrary? =
    libraryRepository.updateLibrary(organizationId) { library ->
      val updatedTemplates =
        library.formTemplates.map {
          if (it.id == templateId) {
            it.copy(
              title = it.title.with(LocalizedText.DEFAULT_LANGUAGE, title.trim()),
              description = it.description.with(LocalizedText.DEFAULT_LANGUAGE, description.trim()),
            )
          } else {
            it
          }
        }
      val updatedPacks =
        purposePackIds?.let { library.purposePacks.withTemplateIn(templateId, it.toSet()) }
          ?: library.purposePacks
      library.copy(formTemplates = updatedTemplates, purposePacks = updatedPacks)
    }

  /** Updates the Purpose Packs that include [templateId] in their [PurposePack.formTemplateIds]. */
  suspend fun setTemplatePurposePacks(
    organizationId: String,
    templateId: String,
    purposePackIds: List<String>,
  ): OrganizationLibrary? =
    libraryRepository.updateLibrary(organizationId) { library ->
      library.copy(
        purposePacks = library.purposePacks.withTemplateIn(templateId, purposePackIds.toSet())
      )
    }

  /** Deletes the template [templateId] and removes it from the library's Purpose Packs. */
  suspend fun deleteTemplate(organizationId: String, templateId: String): OrganizationLibrary? =
    libraryRepository.updateLibrary(organizationId) { library ->
      library.copy(
        formTemplates = library.formTemplates.filterNot { it.id == templateId },
        purposePacks =
          library.purposePacks.map { pack ->
            pack.copy(formTemplateIds = pack.formTemplateIds - templateId)
          },
      )
    }

  /** Renames the Purpose Pack [packId] and replaces its English description. */
  suspend fun renamePurposePack(
    organizationId: String,
    packId: String,
    title: String,
    description: String,
  ): OrganizationLibrary? =
    libraryRepository.updateLibrary(organizationId) { library ->
      library.copy(
        purposePacks =
          library.purposePacks.map {
            if (it.id == packId) {
              it.copy(
                title = it.title.with(LocalizedText.DEFAULT_LANGUAGE, title.trim()),
                description =
                  it.description.with(LocalizedText.DEFAULT_LANGUAGE, description.trim()),
              )
            } else {
              it
            }
          }
      )
    }

  /** Deletes the Purpose Pack [packId]. */
  suspend fun deletePurposePack(organizationId: String, packId: String): OrganizationLibrary? =
    libraryRepository.updateLibrary(organizationId) { library ->
      library.copy(purposePacks = library.purposePacks.filterNot { it.id == packId })
    }

  /**
   * Hides or shows the global template or Purpose Pack [globalEntryId] in [organizationId]'s
   * pickers. The global library itself can't hide entries, and only global IDs can be hidden.
   */
  suspend fun setGlobalEntryHidden(
    organizationId: String,
    globalEntryId: String,
    hidden: Boolean,
  ): OrganizationLibrary? {
    if (LibraryIds.isGlobalLibrary(organizationId) || !LibraryIds.isGlobalId(globalEntryId)) {
      return null
    }
    return libraryRepository.updateLibrary(organizationId) { library ->
      val ids = library.settings.hiddenGlobalEntryIds
      library.copy(
        settings =
          library.settings.copy(
            hiddenGlobalEntryIds = if (hidden) ids + globalEntryId else ids - globalEntryId
          )
      )
    }
  }
}

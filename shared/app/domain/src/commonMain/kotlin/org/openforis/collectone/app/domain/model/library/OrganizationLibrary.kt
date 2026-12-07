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
package org.openforis.collectone.app.domain.model.library

/**
 * A named export with a fixed output schema (`openforis.collectone.v1.library.ExportProfileDef`).
 * Questions are located through their concept links, so a profile works across differently worded
 * Forms.
 */
data class ExportProfile(
  val id: String,
  val organizationId: String,
  val title: LocalizedText,
  /** Output format (`"geojson"`, `"csv"`, …). */
  val format: String,
  /** Output field name to concept ID. */
  val fieldConcepts: Map<String, String> = emptyMap(),
  val status: LibraryStatus = LibraryStatus.DRAFT,
)

/**
 * Per-organization library preferences
 * (`openforis.collectone.v1.library.OrganizationLibrarySettings`).
 */
data class OrganizationLibrarySettings(
  /**
   * Global template and Purpose Pack IDs hidden from the organization's pickers. Global concepts
   * can't be hidden.
   */
  val hiddenGlobalEntryIds: Set<String> = emptySet()
)

/**
 * Everything one organization's library holds. The `"All users"` organization's library is the
 * global library.
 *
 * Stored per organization (`organizations/{organizationId}/concepts`, `/form_templates`,
 * `/purpose_packs`, `/export_profiles`) rather than inline on [Organization].
 */
data class OrganizationLibrary(
  val organizationId: String,
  val concepts: List<LibraryConcept> = emptyList(),
  val formTemplates: List<FormTemplate> = emptyList(),
  val purposePacks: List<PurposePack> = emptyList(),
  val exportProfiles: List<ExportProfile> = emptyList(),
  val settings: OrganizationLibrarySettings = OrganizationLibrarySettings(),
) {
  /** Whether this is the global library owned by `"All users"`. */
  val isGlobal: Boolean
    get() = LibraryIds.isGlobalLibrary(organizationId)

  fun concept(id: String): LibraryConcept? = concepts.firstOrNull { it.id == id }

  fun formTemplate(id: String): FormTemplate? = formTemplates.firstOrNull { it.id == id }

  fun purposePack(id: String): PurposePack? = purposePacks.firstOrNull { it.id == id }

  fun exportProfile(id: String): ExportProfile? = exportProfiles.firstOrNull { it.id == id }

  /**
   * This library with each template's version increased when its title, description, or form
   * differs from the same template in [previous] (versions never go back). See `TemplateVersioning`
   * for the server-side equivalent.
   */
  fun withTemplateVersionsFrom(previous: OrganizationLibrary): OrganizationLibrary {
    val before = previous.formTemplates.associateBy { it.id }
    return copy(
      formTemplates =
        formTemplates.map { template ->
          val old = before[template.id] ?: return@map template
          val unchanged = template.copy(version = old.version, status = old.status) == old
          template.copy(
            version =
              if (unchanged) maxOf(template.version, old.version)
              else maxOf(template.version, old.version + 1)
          )
        }
    )
  }

  /**
   * Why this library's entries break the ownership rules, or `null` when they don't: every entry
   * must be owned by [organizationId] and carry an ID valid for this library (no shadowing), IDs
   * must be unique per kind, and template and Purpose Pack IDs must not collide (they share
   * [OrganizationLibrarySettings.hiddenGlobalEntryIds]).
   */
  fun integrityError(): String? = findOwnershipOrIdError() ?: findDuplicateIdError()

  private fun findOwnershipOrIdError(): String? {
    val entries =
      concepts.map { Triple("concept", it.id, it.organizationId) } +
        formTemplates.map { Triple("template", it.id, it.organizationId) } +
        purposePacks.map { Triple("purpose", it.id, it.organizationId) } +
        exportProfiles.map { Triple("export profile", it.id, it.organizationId) }
    for ((kind, id, owner) in entries) {
      if (owner != organizationId) return "The $kind \"$id\" belongs to another organization."
      val error =
        if (kind == "concept") LibraryIds.conceptIdError(id, organizationId)
        else LibraryIds.entryIdError(id, organizationId)
      if (error != null) return error
    }
    return null
  }

  private fun findDuplicateIdError(): String? {
    val idGroups =
      listOf(
        concepts.map { it.id },
        formTemplates.map { it.id } + purposePacks.map { it.id },
        exportProfiles.map { it.id },
      )
    val duplicateId = idGroups.firstNotNullOfOrNull { ids ->
      ids.groupBy { it }.entries.firstOrNull { it.value.size > 1 }?.key
    }
    return duplicateId?.let { "The ID \"$it\" is used more than once." }
  }
}

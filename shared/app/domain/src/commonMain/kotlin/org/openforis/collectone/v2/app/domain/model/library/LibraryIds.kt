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
package org.openforis.collectone.v2.app.domain.model.library

import org.openforis.collectone.v2.app.domain.model.Organization

/**
 * ID rules of organization libraries (see `docs/technical/model/library/01-concepts.md`, "IDs and
 * Versioning"):
 * - Global concepts: `<vocabulary>.<name>` (e.g. `eudr.commodity`).
 * - Global templates, Purpose Packs, and export profiles: `<name>` (e.g. `eudr_due_diligence`).
 * - Organization entries of every kind: `org.<organizationId>.<name>`, so organizations can never
 *   redefine a global ID (no shadowing) and every reference names its owner.
 *
 * Names and vocabularies are lowercase snake case (`[a-z][a-z0-9_]*`); `org` is reserved.
 */
object LibraryIds {
  /** Prefix of every organization entry ID. */
  const val ORGANIZATION_PREFIX = "org."

  private val NAME = Regex("^[a-z][a-z0-9_]*$")

  /** Whether [name] is a valid entry name or vocabulary. */
  fun isValidName(name: String): Boolean = NAME.matches(name)

  /** Whether [organizationId] owns the global library. */
  fun isGlobalLibrary(organizationId: String?): Boolean =
    organizationId == Organization.ALL_USERS_ID

  /** Whether [id] is a global (not organization-prefixed) entry ID. */
  fun isGlobalId(id: String): Boolean = !id.startsWith(ORGANIZATION_PREFIX)

  /** `org.<organizationId>.<name>`. */
  fun organizationEntryId(organizationId: String, name: String): String =
    "$ORGANIZATION_PREFIX$organizationId.$name"

  /** `<vocabulary>.<name>`. */
  fun globalConceptId(vocabulary: String, name: String): String = "$vocabulary.$name"

  /** Owning organization ID of an organization entry ID, or `null` for a global ID. */
  fun organizationIdOf(id: String): String? {
    if (isGlobalId(id)) return null
    val rest = id.removePrefix(ORGANIZATION_PREFIX)
    return rest.substringBeforeLast('.', missingDelimiterValue = "").ifEmpty { null }
  }

  /** Name part of [id] (after the last `.`). */
  fun nameOf(id: String): String = id.substringAfterLast('.')

  /** Vocabulary of a global concept ID, or `null` for organization IDs. */
  fun vocabularyOf(id: String): String? = if (isGlobalId(id)) id.substringBefore('.') else null

  /** Whether [id] is a valid global concept ID (`<vocabulary>.<name>`). */
  fun isValidGlobalConceptId(id: String): Boolean {
    val parts = id.split('.')
    return parts.size == 2 && parts[0] != "org" && parts.all(::isValidName)
  }

  /** Whether [id] is a valid global template, Purpose Pack, or export profile ID (`<name>`). */
  fun isValidGlobalEntryId(id: String): Boolean = isValidName(id) && id != "org"

  /** Whether [id] is a valid entry ID of [organizationId] (`org.<organizationId>.<name>`). */
  fun isValidOrganizationEntryId(id: String, organizationId: String): Boolean {
    val prefix = "$ORGANIZATION_PREFIX$organizationId."
    return organizationId.isNotBlank() &&
      id.startsWith(prefix) &&
      isValidName(id.removePrefix(prefix))
  }

  /** Why [id] isn't a valid concept ID in [libraryOrganizationId]'s library, or `null`. */
  fun conceptIdError(id: String, libraryOrganizationId: String): String? =
    if (isGlobalLibrary(libraryOrganizationId)) {
      if (isValidGlobalConceptId(id)) null
      else "Global concept IDs look like vocabulary.name, for example eudr.commodity."
    } else {
      if (isValidOrganizationEntryId(id, libraryOrganizationId)) null
      else "Concept IDs in this organization start with org.$libraryOrganizationId."
    }

  /**
   * Why [id] isn't a valid template, Purpose Pack, or export profile ID in
   * [libraryOrganizationId]'s library, or `null`.
   */
  fun entryIdError(id: String, libraryOrganizationId: String): String? =
    if (isGlobalLibrary(libraryOrganizationId)) {
      if (isValidGlobalEntryId(id)) null
      else "Global IDs use lowercase letters, numbers, and underscores, for example eudr_plots."
    } else {
      if (isValidOrganizationEntryId(id, libraryOrganizationId)) null
      else "IDs in this organization start with org.$libraryOrganizationId."
    }

  /** A valid name derived from free text (`"Cherry delivery (kg)"` → `cherry_delivery_kg`). */
  fun nameFrom(text: String, fallback: String = "entry"): String {
    val slug =
      LibraryText.fold(text)
        .map { if (it in 'a'..'z' || it in '0'..'9') it else '_' }
        .joinToString("")
        .replace(Regex("_+"), "_")
        .trim('_')
        .take(48)
        .trimEnd('_')
    return when {
      slug.isEmpty() -> fallback
      slug.first().isDigit() -> "n_$slug"
      else -> slug
    }
  }
}

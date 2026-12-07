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
package org.openforis.collectone.app.domain.model.editor

/**
 * These details with language [code] among the supported ones. Codes are stored trimmed and in
 * lower case; the first language added also becomes the default. A blank [code] changes nothing.
 */
fun SurveyDetails.withSupportedLanguage(code: String): SurveyDetails {
  val normalized = code.trim().lowercase()
  if (normalized.isEmpty()) return this
  return copy(
    supportedLanguages =
      if (normalized in supportedLanguages) supportedLanguages else supportedLanguages + normalized,
    defaultLanguage = defaultLanguage.ifEmpty { normalized },
  )
}

/**
 * These details without supported language [code], compared ignoring case. When it was the default
 * language, the first remaining language becomes the default (none if no language remains).
 */
fun SurveyDetails.withoutSupportedLanguage(code: String): SurveyDetails {
  val normalized = code.trim().lowercase()
  val remaining = supportedLanguages.filterNot { it.lowercase() == normalized }
  return copy(
    supportedLanguages = remaining,
    defaultLanguage =
      if (defaultLanguage.lowercase() == normalized) remaining.firstOrNull() ?: ""
      else defaultLanguage,
  )
}

/**
 * These details with language [code] as the default, adding it to the supported languages when it
 * isn't one yet. A blank [code] changes nothing.
 */
fun SurveyDetails.withDefaultLanguage(code: String): SurveyDetails {
  val normalized = code.trim().lowercase()
  if (normalized.isEmpty()) return this
  return copy(
    defaultLanguage = normalized,
    supportedLanguages =
      if (normalized in supportedLanguages) supportedLanguages else supportedLanguages + normalized,
  )
}

/** These details with purpose pack [packId] removed if the survey has it, added otherwise. */
fun SurveyDetails.withPurposeToggled(packId: String): SurveyDetails =
  copy(purposeIds = if (packId in purposeIds) purposeIds - packId else purposeIds + packId)

/** These details with program [programId] removed if the survey has it, added otherwise. */
fun SurveyDetails.withProgramToggled(programId: String): SurveyDetails =
  copy(programIds = if (programId in programIds) programIds - programId else programIds + programId)

/**
 * These details with imagery source [sourceId] removed if the survey enables it, added otherwise.
 */
fun SurveyDetails.withImagerySourceToggled(sourceId: String): SurveyDetails =
  copy(
    imagerySourceIds =
      if (sourceId in imagerySourceIds) imagerySourceIds - sourceId else imagerySourceIds + sourceId
  )

/** These details with purpose pack [packId] and [programIds] added, each listed once. */
fun SurveyDetails.withPurpose(packId: String, programIds: List<String>): SurveyDetails =
  copy(
    purposeIds = (purposeIds + packId).distinct(),
    programIds = (this.programIds + programIds).distinct(),
  )

/** This sharing with the collaborator invited as [email] given [role]. */
fun SharingSettings.withCollaboratorRole(email: String, role: CollaboratorRole): SharingSettings =
  copy(collaborators = collaborators.map { if (it.email == email) it.copy(role = role) else it })

/** This sharing without the collaborator invited as [email]. */
fun SharingSettings.withoutCollaborator(email: String): SharingSettings =
  copy(collaborators = collaborators.filterNot { it.email == email })

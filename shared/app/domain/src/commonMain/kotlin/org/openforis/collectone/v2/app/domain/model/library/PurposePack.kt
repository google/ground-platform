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

/**
 * A choice in the survey-creation step "What will this data be used for?"
 * (`openforis.collectone.v1.library.PurposePackDef`): templates added to the new survey, export
 * profiles enabled by default, and goal mapping.
 */
data class PurposePack(
  val id: String,
  val organizationId: String,
  val title: LocalizedText,
  val description: LocalizedText = LocalizedText(),
  /** Material icon name shown in the picker. */
  val icon: String = "",
  val formTemplateIds: List<String> = emptyList(),
  val exportProfileIds: List<String> = emptyList(),
  val programIds: List<String> = emptyList(),
  val goals: List<String> = emptyList(),
  val pillar: ImpactPillar? = null,
  val status: LibraryStatus = LibraryStatus.DRAFT,
  /**
   * Starter templates offered after picking this purpose (e.g., EUDR or UK FRC). When empty, the
   * pack's own [formTemplateIds] and [exportProfileIds] are its only template; see
   * [effectiveStarterTemplates].
   */
  val starterTemplates: List<StarterTemplate> = emptyList(),
) {
  val isGlobal: Boolean
    get() = LibraryIds.isGlobalId(id)

  /**
   * The starter templates to choose from: [starterTemplates], or a single default one (ID `""`)
   * built from the pack's own templates and export profiles, presetting the pack's program when it
   * offers just one.
   */
  val effectiveStarterTemplates: List<StarterTemplate>
    get() = starterTemplates.ifEmpty {
      listOf(
        StarterTemplate(
          id = DEFAULT_STARTER_TEMPLATE_ID,
          title = title,
          description = description,
          formTemplateIds = formTemplateIds,
          exportProfileIds = exportProfileIds,
          programIds = listOfNotNull(programIds.singleOrNull()),
        )
      )
    }

  /** The starter template chosen when the purpose is picked: the first one. */
  val defaultStarterTemplate: StarterTemplate
    get() = effectiveStarterTemplates.first()

  /** Starter template [id], falling back to [defaultStarterTemplate] for unknown or blank IDs. */
  fun starterTemplate(id: String): StarterTemplate =
    effectiveStarterTemplates.firstOrNull { it.id == id } ?: defaultStarterTemplate

  /** Templates a survey using starter template [starterTemplateId] starts with. */
  fun formTemplateIdsFor(starterTemplateId: String): List<String> =
    starterTemplate(starterTemplateId).formTemplateIds

  /**
   * Export profiles enabled for a survey whose Forms were copied from [usedTemplateIds]: those of
   * every starter template whose Forms the survey uses, or the default template's when it uses none
   * (for example, Forms built from scratch).
   */
  fun exportProfileIdsFor(usedTemplateIds: Set<String>): List<String> =
    effectiveStarterTemplates
      .filter { starter -> starter.formTemplateIds.any { it in usedTemplateIds } }
      .ifEmpty { listOf(defaultStarterTemplate) }
      .flatMap { it.exportProfileIds }
      .distinct()

  companion object {
    /** ID of the default starter template of a pack without [starterTemplates]. */
    const val DEFAULT_STARTER_TEMPLATE_ID = ""
  }
}

/**
 * One starter template of a [PurposePack] (`openforis.collectone.v1.library.StarterTemplateDef`):
 * the forms, export profiles, and preset programs of one way of meeting the purpose (e.g., EUDR).
 */
data class StarterTemplate(
  /** Unique within the pack; stored as the survey's `starter_template_id`. */
  val id: String,
  val title: LocalizedText,
  val description: LocalizedText = LocalizedText(),
  val formTemplateIds: List<String> = emptyList(),
  val exportProfileIds: List<String> = emptyList(),
  /** Programs (of the pack's) preselected when this template is chosen. */
  val programIds: List<String> = emptyList(),
)

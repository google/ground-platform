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
package org.openforis.collectone.web.domain.model.editor

import org.openforis.collectone.app.domain.model.Organization

/** The 5 guided steps of the Open Foris Collect One Survey Creation Wizard. */
enum class CreateSurveyWizardStep(val stepNumber: Int) {
  OVERVIEW(stepNumber = 1),
  SURVEY_AREA(stepNumber = 2),
  MAP_FEATURES(stepNumber = 3),
  FORM_QUESTIONS(stepNumber = 4),
  SHARING(stepNumber = 5),
}

/** How the survey structure is initialized in Step 1 (`Overview`). */
enum class WizardStartMethod {
  FROM_SCRATCH,
  COPY_EXISTING,
}

/** How the primary Map layer's features are populated in Step 3 (`Map features`). */
enum class WizardMapFeatureSource(val tags: List<String> = emptyList()) {
  FIELD_FREEFORM(tags = listOf("Ground")),
  IMPORT_FILE,
}

/** Pure domain rules for Survey Creation Wizard defaults. */
object SurveyWizardRules {
  /**
   * Default collector consent statement populated when enabling general collector consent in the
   * wizard.
   */
  const val DEFAULT_COLLECTOR_CONSENT_TEXT: String =
    "I consent to share the field observations and geospatial data collected in this survey with " +
      "the organizing institution under its data governance policy."

  /**
   * The organization a new survey starts in: [defaultOrganizationId] (the one being browsed) if it
   * is a real organization, else the first one [ownerEmail] is a member of.
   */
  fun defaultOrganization(
    defaultOrganizationId: String?,
    organizations: List<Organization>,
    ownerEmail: String,
  ): Organization? =
    defaultOrganizationId
      ?.takeIf { it.isNotBlank() && it != Organization.ALL_USERS_ID }
      ?.let { id -> organizations.firstOrNull { it.id == id && !it.isSynthetic } }
      ?: organizations.firstOrNull { !it.isSynthetic && it.isMember(ownerEmail) }

  /**
   * The consent notice once consent is [required] or not: [current], or the default notice when
   * consent becomes required and no notice was written yet.
   */
  fun collectorConsentNotice(required: Boolean, current: String): String =
    if (required && current.isBlank()) DEFAULT_COLLECTOR_CONSENT_TEXT else current
}

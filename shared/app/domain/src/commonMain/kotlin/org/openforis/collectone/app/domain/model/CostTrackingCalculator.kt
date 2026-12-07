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
package org.openforis.collectone.app.domain.model

import org.openforis.collectone.app.domain.model.editor.Collaborator

/**
 * Usage and quota report for the platform console: what each survey, organization, and user holds
 * (forms, map features by origin, submissions, photos, collaborators) against the quota limits that
 * apply to them ([resolveEffectiveQuotaLimits]).
 *
 * A limit of 0 means unlimited, so a count is only a violation when the limit is positive and the
 * count exceeds it. Photos are counted from answer values that look like image file names or media
 * references, since submission previews don't carry question types.
 */
object CostTrackingCalculator {

  /** Counts photo attachments inside a [SubmissionPreviewItem]. */
  fun countPhotos(submission: SubmissionPreviewItem): Int =
    submission.fields.count { field ->
      val v = field.answerValue.trim().lowercase()
      v.endsWith(".jpg") ||
        v.endsWith(".jpeg") ||
        v.endsWith(".png") ||
        v.endsWith(".webp") ||
        v.startsWith("photo:") ||
        v.startsWith("media:")
    }

  /** Generates a complete platform resource and quota report from active domain entities. */
  fun calculatePlatformReport(
    organizations: List<Organization>,
    surveys: List<SurveyPreviewItem>,
    formsBySurvey: Map<String, List<FormPreviewItem>> = emptyMap(),
    entitiesBySurvey: Map<String, List<GeospatialEntityItem>> = emptyMap(),
    submissionsBySurvey: Map<String, List<SubmissionPreviewItem>> = emptyMap(),
    aclsBySurvey: Map<String, List<Collaborator>> = emptyMap(),
    globalQuotaLimits: QuotaLimitsConfig? = null,
  ): PlatformCostReport {
    val orgsById = organizations.associateBy { it.id }
    val surveySummaries = surveys.map { survey ->
      summarizeSurvey(
        survey = survey,
        org = survey.organizationId?.let { orgsById[it] },
        forms = formsBySurvey[survey.id].orEmpty(),
        entities = entitiesBySurvey[survey.id].orEmpty(),
        subs = submissionsBySurvey[survey.id].orEmpty(),
        acl = aclsBySurvey[survey.id].orEmpty(),
        globalQuotaLimits = globalQuotaLimits,
      )
    }
    val orgSummaries = summarizeOrganizations(organizations, surveySummaries)
    val allUserEmails = collectUserEmails(organizations, surveys, aclsBySurvey, submissionsBySurvey)
    val userSummaries = allUserEmails.map { email ->
      summarizeUser(
        email = email,
        surveys = surveys,
        entitiesBySurvey = entitiesBySurvey,
        submissionsBySurvey = submissionsBySurvey,
        aclsBySurvey = aclsBySurvey,
        defaultLimits = globalQuotaLimits ?: QuotaLimitsConfig.BASIC,
      )
    }
    val totalSubs = surveySummaries.sumOf { it.submissionCount }
    val totalEntities = surveySummaries.sumOf {
      it.predefinedEntityCount + it.adhocEntityCount + it.generatedEntityCount
    }
    val totalPhotos = surveySummaries.sumOf { it.photoCount }

    return PlatformCostReport(
      totalOrganizationsCount = orgSummaries.size,
      totalSurveysCount = surveys.size,
      totalSubmissionsCount = totalSubs,
      totalEntitiesCount = totalEntities,
      totalPhotosCount = totalPhotos,
      organizations =
        orgSummaries.sortedByDescending {
          it.submissionCount + it.predefinedEntityCount + it.generatedEntityCount + it.surveyCount
        },
      surveys =
        surveySummaries.sortedByDescending {
          it.submissionCount +
            it.predefinedEntityCount +
            it.generatedEntityCount +
            it.adhocEntityCount
        },
      users = userSummaries.sortedByDescending { it.submissionCount + it.adhocEntityCount },
    )
  }

  private fun summarizeSurvey(
    survey: SurveyPreviewItem,
    org: Organization?,
    forms: List<FormPreviewItem>,
    entities: List<GeospatialEntityItem>,
    subs: List<SubmissionPreviewItem>,
    acl: List<Collaborator>,
    globalQuotaLimits: QuotaLimitsConfig?,
  ): SurveyCostSummary {
    val hasOrg =
      (org != null && !org.isSynthetic) ||
        (!survey.organizationId.isNullOrBlank() &&
          survey.organizationId != Organization.ALL_USERS_ID)
    val effectiveLimits =
      resolveEffectiveQuotaLimits(
        global = globalQuotaLimits,
        organization = org?.quotaLimits,
        survey = survey.quotaLimits,
        hasOrganization = hasOrg,
      )
    val predefined = entities.count { !it.isFieldCreated && !it.isGenerated }
    val generated = entities.count { it.isGenerated }
    val adhoc = entities.count { it.isFieldCreated }
    val maxQuestions = forms.maxOfOrNull { it.questionCount } ?: 0
    val violations =
      collectSurveyViolations(
        limits = effectiveLimits,
        formCount = forms.size,
        maxQuestions = maxQuestions,
        predefined = predefined,
        generated = generated,
        aclUserCount = acl.size,
      )

    return SurveyCostSummary(
      surveyId = survey.id,
      surveyTitle = survey.title,
      organizationId = survey.organizationId,
      organizationName = org?.name ?: "Personal Survey",
      ownerEmail = survey.ownerEmail,
      effectiveQuotaLimits = effectiveLimits,
      formCount = forms.size,
      maxQuestionsInAnyForm = maxQuestions,
      maxPhotoQuestionsInAnyForm =
        0, // In preview, question types are aggregated into questionCount
      predefinedEntityCount = predefined,
      generatedEntityCount = generated,
      adhocEntityCount = adhoc,
      submissionCount = subs.size,
      photoCount = subs.sumOf { countPhotos(it) },
      aclUserCount = acl.size,
      violations = violations,
      warnings = emptyList(),
    )
  }

  private fun collectSurveyViolations(
    limits: QuotaLimitsConfig,
    formCount: Int,
    maxQuestions: Int,
    predefined: Int,
    generated: Int,
    aclUserCount: Int,
  ): List<String> = buildList {
    if (limits.maxFormsPerSurvey in 1 until formCount) {
      add("Forms limit exceeded ($formCount > ${limits.maxFormsPerSurvey})")
    }
    if (limits.maxQuestionsPerForm in 1 until maxQuestions) {
      add("Questions per form limit exceeded ($maxQuestions > ${limits.maxQuestionsPerForm})")
    }
    if (limits.maxPredefinedEntities in 1 until predefined) {
      add("Predefined entities limit exceeded ($predefined > ${limits.maxPredefinedEntities})")
    }
    if (limits.maxGeneratedEntities in 1 until generated) {
      add("Generated entities limit exceeded ($generated > ${limits.maxGeneratedEntities})")
    }
    if (limits.maxAclUsers in 1 until aclUserCount) {
      add("ACL users limit exceeded ($aclUserCount > ${limits.maxAclUsers})")
    }
  }

  private fun summarizeOrganizations(
    organizations: List<Organization>,
    surveySummaries: List<SurveyCostSummary>,
  ): List<OrganizationCostSummary> {
    val surveysByOrg = surveySummaries.groupBy { it.organizationId }
    return organizations
      .filterNot { it.isSynthetic }
      .map { org ->
        val orgSurveys = surveysByOrg[org.id].orEmpty()
        OrganizationCostSummary(
          organizationId = org.id,
          organizationName = org.name,
          tier = org.quotaLimits.tier.takeIf { it != QuotaTier.UNSPECIFIED } ?: QuotaTier.SPONSORED,
          surveyCount = orgSurveys.size,
          memberCount = org.activeMembers.size,
          predefinedEntityCount = orgSurveys.sumOf { it.predefinedEntityCount },
          generatedEntityCount = orgSurveys.sumOf { it.generatedEntityCount },
          submissionCount = orgSurveys.sumOf { it.submissionCount },
          photoCount = orgSurveys.sumOf { it.photoCount },
          violations = orgSurveys.flatMap { s -> s.violations.map { "${s.surveyTitle}: $it" } },
          warnings = orgSurveys.flatMap { s -> s.warnings.map { "${s.surveyTitle}: $it" } },
        )
      }
  }

  private fun collectUserEmails(
    organizations: List<Organization>,
    surveys: List<SurveyPreviewItem>,
    aclsBySurvey: Map<String, List<Collaborator>>,
    submissionsBySurvey: Map<String, List<SubmissionPreviewItem>>,
  ): Set<String> = buildSet {
    surveys.forEach { survey ->
      if (survey.ownerEmail.isNotBlank()) add(survey.ownerEmail)
      aclsBySurvey[survey.id].orEmpty().forEach { if (it.email.isNotBlank()) add(it.email) }
      submissionsBySurvey[survey.id].orEmpty().forEach {
        if (it.collectorEmail.isNotBlank()) add(it.collectorEmail)
      }
    }
    organizations.forEach { org ->
      org.members.forEach { if (it.email.isNotBlank()) add(it.email) }
    }
  }

  private fun summarizeUser(
    email: String,
    surveys: List<SurveyPreviewItem>,
    entitiesBySurvey: Map<String, List<GeospatialEntityItem>>,
    submissionsBySurvey: Map<String, List<SubmissionPreviewItem>>,
    aclsBySurvey: Map<String, List<Collaborator>>,
    defaultLimits: QuotaLimitsConfig,
  ): UserCostSummary {
    val ownedSurveys = surveys.filter { it.ownerEmail.equals(email, ignoreCase = true) }
    val activeSurveys = surveys.filter { survey ->
      survey.ownerEmail.equals(email, ignoreCase = true) ||
        aclsBySurvey[survey.id].orEmpty().any { it.email.equals(email, ignoreCase = true) } ||
        submissionsBySurvey[survey.id].orEmpty().any {
          it.collectorEmail.equals(email, ignoreCase = true)
        }
    }
    val allUserSubs =
      submissionsBySurvey.values.flatten().filter {
        it.collectorEmail.equals(email, ignoreCase = true)
      }
    val allUserEntities =
      entitiesBySurvey.values.flatten().filter { entity ->
        entity.isFieldCreated &&
          entity.submissions.any { it.collectorEmail.equals(email, ignoreCase = true) }
      }
    val violations = buildList {
      if (defaultLimits.maxSurveysPerOwner in 1 until ownedSurveys.size) {
        add(
          "Owned surveys quota exceeded (${ownedSurveys.size} > ${defaultLimits.maxSurveysPerOwner})"
        )
      }
      if (defaultLimits.maxSurveysPerUser in 1 until activeSurveys.size) {
        add(
          "Joined surveys quota exceeded (${activeSurveys.size} > ${defaultLimits.maxSurveysPerUser})"
        )
      }
      if (defaultLimits.maxAdhocEntitiesPerUser in 1 until allUserEntities.size) {
        add(
          "Ad-hoc entities quota exceeded (${allUserEntities.size} > ${defaultLimits.maxAdhocEntitiesPerUser})"
        )
      }
    }
    return UserCostSummary(
      userEmail = email,
      displayName = email.substringBefore("@").replace(".", " ").capitalizeWords(),
      ownedSurveyCount = ownedSurveys.size,
      activeSurveyCount = activeSurveys.size,
      adhocEntityCount = allUserEntities.size,
      submissionCount = allUserSubs.size,
      photoCount = allUserSubs.sumOf { countPhotos(it) },
      violations = violations,
      warnings = emptyList(),
    )
  }

  private fun String.capitalizeWords(): String =
    split(" ").joinToString(" ") { word ->
      word.lowercase().replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}

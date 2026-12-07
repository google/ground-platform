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

/** Tier classification applied to users, organizations, and surveys. */
enum class QuotaTier {
  UNSPECIFIED,
  BASIC,
  SPONSORED,
}

/**
 * Fine-grained resource quota limits governing survey creation, collaborator access, and
 * operational field collection across global, organization, and survey scopes.
 */
data class QuotaLimitsConfig(
  val tier: QuotaTier = QuotaTier.UNSPECIFIED,
  val maxSurveysPerOwner: Int = 0,
  val maxFormsPerSurvey: Int = 0,
  val maxQuestionsPerForm: Int = 0,
  val maxPhotoQuestionsPerForm: Int = 0,
  val maxPredefinedEntities: Int = 0,
  val maxAclUsers: Int = 0,
  val maxSurveysPerUser: Int = 0,
  val maxAdhocEntitiesPerUser: Int = 0,
  val maxSubmissionsPerEntityPerUser: Int = 0,
  val maxGeneratedEntities: Int = 0,
  val maxAreaVertices: Int = 0,
) {
  companion object {
    /**
     * Default Basic Tier quotas from docs/technical/model/survey/04-access-control-and-quotas.md.
     */
    val BASIC =
      QuotaLimitsConfig(
        tier = QuotaTier.BASIC,
        maxSurveysPerOwner = 5,
        maxFormsPerSurvey = 5,
        maxQuestionsPerForm = 10,
        maxPhotoQuestionsPerForm = 1,
        maxPredefinedEntities = 1_000,
        maxAclUsers = 10,
        maxSurveysPerUser = 5,
        maxAdhocEntitiesPerUser = 100,
        maxSubmissionsPerEntityPerUser = 10,
        maxGeneratedEntities = 10_000,
        maxAreaVertices = 5_000,
      )

    /** Default Sponsored Tier quotas for verified institutions and high-volume surveys. */
    val SPONSORED =
      QuotaLimitsConfig(
        tier = QuotaTier.SPONSORED,
        maxSurveysPerOwner = 100,
        maxFormsPerSurvey = 10,
        maxQuestionsPerForm = 50,
        maxPhotoQuestionsPerForm = 10,
        maxPredefinedEntities = 10_000,
        maxAclUsers = 50,
        maxSurveysPerUser = 100,
        maxAdhocEntitiesPerUser = 200,
        maxSubmissionsPerEntityPerUser = 50,
        maxGeneratedEntities = 100_000,
        maxAreaVertices = 50_000,
      )

    fun forTier(tier: QuotaTier): QuotaLimitsConfig =
      when (tier) {
        QuotaTier.SPONSORED -> SPONSORED
        QuotaTier.BASIC,
        QuotaTier.UNSPECIFIED -> BASIC
      }
  }
}

/**
 * Resolves effective quota limits by hierarchically cascading: Default Tier Baseline -> Global
 * Overrides -> Organization Overrides -> Survey Overrides.
 */
fun resolveEffectiveQuotaLimits(
  global: QuotaLimitsConfig? = null,
  organization: QuotaLimitsConfig? = null,
  survey: QuotaLimitsConfig? = null,
  hasOrganization: Boolean = false,
): QuotaLimitsConfig {
  val effectiveTier =
    survey?.tier?.takeIf { it != QuotaTier.UNSPECIFIED }
      ?: organization?.tier?.takeIf { it != QuotaTier.UNSPECIFIED }
      ?: (if (hasOrganization) QuotaTier.SPONSORED else null)
      ?: global?.tier?.takeIf { it != QuotaTier.UNSPECIFIED }
      ?: QuotaTier.BASIC

  val base = QuotaLimitsConfig.forTier(effectiveTier)
  val withGlobal = overlayQuotaLimits(base, global, effectiveTier)
  val withOrg = overlayQuotaLimits(withGlobal, organization, effectiveTier)
  return overlayQuotaLimits(withOrg, survey, effectiveTier)
}

private fun Int.positiveOr(fallback: Int): Int = if (this > 0) this else fallback

private fun overlayQuotaLimits(
  current: QuotaLimitsConfig,
  override: QuotaLimitsConfig?,
  effectiveTier: QuotaTier,
): QuotaLimitsConfig {
  if (override == null) return current
  return current.copy(
    tier = effectiveTier,
    maxSurveysPerOwner = override.maxSurveysPerOwner.positiveOr(current.maxSurveysPerOwner),
    maxFormsPerSurvey = override.maxFormsPerSurvey.positiveOr(current.maxFormsPerSurvey),
    maxQuestionsPerForm = override.maxQuestionsPerForm.positiveOr(current.maxQuestionsPerForm),
    maxPhotoQuestionsPerForm =
      override.maxPhotoQuestionsPerForm.positiveOr(current.maxPhotoQuestionsPerForm),
    maxPredefinedEntities =
      override.maxPredefinedEntities.positiveOr(current.maxPredefinedEntities),
    maxAclUsers = override.maxAclUsers.positiveOr(current.maxAclUsers),
    maxSurveysPerUser = override.maxSurveysPerUser.positiveOr(current.maxSurveysPerUser),
    maxAdhocEntitiesPerUser =
      override.maxAdhocEntitiesPerUser.positiveOr(current.maxAdhocEntitiesPerUser),
    maxSubmissionsPerEntityPerUser =
      override.maxSubmissionsPerEntityPerUser.positiveOr(current.maxSubmissionsPerEntityPerUser),
    maxGeneratedEntities = override.maxGeneratedEntities.positiveOr(current.maxGeneratedEntities),
    maxAreaVertices = override.maxAreaVertices.positiveOr(current.maxAreaVertices),
  )
}

/** Breakdown of resource usage and quota utilization for an individual survey. */
data class SurveyCostSummary(
  val surveyId: String,
  val surveyTitle: String,
  val organizationId: String?,
  val organizationName: String,
  val ownerEmail: String,
  val effectiveQuotaLimits: QuotaLimitsConfig,
  val formCount: Int,
  val maxQuestionsInAnyForm: Int,
  val maxPhotoQuestionsInAnyForm: Int,
  val predefinedEntityCount: Int,
  val generatedEntityCount: Int,
  val adhocEntityCount: Int,
  val submissionCount: Int,
  val photoCount: Int,
  val aclUserCount: Int,
  val violations: List<String> = emptyList(),
  val warnings: List<String> = emptyList(),
) {
  val hasViolations: Boolean
    get() = violations.isNotEmpty()
}

/** Breakdown of resource usage and quota utilization for an organization. */
data class OrganizationCostSummary(
  val organizationId: String,
  val organizationName: String,
  val tier: QuotaTier,
  val surveyCount: Int,
  val memberCount: Int,
  val predefinedEntityCount: Int,
  val generatedEntityCount: Int,
  val submissionCount: Int,
  val photoCount: Int,
  val violations: List<String> = emptyList(),
  val warnings: List<String> = emptyList(),
) {
  val hasViolations: Boolean
    get() = violations.isNotEmpty()
}

/**
 * Breakdown of resource usage and quota utilization for a user across all owned and joined surveys.
 */
data class UserCostSummary(
  val userEmail: String,
  val displayName: String,
  val ownedSurveyCount: Int,
  val activeSurveyCount: Int,
  val adhocEntityCount: Int,
  val submissionCount: Int,
  val photoCount: Int,
  val violations: List<String> = emptyList(),
  val warnings: List<String> = emptyList(),
) {
  val hasViolations: Boolean
    get() = violations.isNotEmpty()
}

/** Platform-wide aggregated resource and quota utilization report for platform administrators. */
data class PlatformCostReport(
  val totalOrganizationsCount: Int,
  val totalSurveysCount: Int,
  val totalSubmissionsCount: Int,
  val totalEntitiesCount: Int,
  val totalPhotosCount: Int,
  val organizations: List<OrganizationCostSummary>,
  val surveys: List<SurveyCostSummary>,
  val users: List<UserCostSummary>,
)

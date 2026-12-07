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

import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.map.GeometryType

/** Result of a quota enforcement check. */
sealed interface QuotaCheckResult {
  data object Allowed : QuotaCheckResult

  data class Exceeded(
    /** Which limit was exceeded, localized by the presentation layer. */
    val message: DomainMessage
  ) : QuotaCheckResult {
    val isBlocked: Boolean
      get() = true
  }

  val isAllowed: Boolean
    get() = this is Allowed

  val isExceeded: Boolean
    get() = this is Exceeded

  /** Which limit was exceeded, or `null` when the check passed. */
  fun errorMessageOrNull(): DomainMessage? = (this as? Exceeded)?.message
}

/** Enforces tiered resource quotas across clients and backend. */
object QuotaAndCostEnforcer {

  /**
   * Validates whether [ownerEmail] (or [ownerUserId]) can create a new survey within
   * [organizationId]. Platform administrators ([isPlatformAdmin]) may own any number of surveys.
   * [existingSurveys] are the surveys stored locally, which never include surveys in Trash.
   */
  fun checkCanCreateSurvey(
    ownerEmail: String,
    organizationId: String?,
    existingSurveys: List<SurveyPreviewItem>,
    globalLimits: QuotaLimitsConfig? = null,
    organization: Organization? = null,
    excludeSurveyId: String? = null,
    ownerUserId: String = "",
    isPlatformAdmin: Boolean = false,
  ): QuotaCheckResult {
    if (isPlatformAdmin) return QuotaCheckResult.Allowed
    val hasOrg =
      (organization != null && !organization.isSynthetic) ||
        (!organizationId.isNullOrBlank() && organizationId != Organization.ALL_USERS_ID)
    val effectiveLimits =
      resolveEffectiveQuotaLimits(
        global = globalLimits,
        organization = organization?.quotaLimits,
        hasOrganization = hasOrg,
      )

    val ownedSurveysCount =
      existingSurveys
        .filter { excludeSurveyId == null || it.id != excludeSurveyId }
        .count {
          (ownerEmail.isNotBlank() && it.ownerEmail.equals(ownerEmail, ignoreCase = true)) ||
            (ownerUserId.isNotBlank() && it.ownerEmail == ownerUserId)
        }
    if (effectiveLimits.maxSurveysPerOwner in 1..ownedSurveysCount) {
      return QuotaCheckResult.Exceeded(
        QuotaMessage.MAX_SURVEYS_PER_OWNER.message(
          ownedSurveysCount,
          effectiveLimits.maxSurveysPerOwner,
        )
      )
    }

    return QuotaCheckResult.Allowed
  }

  /** Validates a survey editor draft against the resolved effective quota limits. */
  fun checkSurveyDesign(
    draft: SurveyEditorDraft,
    organization: Organization? = null,
    globalLimits: QuotaLimitsConfig? = null,
  ): QuotaCheckResult {
    val orgId = draft.details.organizationId
    val hasOrg =
      (organization != null && !organization.isSynthetic) ||
        (!orgId.isNullOrBlank() && orgId != Organization.ALL_USERS_ID)
    val limits =
      resolveEffectiveQuotaLimits(
        global = globalLimits,
        organization = organization?.quotaLimits,
        survey = draft.details.quotaLimits,
        hasOrganization = hasOrg,
      )
    return checkFormQuota(draft, limits)
      ?: checkEntityQuota(draft, limits)
      ?: checkVertexQuota(draft, limits)
      ?: checkCollaboratorQuota(draft, limits)
      ?: QuotaCheckResult.Allowed
  }

  private fun checkFormQuota(
    draft: SurveyEditorDraft,
    limits: QuotaLimitsConfig,
  ): QuotaCheckResult.Exceeded? {
    val formCount = draft.forms.size
    if (limits.maxFormsPerSurvey in 1 until formCount) {
      return QuotaCheckResult.Exceeded(
        QuotaCountedMessage.MAX_FORMS.message(
          formCount,
          formCount,
          limits.maxFormsPerSurvey,
          DomainMessage.Label(limits.tier),
        )
      )
    }
    return draft.forms.firstNotNullOfOrNull { editorForm ->
      val qCount = editorForm.form.questions.size
      val photoQCount = editorForm.form.questions.count { it.type == EditorQuestionType.PHOTO }
      when {
        limits.maxQuestionsPerForm in 1 until qCount ->
          QuotaCheckResult.Exceeded(
            QuotaCountedMessage.MAX_QUESTIONS.message(
              qCount,
              editorForm.form.title,
              qCount,
              limits.maxQuestionsPerForm,
            )
          )
        limits.maxPhotoQuestionsPerForm in 1 until photoQCount ->
          QuotaCheckResult.Exceeded(
            QuotaCountedMessage.MAX_PHOTO_QUESTIONS.message(
              photoQCount,
              editorForm.form.title,
              photoQCount,
              limits.maxPhotoQuestionsPerForm,
            )
          )
        else -> null
      }
    }
  }

  private fun checkEntityQuota(
    draft: SurveyEditorDraft,
    limits: QuotaLimitsConfig,
  ): QuotaCheckResult.Exceeded? {
    val predefined = draft.datasets.filter { !it.isGenerated }.sumOf { it.rows.size }
    val generated = draft.datasets.filter { it.isGenerated }.sumOf { it.rows.size }
    return when {
      limits.maxPredefinedEntities in 1 until predefined ->
        QuotaCheckResult.Exceeded(
          QuotaCountedMessage.MAX_PREDEFINED_ENTITIES.message(
            predefined,
            predefined,
            limits.maxPredefinedEntities,
          )
        )
      limits.maxGeneratedEntities in 1 until generated ->
        QuotaCheckResult.Exceeded(
          QuotaCountedMessage.MAX_GENERATED_ENTITIES.message(
            generated,
            generated,
            limits.maxGeneratedEntities,
          )
        )
      else -> null
    }
  }

  private fun checkVertexQuota(
    draft: SurveyEditorDraft,
    limits: QuotaLimitsConfig,
  ): QuotaCheckResult.Exceeded? {
    val areaVertices = draft.details.surveyArea?.vertexCount ?: 0
    if (limits.maxAreaVertices in 1 until areaVertices) {
      return QuotaCheckResult.Exceeded(
        QuotaCountedMessage.MAX_AREA_VERTICES.message(
          areaVertices,
          areaVertices,
          limits.maxAreaVertices,
        )
      )
    }
    return draft.datasets
      .filter { it.geometryType == GeometryType.POLYGON }
      .firstNotNullOfOrNull { ds ->
        val maxPolygonRowVertices = ds.rows.maxOfOrNull { it.geometry.size } ?: 0
        if (limits.maxAreaVertices in 1 until maxPolygonRowVertices) {
          QuotaCheckResult.Exceeded(
            QuotaCountedMessage.MAX_DATASET_POLYGON_VERTICES.message(
              maxPolygonRowVertices,
              ds.displayName,
              maxPolygonRowVertices,
              limits.maxAreaVertices,
            )
          )
        } else {
          null
        }
      }
  }

  private fun checkCollaboratorQuota(
    draft: SurveyEditorDraft,
    limits: QuotaLimitsConfig,
  ): QuotaCheckResult.Exceeded? {
    val aclUsersCount = draft.sharing.collaborators.size
    return if (limits.maxAclUsers in 1 until aclUsersCount) {
      QuotaCheckResult.Exceeded(
        QuotaCountedMessage.MAX_COLLABORATORS.message(
          aclUsersCount,
          aclUsersCount,
          limits.maxAclUsers,
        )
      )
    } else {
      null
    }
  }

  /**
   * Checks [survey]'s and its organization's quotas before [userEmail] records a submission, or
   * returns `null` without a survey (nothing to enforce).
   *
   * The counts are of the collector's own submissions on [activeEntityId] and of the field-created
   * map features among [entities] they submitted to (field-created features without any submission
   * count too). The synthetic (platform) organization's limits apply as the global ones. A
   * submission is a new field-created feature when the form opened without a target and none was
   * picked ([wasFormLaunchedWithoutEntity] and no [activeEntityId]).
   */
  fun checkCanCollectSubmission(
    survey: SurveyPreviewItem?,
    entities: List<GeospatialEntityItem>,
    organizations: List<Organization>,
    userEmail: String,
    activeEntityId: String?,
    wasFormLaunchedWithoutEntity: Boolean,
  ): QuotaCheckResult? {
    if (survey == null) return null
    val entity = activeEntityId?.let { id -> entities.firstOrNull { it.id == id } }
    val userSubmissionsForEntity =
      entity?.submissions?.count { it.collectorEmail.equals(userEmail, ignoreCase = true) } ?: 0
    val userAdhocEntities = entities.count { ent ->
      ent.isFieldCreated &&
        (ent.submissions.isEmpty() ||
          ent.submissions.any { it.collectorEmail.equals(userEmail, ignoreCase = true) })
    }
    val org = survey.organizationId?.let { id -> organizations.firstOrNull { it.id == id } }
    return checkCanCollectSubmission(
      userEmail = userEmail,
      survey = survey,
      isNewAdhocEntity = wasFormLaunchedWithoutEntity && activeEntityId == null,
      userSubmissionsForEntityCount = userSubmissionsForEntity,
      userAdhocEntitiesCount = userAdhocEntities,
      organization = org,
      globalLimits = organizations.firstOrNull { it.isSynthetic }?.quotaLimits,
    )
  }

  /**
   * Validates whether [userEmail] can collect another submission or create an ad-hoc entity in
   * [survey].
   */
  fun checkCanCollectSubmission(
    userEmail: String,
    survey: SurveyPreviewItem,
    isNewAdhocEntity: Boolean = false,
    userSubmissionsForEntityCount: Int = 0,
    userAdhocEntitiesCount: Int = 0,
    userActiveSurveysCount: Int = 0,
    organization: Organization? = null,
    globalLimits: QuotaLimitsConfig? = null,
  ): QuotaCheckResult {
    val orgId = survey.organizationId
    val hasOrg =
      (organization != null && !organization.isSynthetic) ||
        (!orgId.isNullOrBlank() && orgId != Organization.ALL_USERS_ID)
    val effectiveLimits =
      resolveEffectiveQuotaLimits(
        global = globalLimits,
        organization = organization?.quotaLimits,
        survey = survey.quotaLimits,
        hasOrganization = hasOrg,
      )

    return when {
      effectiveLimits.maxSurveysPerUser in 1 until userActiveSurveysCount ->
        QuotaCheckResult.Exceeded(
          QuotaCountedMessage.MAX_SURVEYS_PER_USER.message(
            userActiveSurveysCount,
            userActiveSurveysCount,
            effectiveLimits.maxSurveysPerUser,
          )
        )
      isNewAdhocEntity && effectiveLimits.maxAdhocEntitiesPerUser in 1..userAdhocEntitiesCount ->
        QuotaCheckResult.Exceeded(
          QuotaCountedMessage.MAX_ADHOC_ENTITIES.message(
            userAdhocEntitiesCount,
            userAdhocEntitiesCount,
            effectiveLimits.maxAdhocEntitiesPerUser,
          )
        )
      effectiveLimits.maxSubmissionsPerEntityPerUser in 1..userSubmissionsForEntityCount ->
        QuotaCheckResult.Exceeded(
          QuotaCountedMessage.MAX_SUBMISSIONS_PER_ENTITY.message(
            userSubmissionsForEntityCount,
            userSubmissionsForEntityCount,
            effectiveLimits.maxSubmissionsPerEntityPerUser,
          )
        )
      else -> QuotaCheckResult.Allowed
    }
  }
}

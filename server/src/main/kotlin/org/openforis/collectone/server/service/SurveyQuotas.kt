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
package org.openforis.collectone.server.service

import io.grpc.StatusException
import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.core.impact.ALL_USERS_ORGANIZATION_ID
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.survey.QuotaLimits
import org.openforis.collectone.proto.survey.QuotaTier
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyState
import org.openforis.collectone.server.data.CollectOneStoreReader
import org.openforis.collectone.server.web.resourceExhausted

internal fun CollectOneStoreReader.resolveEffectiveQuota(
  survey: SurveyDef?,
  organizationId: String?,
): QuotaLimits {
  val global = organization(ALL_USERS_ORGANIZATION_ID)?.quota_limits
  val org = organizationId?.takeIf { it.isNotBlank() }?.let { organization(it)?.quota_limits }
  val surveyLimits = survey?.quota_limits
  val effectiveTier = resolveEffectiveTier(surveyLimits, org, global, organizationId)
  val defaults = defaultQuotaLimits(effectiveTier)
  val sources = listOfNotNull(surveyLimits, org, global)
  fun pick(selector: (QuotaLimits) -> Int): Int =
    sources.firstNotNullOfOrNull { selector(it).takeIf { v -> v > 0 } } ?: selector(defaults)

  return QuotaLimits(
    tier = effectiveTier,
    max_surveys_per_owner = pick(QuotaLimits::max_surveys_per_owner),
    max_forms_per_survey = pick(QuotaLimits::max_forms_per_survey),
    max_questions_per_form = pick(QuotaLimits::max_questions_per_form),
    max_photo_questions_per_form = pick(QuotaLimits::max_photo_questions_per_form),
    max_predefined_entities = pick(QuotaLimits::max_predefined_entities),
    max_acl_users = pick(QuotaLimits::max_acl_users),
    max_surveys_per_user = pick(QuotaLimits::max_surveys_per_user),
    max_adhoc_entities_per_user = pick(QuotaLimits::max_adhoc_entities_per_user),
    max_submissions_per_entity_per_user = pick(QuotaLimits::max_submissions_per_entity_per_user),
    max_generated_entities = pick(QuotaLimits::max_generated_entities),
    max_area_vertices = pick(QuotaLimits::max_area_vertices),
  )
}

private fun resolveEffectiveTier(
  survey: QuotaLimits?,
  org: QuotaLimits?,
  global: QuotaLimits?,
  organizationId: String?,
): QuotaTier =
  survey?.explicitTier()
    ?: org?.explicitTier()
    ?: QuotaTier.QUOTA_TIER_SPONSORED.takeIf { !organizationId.isNullOrBlank() }
    ?: global?.explicitTier()
    ?: QuotaTier.QUOTA_TIER_BASIC

private fun QuotaLimits.explicitTier(): QuotaTier? = tier.takeIf {
  it != QuotaTier.QUOTA_TIER_UNSPECIFIED
}

private fun defaultQuotaLimits(tier: QuotaTier): QuotaLimits =
  if (tier == QuotaTier.QUOTA_TIER_SPONSORED) SPONSORED_DEFAULT_QUOTA else BASIC_DEFAULT_QUOTA

private val BASIC_DEFAULT_QUOTA =
  QuotaLimits(
    tier = QuotaTier.QUOTA_TIER_BASIC,
    max_surveys_per_owner = 5,
    max_forms_per_survey = 5,
    max_questions_per_form = 10,
    max_photo_questions_per_form = 1,
    max_predefined_entities = 1_000,
    max_acl_users = 10,
    max_surveys_per_user = 5,
    max_adhoc_entities_per_user = 100,
    max_submissions_per_entity_per_user = 10,
    max_generated_entities = 10_000,
    max_area_vertices = 5_000,
  )

private val SPONSORED_DEFAULT_QUOTA =
  QuotaLimits(
    tier = QuotaTier.QUOTA_TIER_SPONSORED,
    max_surveys_per_owner = 100,
    max_forms_per_survey = 10,
    max_questions_per_form = 50,
    max_photo_questions_per_form = 10,
    max_predefined_entities = 10_000,
    max_acl_users = 50,
    max_surveys_per_user = 100,
    max_adhoc_entities_per_user = 200,
    max_submissions_per_entity_per_user = 50,
    max_generated_entities = 100_000,
    max_area_vertices = 50_000,
  )

internal fun countUserQuestions(form: org.openforis.collectone.proto.forms.FormDef): Int {
  val bindings = form.model?.bindings
  if (!bindings.isNullOrEmpty()) {
    return bindings.count {
      it.type != DataType.DATA_TYPE_MESSAGE &&
        !it.field_path.startsWith("orx:") &&
        !it.field_path.substringAfterLast('/').startsWith("__")
    }
  }
  return countViewControls(form.view?.components.orEmpty())
}

internal fun countViewControls(
  components: List<org.openforis.collectone.proto.forms.ViewComponent>
): Int = components.sumOf { comp ->
  val ctrl = comp.control
  val grp = comp.group
  val rep = comp.repeat
  when {
    ctrl != null -> 1
    grp != null -> countViewControls(grp.components)
    rep != null -> countViewControls(rep.components)
    else -> 0
  }
}

internal fun countPhotoControls(
  components: List<org.openforis.collectone.proto.forms.ViewComponent>
): Int = components.sumOf { comp ->
  val ctrl = comp.control
  val grp = comp.group
  val rep = comp.repeat
  when {
    ctrl != null -> {
      val media = ctrl.media_type.lowercase()
      if (
        ctrl.type == org.openforis.collectone.proto.forms.ControlType.CONTROL_TYPE_UPLOAD &&
          (media.isBlank() || media.startsWith("image"))
      ) {
        1
      } else {
        0
      }
    }
    grp != null -> countPhotoControls(grp.components)
    rep != null -> countPhotoControls(rep.components)
    else -> 0
  }
}

internal fun countPhotoQuestions(form: org.openforis.collectone.proto.forms.FormDef): Int {
  val components = form.view?.components.orEmpty()
  if (components.isNotEmpty()) {
    return countPhotoControls(components)
  }
  return form.model?.bindings?.count { it.type == DataType.DATA_TYPE_BINARY } ?: 0
}

/** The `RESOURCE_EXHAUSTED` error for a request that exceeds a quota, described by [message]. */
internal fun quotaExceeded(message: String): StatusException = resourceExhausted(message)

/**
 * Fails with [quotaExceeded] when [design] (the saved revision or working copy a `MutateSurvey`
 * request produces for survey [surveyId]) exceeds its effective quota: surveys per [owner] (for a
 * new survey, unless [exemptFromSurveysPerOwner]), forms, questions, photo questions, collaborators
 * on [acl], dataset features, and polygon vertices. [ownerEmail] is the owner's normalized email,
 * or empty if unknown.
 */
internal fun CollectOneStoreReader.checkSurveyDesignQuotas(
  surveyId: String,
  design: SurveyDef,
  owner: String,
  acl: SurveyAcl,
  isNewSurvey: Boolean,
  ownerEmail: String = "",
  exemptFromSurveysPerOwner: Boolean = false,
) {
  val limits = resolveEffectiveQuota(design, design.organization_id)
  if (isNewSurvey && !exemptFromSurveysPerOwner) {
    checkSurveysPerOwner(surveyId, owner, ownerEmail, limits)
  }
  checkFormQuotas(design, limits)
  if (limits.max_acl_users > 0 && acl.entries.size > limits.max_acl_users) {
    throw quotaExceeded(
      "ACL quota exceeded: survey has ${acl.entries.size} collaborators, exceeding maximum of " +
        "${limits.max_acl_users}"
    )
  }
  checkDatasetQuotas(design, limits)
  checkVertexQuotas(design, limits)
}

/**
 * Fails when [owner] (a user ID or email, also known by [ownerEmail]) already owns
 * `max_surveys_per_owner` surveys. Surveys in Trash or deleted don't count.
 */
private fun CollectOneStoreReader.checkSurveysPerOwner(
  surveyId: String,
  owner: String,
  ownerEmail: String,
  limits: QuotaLimits,
) {
  if (owner.isBlank() || limits.max_surveys_per_owner <= 0) return
  val ownerSurveys =
    surveysOwnedBy(userId = owner, email = ownerEmail).count {
      it.survey_id != surveyId &&
        it.state != SurveyState.SURVEY_STATE_DELETED &&
        it.trash_time == null
    }
  if (ownerSurveys >= limits.max_surveys_per_owner) {
    throw quotaExceeded(
      "Survey quota exceeded: maximum surveys per owner reached (${limits.max_surveys_per_owner})"
    )
  }
}

private fun checkFormQuotas(design: SurveyDef, limits: QuotaLimits) {
  val distinctForms =
    design.forms.let { forms ->
      if (forms.size > 1) forms.filter { it.form_id != "__primary_form__" } else forms
    }
  if (limits.max_forms_per_survey > 0 && distinctForms.size > limits.max_forms_per_survey) {
    throw quotaExceeded(
      "Form quota exceeded: survey has ${distinctForms.size} forms, exceeding maximum of " +
        "${limits.max_forms_per_survey}"
    )
  }
  distinctForms.forEach { checkFormContentQuotas(it, limits) }
}

private fun checkFormContentQuotas(form: FormDef, limits: QuotaLimits) {
  val questionsCount = countUserQuestions(form)
  if (limits.max_questions_per_form > 0 && questionsCount > limits.max_questions_per_form) {
    throw quotaExceeded(
      "Question quota exceeded: form \"${form.form_id}\" has $questionsCount questions, " +
        "exceeding maximum of ${limits.max_questions_per_form}"
    )
  }
  val photoQuestions = countPhotoQuestions(form)
  if (
    limits.max_photo_questions_per_form > 0 && photoQuestions > limits.max_photo_questions_per_form
  ) {
    throw quotaExceeded(
      "Photo question quota exceeded: form \"${form.form_id}\" has $photoQuestions photo " +
        "questions, exceeding maximum of ${limits.max_photo_questions_per_form}"
    )
  }
}

private fun checkDatasetQuotas(design: SurveyDef, limits: QuotaLimits) {
  if (limits.max_predefined_entities > 0) {
    val predefinedDatasetRows =
      design.entity_datasets.filter { it.sampling == null }.sumOf { it.rows.size }
    if (predefinedDatasetRows > limits.max_predefined_entities) {
      throw quotaExceeded(
        "Predefined entity quota exceeded: survey datasets contain $predefinedDatasetRows " +
          "predefined rows, exceeding maximum of ${limits.max_predefined_entities}"
      )
    }
  }
  if (limits.max_generated_entities > 0) {
    val generatedDatasetEntities =
      design.entity_datasets
        .filter { it.sampling != null }
        .sumOf { ds -> maxOf(ds.rows.size.toLong(), ds.sampling?.feature_count ?: 0L) }
    if (generatedDatasetEntities > limits.max_generated_entities) {
      throw quotaExceeded(
        "Generated entity quota exceeded: survey datasets contain $generatedDatasetEntities " +
          "generated sample plots, exceeding maximum of ${limits.max_generated_entities}"
      )
    }
  }
}

private fun checkVertexQuotas(design: SurveyDef, limits: QuotaLimits) {
  if (limits.max_area_vertices <= 0) return
  val surveyArea = design.map_config?.survey_area
  if (surveyArea != null) {
    val totalVertices = surveyArea.boundary?.let(GeometryProtos::vertexCount) ?: 0
    if (totalVertices > limits.max_area_vertices) {
      throw quotaExceeded(
        "Survey area vertex quota exceeded: survey area has $totalVertices vertices, exceeding " +
          "maximum of ${limits.max_area_vertices}"
      )
    }
  }
  for (ds in design.entity_datasets) {
    val maxRowVertices =
      ds.rows.maxOfOrNull { row -> row.geometry?.let(GeometryProtos::vertexCount) ?: 0 } ?: 0
    if (maxRowVertices > limits.max_area_vertices) {
      throw quotaExceeded(
        "Polygon vertex quota exceeded: dataset \"${ds.display_name.ifBlank { ds.id }}\" has a " +
          "feature with $maxRowVertices vertices, exceeding maximum of ${limits.max_area_vertices}"
      )
    }
  }
}

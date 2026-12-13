/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.mutation

import org.openforis.collectone.proto.survey.QuotaLimits
import org.openforis.collectone.proto.survey.QuotaTier

/** Applies the deletes and merges of quota limits, for surveys and organizations. */
internal object QuotaLimitsMutations {
  internal fun applyQuotaDelete(base: QuotaLimits, del: QuotaLimits): QuotaLimits {
    var q = base
    if (del.tier != QuotaTier.QUOTA_TIER_UNSPECIFIED) {
      q = q.copy(tier = QuotaTier.QUOTA_TIER_UNSPECIFIED)
    }
    if (del.max_surveys_per_owner != 0) q = q.copy(max_surveys_per_owner = 0)
    if (del.max_forms_per_survey != 0) q = q.copy(max_forms_per_survey = 0)
    if (del.max_questions_per_form != 0) q = q.copy(max_questions_per_form = 0)
    if (del.max_photo_questions_per_form != 0) q = q.copy(max_photo_questions_per_form = 0)
    if (del.max_predefined_entities != 0) q = q.copy(max_predefined_entities = 0)
    if (del.max_acl_users != 0) q = q.copy(max_acl_users = 0)
    if (del.max_surveys_per_user != 0) q = q.copy(max_surveys_per_user = 0)
    if (del.max_adhoc_entities_per_user != 0) q = q.copy(max_adhoc_entities_per_user = 0)
    if (del.max_submissions_per_entity_per_user != 0) {
      q = q.copy(max_submissions_per_entity_per_user = 0)
    }
    if (del.max_generated_entities != 0) q = q.copy(max_generated_entities = 0)
    if (del.max_area_vertices != 0) q = q.copy(max_area_vertices = 0)
    return q
  }

  internal fun mergeQuotaLimits(base: QuotaLimits, up: QuotaLimits): QuotaLimits {
    var q = base
    if (up.tier != QuotaTier.QUOTA_TIER_UNSPECIFIED) q = q.copy(tier = up.tier)
    if (up.max_surveys_per_owner != 0) q = q.copy(max_surveys_per_owner = up.max_surveys_per_owner)
    if (up.max_forms_per_survey != 0) q = q.copy(max_forms_per_survey = up.max_forms_per_survey)
    if (up.max_questions_per_form != 0) {
      q = q.copy(max_questions_per_form = up.max_questions_per_form)
    }
    if (up.max_photo_questions_per_form != 0) {
      q = q.copy(max_photo_questions_per_form = up.max_photo_questions_per_form)
    }
    if (up.max_predefined_entities != 0) {
      q = q.copy(max_predefined_entities = up.max_predefined_entities)
    }
    if (up.max_acl_users != 0) q = q.copy(max_acl_users = up.max_acl_users)
    if (up.max_surveys_per_user != 0) q = q.copy(max_surveys_per_user = up.max_surveys_per_user)
    if (up.max_adhoc_entities_per_user != 0) {
      q = q.copy(max_adhoc_entities_per_user = up.max_adhoc_entities_per_user)
    }
    if (up.max_submissions_per_entity_per_user != 0) {
      q = q.copy(max_submissions_per_entity_per_user = up.max_submissions_per_entity_per_user)
    }
    if (up.max_generated_entities != 0) {
      q = q.copy(max_generated_entities = up.max_generated_entities)
    }
    if (up.max_area_vertices != 0) q = q.copy(max_area_vertices = up.max_area_vertices)
    return q
  }
}

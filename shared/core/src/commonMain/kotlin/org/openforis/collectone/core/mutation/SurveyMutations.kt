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

import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.survey.EntityDatasetDef
import org.openforis.collectone.proto.survey.FormLaunchConfig
import org.openforis.collectone.proto.survey.MapConfig
import org.openforis.collectone.proto.survey.QuotaLimits
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyState

/**
 * Applies sparse `SurveyDef` and `SurveyAcl` `delete` and `upsert` masks (semantics in
 * `KeyedListMasks.kt`). The user data service and the clients both apply mutations with it, so an
 * optimistic local edit and the server's result agree. Forms and datasets are delegated to
 * [FormDefMutations] and [EntityDatasetMutations].
 */
public object SurveyMutations {
  /**
   * Roles allowed in `SurveyAcl.default_role`. Others leave it unchanged; the server rejects
   * `ROLE_SURVEY_ORGANIZER` because organizers must be named on the ACL.
   */
  public val SHARING_ROLES: Set<Role> = setOf(Role.ROLE_VIEWER, Role.ROLE_DATA_COLLECTOR)

  /** Applies [delete] then merges [upsert] onto [survey]. */
  public fun apply(
    survey: SurveyDef,
    delete: SurveyDef? = null,
    upsert: SurveyDef? = null,
  ): SurveyDef {
    val afterDelete = if (delete != null) applyDelete(survey, delete) else survey
    return if (upsert != null) merge(afterDelete, upsert) else afterDelete
  }

  /** Applies [delete] then merges [upsert] onto [acl]. */
  public fun applyAcl(
    acl: SurveyAcl,
    delete: SurveyAcl? = null,
    upsert: SurveyAcl? = null,
  ): SurveyAcl {
    val afterDelete = if (delete != null) SurveyAclMutations.applyAclDelete(acl, delete) else acl
    return if (upsert != null) SurveyAclMutations.mergeAcl(afterDelete, upsert) else afterDelete
  }

  /**
   * Clears what [delete] marks on [survey]. An empty sub-message (`QuotaLimits()`, `MapConfig()`, a
   * translation catalog without languages) clears the whole field; one with fields set recurses.
   */
  // Flat field-by-field delete mask mirroring SurveyDef; guarded by ProtoFieldCoverageTest.
  @Suppress("CyclomaticComplexMethod", "LongMethod")
  public fun applyDelete(survey: SurveyDef, delete: SurveyDef): SurveyDef {
    var s = survey
    if (delete.title.isNotEmpty()) s = s.copy(title = "")
    if (delete.description.isNotEmpty()) s = s.copy(description = "")
    if (delete.organization_id.isNotEmpty()) s = s.copy(organization_id = "")
    if (delete.owner_id.isNotEmpty()) s = s.copy(owner_id = "")
    if (delete.state != SurveyState.SURVEY_STATE_UNSPECIFIED) {
      s = s.copy(state = SurveyState.SURVEY_STATE_UNSPECIFIED)
    }
    if (delete.version.isNotEmpty()) s = s.copy(version = "")
    if (delete.default_language.isNotEmpty()) s = s.copy(default_language = "")
    if (delete.supported_languages.isNotEmpty()) s = s.copy(supported_languages = emptyList())
    if (delete.purpose_ids.isNotEmpty()) s = s.copy(purpose_ids = emptyList())
    if (delete.program_ids.isNotEmpty()) s = s.copy(program_ids = emptyList())
    if (delete.closed_at != null) s = s.copy(closed_at = null)
    if (delete.outcome != null) s = s.copy(outcome = null)
    if (delete.location_label.isNotEmpty()) s = s.copy(location_label = "")
    if (delete.is_downloaded) s = s.copy(is_downloaded = false)
    if (delete.thumbnail_theme.isNotEmpty()) s = s.copy(thumbnail_theme = "")
    if (delete.entity_count != 0) s = s.copy(entity_count = 0)
    if (delete.other_purpose.isNotEmpty()) s = s.copy(other_purpose = "")
    if (delete.form_template_origins.isNotEmpty()) {
      val ids = delete.form_template_origins.map { it.form_id }.toSet()
      s = s.copy(form_template_origins = s.form_template_origins.filterNot { it.form_id in ids })
    }
    if (delete.primary_form_id.isNotEmpty()) s = s.copy(primary_form_id = "")
    if (delete.trash_time != null) s = s.copy(trash_time = null)
    if (delete.quota_limits != null) {
      val q = delete.quota_limits
      s =
        if (q == QuotaLimits()) s.copy(quota_limits = null)
        else
          s.copy(
            quota_limits = s.quota_limits?.let { QuotaLimitsMutations.applyQuotaDelete(it, q) }
          )
    }
    if (delete.xforms_xml_by_form_id.isNotEmpty()) {
      s =
        s.copy(xforms_xml_by_form_id = s.xforms_xml_by_form_id - delete.xforms_xml_by_form_id.keys)
    }
    if (delete.translations != null) {
      val dt = delete.translations
      s =
        if (dt.languages.isEmpty()) s.copy(translations = null)
        else
          s.copy(
            translations =
              s.translations?.let { FormDefMutations.applyTranslationCatalogDelete(it, dt) }
          )
    }
    if (delete.map_config != null) {
      val dm = delete.map_config
      s =
        if (dm == MapConfig()) s.copy(map_config = null)
        else
          s.copy(
            map_config = s.map_config?.let { SurveyMapConfigMutations.applyMapConfigDelete(it, dm) }
          )
    }
    if (delete.forms.isNotEmpty()) {
      s =
        s.copy(
          forms =
            s.forms.applyKeyedDelete(
              deleteItems = delete.forms,
              keyOf = { it.form_id },
              isLeaf = { it == FormDef(form_id = it.form_id) },
              applyBranchDelete = FormDefMutations::applyFormDelete,
            )
        )
    }
    if (delete.entity_datasets.isNotEmpty()) {
      s =
        s.copy(
          entity_datasets =
            s.entity_datasets.applyKeyedDelete(
              deleteItems = delete.entity_datasets,
              keyOf = { it.id },
              isLeaf = { it == EntityDatasetDef(id = it.id) },
              applyBranchDelete = EntityDatasetMutations::applyDatasetDelete,
            )
        )
    }
    if (delete.form_launch_configs.isNotEmpty()) {
      s =
        s.copy(
          form_launch_configs =
            s.form_launch_configs.applyKeyedDelete(
              deleteItems = delete.form_launch_configs,
              keyOf = { it.form_id },
              isLeaf = { it == FormLaunchConfig(form_id = it.form_id) },
              applyBranchDelete = { base, _ -> base },
            )
        )
    }
    if (delete.form_concept_links.isNotEmpty()) {
      s =
        s.copy(
          form_concept_links =
            s.form_concept_links.applyKeyedDelete(
              deleteItems = delete.form_concept_links,
              keyOf = { it.form_id },
              isLeaf = { it.field_concepts.isEmpty() },
              applyBranchDelete = { base, del ->
                base.copy(field_concepts = base.field_concepts - del.field_concepts.keys)
              },
            )
        )
    }
    return s
  }

  /**
   * Merges the fields [upsert] sets onto [base]. Two fields are not plain overwrites:
   * `form_template_origins` replaces entries per Form, and `trash_time` keeps the first time a
   * survey was trashed (only a delete mask clears it).
   */
  // Flat field-by-field upsert merge mirroring SurveyDef; guarded by ProtoFieldCoverageTest.
  @Suppress("CyclomaticComplexMethod", "LongMethod")
  public fun merge(base: SurveyDef, upsert: SurveyDef): SurveyDef {
    var s = base
    if (upsert.survey_id.isNotEmpty()) s = s.copy(survey_id = upsert.survey_id)
    if (upsert.title.isNotEmpty()) s = s.copy(title = upsert.title)
    if (upsert.description.isNotEmpty()) s = s.copy(description = upsert.description)
    if (upsert.organization_id.isNotEmpty()) s = s.copy(organization_id = upsert.organization_id)
    if (upsert.owner_id.isNotEmpty()) s = s.copy(owner_id = upsert.owner_id)
    if (upsert.state != SurveyState.SURVEY_STATE_UNSPECIFIED) s = s.copy(state = upsert.state)
    if (upsert.version.isNotEmpty()) s = s.copy(version = upsert.version)
    if (upsert.default_language.isNotEmpty()) {
      s = s.copy(default_language = upsert.default_language)
    }
    if (upsert.supported_languages.isNotEmpty()) {
      s = s.copy(supported_languages = upsert.supported_languages)
    }
    if (upsert.audit_info != null) s = s.copy(audit_info = upsert.audit_info)
    if (!upsert.custom_extensions.isNullOrEmpty()) {
      s = s.copy(custom_extensions = upsert.custom_extensions)
    }
    if (upsert.purpose_ids.isNotEmpty()) s = s.copy(purpose_ids = upsert.purpose_ids)
    if (upsert.program_ids.isNotEmpty()) s = s.copy(program_ids = upsert.program_ids)
    if (upsert.outcome != null) s = s.copy(outcome = upsert.outcome)
    if (upsert.closed_at != null) s = s.copy(closed_at = upsert.closed_at)
    if (upsert.saved_revision_number != 0L) {
      s = s.copy(saved_revision_number = upsert.saved_revision_number)
    }
    if (upsert.location_label.isNotEmpty()) s = s.copy(location_label = upsert.location_label)
    if (upsert.is_downloaded) s = s.copy(is_downloaded = true)
    if (upsert.thumbnail_theme.isNotEmpty()) s = s.copy(thumbnail_theme = upsert.thumbnail_theme)
    if (upsert.entity_count != 0) s = s.copy(entity_count = upsert.entity_count)
    if (upsert.other_purpose.isNotEmpty()) s = s.copy(other_purpose = upsert.other_purpose)
    if (upsert.form_template_origins.isNotEmpty()) {
      val ids = upsert.form_template_origins.map { it.form_id }.toSet()
      s =
        s.copy(
          form_template_origins =
            s.form_template_origins.filterNot { it.form_id in ids } + upsert.form_template_origins
        )
    }
    if (upsert.primary_form_id.isNotEmpty()) s = s.copy(primary_form_id = upsert.primary_form_id)
    if (upsert.trash_time != null && s.trash_time == null) {
      s = s.copy(trash_time = upsert.trash_time)
    }
    if (upsert.xforms_xml_by_form_id.isNotEmpty()) {
      s = s.copy(xforms_xml_by_form_id = s.xforms_xml_by_form_id + upsert.xforms_xml_by_form_id)
    }
    if (upsert.quota_limits != null) {
      s =
        s.copy(
          quota_limits =
            s.quota_limits?.let { QuotaLimitsMutations.mergeQuotaLimits(it, upsert.quota_limits) }
              ?: upsert.quota_limits
        )
    }
    if (upsert.translations != null) {
      s =
        s.copy(
          translations =
            s.translations?.let {
              FormDefMutations.mergeTranslationCatalog(it, upsert.translations)
            } ?: upsert.translations
        )
    }
    if (upsert.map_config != null) {
      s =
        s.copy(
          map_config =
            s.map_config?.let { SurveyMapConfigMutations.mergeMapConfig(it, upsert.map_config) }
              ?: upsert.map_config
        )
    }
    if (upsert.forms.isNotEmpty()) {
      s =
        s.copy(
          forms =
            s.forms.mergeKeyedUpsert(
              upsertItems = upsert.forms,
              keyOf = { it.form_id },
              mergeItem = FormDefMutations::mergeForm,
              orderOf = { it.sort_order },
            )
        )
    }
    if (upsert.entity_datasets.isNotEmpty()) {
      s =
        s.copy(
          entity_datasets =
            s.entity_datasets.mergeKeyedUpsert(
              upsertItems = upsert.entity_datasets,
              keyOf = { it.id },
              mergeItem = EntityDatasetMutations::mergeDataset,
              orderOf = { it.sort_order },
            )
        )
    }
    if (upsert.form_launch_configs.isNotEmpty()) {
      s =
        s.copy(
          form_launch_configs =
            s.form_launch_configs.mergeKeyedUpsert(
              upsertItems = upsert.form_launch_configs,
              keyOf = { it.form_id },
              mergeItem = { _, up -> up },
              orderOf = { it.sort_order },
            )
        )
    }
    if (upsert.form_concept_links.isNotEmpty()) {
      s =
        s.copy(
          form_concept_links =
            s.form_concept_links.mergeKeyedUpsert(
              upsertItems = upsert.form_concept_links,
              keyOf = { it.form_id },
              mergeItem = { old, up ->
                old.copy(field_concepts = old.field_concepts + up.field_concepts)
              },
            )
        )
    }
    return s
  }
}

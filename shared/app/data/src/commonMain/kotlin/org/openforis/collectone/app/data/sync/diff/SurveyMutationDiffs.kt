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
package org.openforis.collectone.app.data.sync.diff

import com.squareup.wire.ofEpochSecond
import org.openforis.collectone.core.mutation.MutationKeys
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.LanguageTranslation
import org.openforis.collectone.proto.forms.LocalizedString
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.TranslationCatalog
import org.openforis.collectone.proto.forms.ViewDef
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.EntityDatasetDef
import org.openforis.collectone.proto.survey.FormConceptLinks
import org.openforis.collectone.proto.survey.FormLaunchConfig
import org.openforis.collectone.proto.survey.FormTemplateOrigin
import org.openforis.collectone.proto.survey.LayerDef
import org.openforis.collectone.proto.survey.MapConfig
import org.openforis.collectone.proto.survey.PeerDataVisibility
import org.openforis.collectone.proto.survey.QuotaLimits
import org.openforis.collectone.proto.survey.QuotaTier
import org.openforis.collectone.proto.survey.SharingPolicy
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyArea
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation
import org.openforis.collectone.proto.survey.SurveyOutcome
import org.openforis.collectone.proto.survey.SurveyState

/** Sparse mutations for a survey definition and for its ACL. */
internal object SurveyMutationDiffs {
  /** Sparse mutations for a survey definition (saved revision or working copy). */
  fun survey(old: SurveyDef, new: SurveyDef): List<SurveyMutation> {
    val mutations = mutableListOf<SurveyMutation>()
    fun emit(delete: SurveyDef? = null, upsert: SurveyDef? = null) {
      mutations += SurveyMutation(delete = delete, upsert = upsert)
    }
    diffSurveyScalars(old, new, ::emit)
    diffSurveyCollections(old, new, ::emit)
    diffMapConfig(old.map_config, new.map_config, ::emit)
    diffQuotaLimits(old.quota_limits, new.quota_limits, ::emit)
    diffTranslations(old.translations, new.translations, ::emit)
    return mutations
  }

  private fun diffSurveyScalars(
    old: SurveyDef,
    new: SurveyDef,
    emit: (delete: SurveyDef?, upsert: SurveyDef?) -> Unit,
  ) {
    fun string(a: String, b: String, build: (String) -> SurveyDef) {
      if (a != b) {
        if (b.isEmpty()) emit(build(a), null) else emit(null, build(b))
      }
    }
    fun strings(a: List<String>, b: List<String>, build: (List<String>) -> SurveyDef) {
      if (a != b) {
        if (b.isEmpty()) emit(build(a), null) else emit(null, build(b))
      }
    }
    string(old.title, new.title) { SurveyDef(title = it) }
    string(old.description, new.description) { SurveyDef(description = it) }
    string(old.organization_id, new.organization_id) { SurveyDef(organization_id = it) }
    string(old.owner_id, new.owner_id) { SurveyDef(owner_id = it) }
    string(old.default_language, new.default_language) { SurveyDef(default_language = it) }
    string(old.version, new.version) { SurveyDef(version = it) }
    string(old.location_label, new.location_label) { SurveyDef(location_label = it) }
    string(old.other_purpose, new.other_purpose) { SurveyDef(other_purpose = it) }
    string(old.primary_form_id, new.primary_form_id) { SurveyDef(primary_form_id = it) }
    string(old.thumbnail_theme, new.thumbnail_theme) { SurveyDef(thumbnail_theme = it) }
    diffSurveyLifecycleFields(old, new, emit)
    strings(old.supported_languages, new.supported_languages) {
      SurveyDef(supported_languages = it)
    }
    strings(old.purpose_ids, new.purpose_ids) { SurveyDef(purpose_ids = it) }
    strings(old.program_ids, new.program_ids) { SurveyDef(program_ids = it) }
  }

  private fun diffSurveyLifecycleFields(
    old: SurveyDef,
    new: SurveyDef,
    emit: (delete: SurveyDef?, upsert: SurveyDef?) -> Unit,
  ) {
    if (old.entity_count != new.entity_count) {
      if (new.entity_count == 0) emit(SurveyDef(entity_count = old.entity_count), null)
      else emit(null, SurveyDef(entity_count = new.entity_count))
    }
    if (old.state != new.state) {
      if (new.state == SurveyState.SURVEY_STATE_UNSPECIFIED)
        emit(SurveyDef(state = old.state), null)
      else emit(null, SurveyDef(state = new.state))
    }
    if (old.closed_at != new.closed_at) {
      if (new.closed_at == null) {
        emit(SurveyDef(closed_at = old.closed_at ?: ofEpochSecond(1L, 0L)), null)
      } else {
        emit(null, SurveyDef(closed_at = new.closed_at))
      }
    }
    if (old.outcome != new.outcome) {
      if (new.outcome == null || new.outcome == SurveyOutcome()) {
        emit(SurveyDef(outcome = SurveyOutcome()), null)
      } else {
        emit(null, SurveyDef(outcome = new.outcome))
      }
    }
  }

  private fun diffSurveyCollections(
    old: SurveyDef,
    new: SurveyDef,
    emit: (delete: SurveyDef?, upsert: SurveyDef?) -> Unit,
  ) {
    MutationDiffs.keyed(old.form_template_origins, new.form_template_origins, { it.form_id }) {
      id,
      v ->
      if (v != null) emit(null, SurveyDef(form_template_origins = listOf(v)))
      else emit(SurveyDef(form_template_origins = listOf(FormTemplateOrigin(form_id = id))), null)
    }
    val oldFormsById = old.forms.associateBy { it.form_id }
    MutationDiffs.keyed(old.forms, new.forms, { it.form_id }) { id, v ->
      if (v != null) {
        emit(
          formUpdateDeleteMask(oldFormsById[id], v)?.let { SurveyDef(forms = listOf(it)) },
          SurveyDef(forms = listOf(v)),
        )
      } else {
        emit(SurveyDef(forms = listOf(FormDef(form_id = id))), null)
      }
    }
    MutationDiffs.keyed(old.entity_datasets, new.entity_datasets, { it.id }) { id, v ->
      if (v != null) emit(null, SurveyDef(entity_datasets = listOf(v)))
      else emit(SurveyDef(entity_datasets = listOf(EntityDatasetDef(id = id))), null)
    }
    MutationDiffs.keyed(old.form_launch_configs, new.form_launch_configs, { it.form_id }) { id, v ->
      if (v != null) emit(null, SurveyDef(form_launch_configs = listOf(v)))
      else emit(SurveyDef(form_launch_configs = listOf(FormLaunchConfig(form_id = id))), null)
    }
    MutationDiffs.keyed(old.form_concept_links, new.form_concept_links, { it.form_id }) { id, v ->
      if (v != null) emit(null, SurveyDef(form_concept_links = listOf(v)))
      else emit(SurveyDef(form_concept_links = listOf(FormConceptLinks(form_id = id))), null)
    }
  }

  private fun diffMapConfig(
    oldMap: MapConfig?,
    newMap: MapConfig?,
    emit: (delete: SurveyDef?, upsert: SurveyDef?) -> Unit,
  ) {
    if (oldMap == newMap) return
    if (newMap == null) {
      emit(SurveyDef(map_config = MapConfig()), null)
      return
    }
    // Clients no longer read or write `offline_tile_packages` (deprecated), so a survey's
    // packages never cause a change here.
    val withoutSparseFields = { m: MapConfig? ->
      m?.copy(
        layers = emptyList(),
        survey_area = null,
        offline_tile_packages = emptyList(),
        imagery_source_ids = emptyList(),
      )
    }
    if (withoutSparseFields(oldMap) != withoutSparseFields(newMap)) {
      emit(null, SurveyDef(map_config = newMap))
      return
    }
    if (oldMap?.survey_area != newMap.survey_area) {
      if (newMap.survey_area == null) {
        emit(SurveyDef(map_config = MapConfig(survey_area = SurveyArea())), null)
      } else {
        emit(null, SurveyDef(map_config = MapConfig(survey_area = newMap.survey_area)))
      }
    }
    val oldImagery = oldMap?.imagery_source_ids.orEmpty()
    if (oldImagery != newMap.imagery_source_ids) {
      if (newMap.imagery_source_ids.isEmpty()) {
        emit(SurveyDef(map_config = MapConfig(imagery_source_ids = oldImagery)), null)
      } else {
        emit(
          null,
          SurveyDef(map_config = MapConfig(imagery_source_ids = newMap.imagery_source_ids)),
        )
      }
    }
    MutationDiffs.keyed(oldMap?.layers.orEmpty(), newMap.layers, { it.id }) { id, v ->
      if (v != null) emit(null, SurveyDef(map_config = MapConfig(layers = listOf(v))))
      else emit(SurveyDef(map_config = MapConfig(layers = listOf(LayerDef(id = id)))), null)
    }
  }

  /** Sparse ACL mutations (one per changed collaborator, plus access rules if any changed). */
  fun acl(old: SurveyAcl, new: SurveyAcl): List<SurveyMutation> {
    val mutations = mutableListOf<SurveyMutation>()
    diffAclEntries(old, new, mutations)
    diffAclAccessRules(old, new)?.let { mutations += it }
    return mutations
  }

  private fun diffAclEntries(
    old: SurveyAcl,
    new: SurveyAcl,
    mutations: MutableList<SurveyMutation>,
  ) {
    MutationDiffs.keyed(old.entries, new.entries, { MutationKeys.aclEntryKey(it) }) { key, v ->
      if (v != null) {
        mutations += SurveyMutation(acl_upsert = SurveyAcl(entries = listOf(v)))
      } else {
        val removed = old.entries.firstOrNull { MutationKeys.aclEntryKey(it) == key }
        mutations +=
          SurveyMutation(
            acl_delete =
              SurveyAcl(
                entries =
                  listOf(
                    AclEntry(
                      id = removed?.id.orEmpty(),
                      email = removed?.email?.ifBlank { key } ?: key,
                      user_id = removed?.user_id.orEmpty(),
                    )
                  )
              )
          )
      }
    }
  }

  private fun diffAclAccessRules(old: SurveyAcl, new: SurveyAcl): SurveyMutation? {
    var up = SurveyAcl()
    var del = SurveyAcl()
    var hasUp = false
    var hasDel = false
    fun <T> diffField(
      a: T,
      b: T,
      isDefault: (T) -> Boolean,
      apply: SurveyAcl.(T) -> SurveyAcl,
    ) {
      if (a == b) return
      if (isDefault(b)) {
        del = del.apply(a)
        hasDel = true
      } else {
        up = up.apply(b)
        hasUp = true
      }
    }
    fun diffFlag(a: Boolean, b: Boolean, apply: SurveyAcl.(Boolean) -> SurveyAcl) {
      if (a == b) return
      if (b) {
        up = up.apply(true)
        hasUp = true
      } else {
        del = del.apply(true)
        hasDel = true
      }
    }
    diffField(
      old.sharing_policy,
      new.sharing_policy,
      { it == SharingPolicy.SHARING_POLICY_UNSPECIFIED },
    ) {
      copy(sharing_policy = it)
    }
    diffField(
      old.peer_data_visibility,
      new.peer_data_visibility,
      { it == PeerDataVisibility.PEER_DATA_VISIBILITY_UNSPECIFIED },
    ) {
      copy(peer_data_visibility = it)
    }
    diffFlag(old.collector_consent_required, new.collector_consent_required) {
      copy(collector_consent_required = it)
    }
    diffField(old.collector_consent_text, new.collector_consent_text, String::isEmpty) {
      copy(collector_consent_text = it)
    }
    diffFlag(old.care_sovereignty_applied, new.care_sovereignty_applied) {
      copy(care_sovereignty_applied = it)
    }
    diffField(old.owner_id, new.owner_id, String::isEmpty) { copy(owner_id = it) }
    diffField(
      old.default_role,
      new.default_role,
      { it == org.openforis.collectone.proto.survey.Role.ROLE_UNSPECIFIED },
    ) {
      copy(default_role = it)
    }
    return if (hasUp || hasDel) {
      SurveyMutation(acl_delete = del.takeIf { hasDel }, acl_upsert = up.takeIf { hasUp })
    } else {
      null
    }
  }

  /**
   * Branch delete mask clearing replaced `model`, `view`, and cleared scalar fields before merging
   * an updated [FormDef], so inserted or reordered `ViewComponent`s keep their exact position
   * instead of being appended by `mergeKeyedUpsert` and removed components or bindings do not
   * linger.
   */
  private fun formUpdateDeleteMask(prev: FormDef?, next: FormDef): FormDef? {
    if (prev == null) return null
    val del =
      FormDef(
        form_id = next.form_id,
        title = if (next.title.isEmpty()) prev.title.ifEmpty { "_" } else "",
        version = if (next.version.isEmpty()) prev.version.ifEmpty { "_" } else "",
        default_language =
          if (next.default_language.isEmpty()) prev.default_language.ifEmpty { "_" } else "",
        model = if (prev.model != null || next.model != null) ModelDef() else null,
        view = if (prev.view != null || next.view != null) ViewDef() else null,
      )
    return del.takeIf { it != FormDef(form_id = next.form_id) }
  }

  private fun diffQuotaLimits(
    old: QuotaLimits?,
    new: QuotaLimits?,
    emit: (delete: SurveyDef?, upsert: SurveyDef?) -> Unit,
  ) {
    if (old == new) return
    when {
      new == null -> emit(SurveyDef(quota_limits = QuotaLimits()), null)
      old == null -> emit(null, SurveyDef(quota_limits = new))
      else -> diffQuotaLimitFields(old, new, emit)
    }
  }

  private fun diffQuotaLimitFields(
    old: QuotaLimits,
    new: QuotaLimits,
    emit: (delete: SurveyDef?, upsert: SurveyDef?) -> Unit,
  ) {
    if (old.tier != new.tier) {
      if (new.tier == QuotaTier.QUOTA_TIER_UNSPECIFIED) {
        emit(SurveyDef(quota_limits = QuotaLimits(tier = old.tier)), null)
      } else {
        emit(null, SurveyDef(quota_limits = QuotaLimits(tier = new.tier)))
      }
    }
    fun intLimit(a: Int, b: Int, build: (Int) -> QuotaLimits) {
      if (a == b) return
      if (b == 0) emit(SurveyDef(quota_limits = build(a)), null)
      else emit(null, SurveyDef(quota_limits = build(b)))
    }
    intLimit(old.max_surveys_per_owner, new.max_surveys_per_owner) {
      QuotaLimits(max_surveys_per_owner = it)
    }
    intLimit(old.max_forms_per_survey, new.max_forms_per_survey) {
      QuotaLimits(max_forms_per_survey = it)
    }
    intLimit(old.max_questions_per_form, new.max_questions_per_form) {
      QuotaLimits(max_questions_per_form = it)
    }
    intLimit(old.max_photo_questions_per_form, new.max_photo_questions_per_form) {
      QuotaLimits(max_photo_questions_per_form = it)
    }
    intLimit(old.max_predefined_entities, new.max_predefined_entities) {
      QuotaLimits(max_predefined_entities = it)
    }
    intLimit(old.max_acl_users, new.max_acl_users) { QuotaLimits(max_acl_users = it) }
    intLimit(old.max_surveys_per_user, new.max_surveys_per_user) {
      QuotaLimits(max_surveys_per_user = it)
    }
    intLimit(old.max_adhoc_entities_per_user, new.max_adhoc_entities_per_user) {
      QuotaLimits(max_adhoc_entities_per_user = it)
    }
    intLimit(old.max_submissions_per_entity_per_user, new.max_submissions_per_entity_per_user) {
      QuotaLimits(max_submissions_per_entity_per_user = it)
    }
    intLimit(old.max_generated_entities, new.max_generated_entities) {
      QuotaLimits(max_generated_entities = it)
    }
    intLimit(old.max_area_vertices, new.max_area_vertices) { QuotaLimits(max_area_vertices = it) }
  }

  private fun diffTranslations(
    old: TranslationCatalog?,
    new: TranslationCatalog?,
    emit: (delete: SurveyDef?, upsert: SurveyDef?) -> Unit,
  ) {
    if (old == new) return
    when {
      new == null -> emit(SurveyDef(translations = TranslationCatalog()), null)
      old == null -> emit(null, SurveyDef(translations = new))
      needsCatalogReplace(old, new) ->
        emit(SurveyDef(translations = TranslationCatalog()), SurveyDef(translations = new))
      else -> diffTranslationLanguages(old, new, emit)
    }
  }

  private fun needsCatalogReplace(old: TranslationCatalog, new: TranslationCatalog): Boolean {
    val oldByLang = old.languages.associateBy { it.language }
    val clearedSortOrder =
      new.languages.any { (oldByLang[it.language]?.sort_order ?: 0) != 0 && it.sort_order == 0 }
    if (clearedSortOrder) return true
    if (new.languages.any { it.sort_order != 0 }) return false
    val newKeys = new.languages.map { it.language }
    val newKeySet = newKeys.toSet()
    val expectedOrder =
      old.languages.map { it.language }.filter { it in newKeySet } +
        newKeys.filter { it !in oldByLang }
    return expectedOrder != newKeys
  }

  private fun diffTranslationLanguages(
    old: TranslationCatalog,
    new: TranslationCatalog,
    emit: (delete: SurveyDef?, upsert: SurveyDef?) -> Unit,
  ) {
    val oldByLang = old.languages.associateBy { it.language }
    MutationDiffs.keyed(old.languages, new.languages, { it.language }) { lang, next ->
      val prev = oldByLang[lang]
      when {
        next == null ->
          emit(
            SurveyDef(
              translations = TranslationCatalog(languages = listOf(LanguageTranslation(lang)))
            ),
            null,
          )
        prev == null ->
          emit(null, SurveyDef(translations = TranslationCatalog(languages = listOf(next))))
        else -> diffLanguageTranslation(prev, next, emit)
      }
    }
  }

  private fun diffLanguageTranslation(
    old: LanguageTranslation,
    new: LanguageTranslation,
    emit: (delete: SurveyDef?, upsert: SurveyDef?) -> Unit,
  ) {
    val delDefault = old.is_default && !new.is_default
    val upDefault = !old.is_default && new.is_default
    val delStrings =
      old.strings.keys.filter { it !in new.strings }.associateWith { LocalizedString() }
    val upStrings = new.strings.filter { (key, value) -> old.strings[key] != value }
    val upSortOrder = if (new.sort_order != old.sort_order) new.sort_order else 0
    val delete =
      if (delDefault || delStrings.isNotEmpty()) {
        SurveyDef(
          translations =
            TranslationCatalog(
              languages =
                listOf(
                  LanguageTranslation(
                    language = new.language,
                    is_default = delDefault,
                    strings = delStrings,
                  )
                )
            )
        )
      } else {
        null
      }
    val upsert =
      if (upDefault || upStrings.isNotEmpty() || upSortOrder != 0) {
        SurveyDef(
          translations =
            TranslationCatalog(
              languages =
                listOf(
                  LanguageTranslation(
                    language = new.language,
                    is_default = upDefault,
                    strings = upStrings,
                    sort_order = upSortOrder,
                  )
                )
            )
        )
      } else {
        null
      }
    if (delete != null || upsert != null) emit(delete, upsert)
  }
}

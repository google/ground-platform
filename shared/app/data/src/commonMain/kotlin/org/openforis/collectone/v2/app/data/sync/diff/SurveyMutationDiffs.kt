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
package org.openforis.collectone.v2.app.data.sync.diff

import com.squareup.wire.ofEpochSecond
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.ModelDef
import openforis.collectone.v1.forms.ViewDef
import openforis.collectone.v1.survey.AclEntry
import openforis.collectone.v1.survey.EntityDatasetDef
import openforis.collectone.v1.survey.FormConceptLinks
import openforis.collectone.v1.survey.FormLaunchConfig
import openforis.collectone.v1.survey.FormTemplateOrigin
import openforis.collectone.v1.survey.LayerDef
import openforis.collectone.v1.survey.MapConfig
import openforis.collectone.v1.survey.PeerDataVisibility
import openforis.collectone.v1.survey.SharingPolicy
import openforis.collectone.v1.survey.SurveyAcl
import openforis.collectone.v1.survey.SurveyArea
import openforis.collectone.v1.survey.SurveyDef
import openforis.collectone.v1.survey.SurveyMutation
import openforis.collectone.v1.survey.SurveyOutcome
import openforis.collectone.v1.survey.SurveyState
import org.openforis.collectone.v2.core.mutation.MutationKeys

/** Sparse mutations for a survey definition and for its ACL. */
internal object SurveyMutationDiffs {
  /** Sparse mutations for a survey definition (saved revision or working copy). */
  fun survey(old: SurveyDef, new: SurveyDef): List<SurveyMutation> {
    val mutations = mutableListOf<SurveyMutation>()
    fun emit(delete: SurveyDef? = null, upsert: SurveyDef? = null) {
      mutations += SurveyMutation(delete = delete, upsert = upsert)
    }
    fun string(a: String, b: String, build: (String) -> SurveyDef) {
      if (a != b) {
        if (b.isEmpty()) emit(delete = build(a)) else emit(upsert = build(b))
      }
    }
    fun strings(a: List<String>, b: List<String>, build: (List<String>) -> SurveyDef) {
      if (a != b) {
        if (b.isEmpty()) emit(delete = build(a)) else emit(upsert = build(b))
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
    if (old.entity_count != new.entity_count) {
      if (new.entity_count == 0) {
        emit(delete = SurveyDef(entity_count = old.entity_count))
      } else {
        emit(upsert = SurveyDef(entity_count = new.entity_count))
      }
    }
    if (old.state != new.state) {
      if (new.state == SurveyState.SURVEY_STATE_UNSPECIFIED) {
        emit(delete = SurveyDef(state = old.state))
      } else {
        emit(upsert = SurveyDef(state = new.state))
      }
    }
    if (old.closed_at != new.closed_at) {
      if (new.closed_at == null) {
        emit(delete = SurveyDef(closed_at = old.closed_at ?: ofEpochSecond(1L, 0L)))
      } else {
        emit(upsert = SurveyDef(closed_at = new.closed_at))
      }
    }
    if (old.outcome != new.outcome) {
      if (new.outcome == null || new.outcome == SurveyOutcome()) {
        emit(delete = SurveyDef(outcome = SurveyOutcome()))
      } else {
        emit(upsert = SurveyDef(outcome = new.outcome))
      }
    }
    strings(old.supported_languages, new.supported_languages) {
      SurveyDef(supported_languages = it)
    }
    strings(old.purpose_ids, new.purpose_ids) { SurveyDef(purpose_ids = it) }
    strings(old.program_ids, new.program_ids) { SurveyDef(program_ids = it) }
    MutationDiffs.keyed(old.form_template_origins, new.form_template_origins, { it.form_id }) {
      id,
      v ->
      if (v != null) emit(upsert = SurveyDef(form_template_origins = listOf(v)))
      else
        emit(delete = SurveyDef(form_template_origins = listOf(FormTemplateOrigin(form_id = id))))
    }
    val oldFormsById = old.forms.associateBy { it.form_id }
    MutationDiffs.keyed(old.forms, new.forms, { it.form_id }) { id, v ->
      if (v != null) {
        emit(
          delete = formUpdateDeleteMask(oldFormsById[id], v)?.let { SurveyDef(forms = listOf(it)) },
          upsert = SurveyDef(forms = listOf(v)),
        )
      } else {
        emit(delete = SurveyDef(forms = listOf(FormDef(form_id = id))))
      }
    }
    MutationDiffs.keyed(old.entity_datasets, new.entity_datasets, { it.id }) { id, v ->
      if (v != null) emit(upsert = SurveyDef(entity_datasets = listOf(v)))
      else emit(delete = SurveyDef(entity_datasets = listOf(EntityDatasetDef(id = id))))
    }
    MutationDiffs.keyed(old.form_launch_configs, new.form_launch_configs, { it.form_id }) { id, v ->
      if (v != null) emit(upsert = SurveyDef(form_launch_configs = listOf(v)))
      else emit(delete = SurveyDef(form_launch_configs = listOf(FormLaunchConfig(form_id = id))))
    }
    MutationDiffs.keyed(old.form_concept_links, new.form_concept_links, { it.form_id }) { id, v ->
      if (v != null) emit(upsert = SurveyDef(form_concept_links = listOf(v)))
      else emit(delete = SurveyDef(form_concept_links = listOf(FormConceptLinks(form_id = id))))
    }
    val oldMap = old.map_config
    val newMap = new.map_config
    if (oldMap != newMap) {
      if (newMap == null) {
        emit(delete = SurveyDef(map_config = MapConfig()))
      } else {
        // Clients no longer read or write `offline_tile_packages` (deprecated), so a survey's
        // packages never cause a change here.
        val withoutLayersAndArea = { m: MapConfig? ->
          m?.copy(layers = emptyList(), survey_area = null, offline_tile_packages = emptyList())
        }
        if (withoutLayersAndArea(oldMap) != withoutLayersAndArea(newMap)) {
          emit(upsert = SurveyDef(map_config = newMap))
        } else {
          if (oldMap?.survey_area != newMap.survey_area) {
            if (newMap.survey_area == null) {
              emit(delete = SurveyDef(map_config = MapConfig(survey_area = SurveyArea())))
            } else {
              emit(upsert = SurveyDef(map_config = MapConfig(survey_area = newMap.survey_area)))
            }
          }
          MutationDiffs.keyed(oldMap?.layers.orEmpty(), newMap.layers, { it.id }) { id, v ->
            if (v != null) emit(upsert = SurveyDef(map_config = MapConfig(layers = listOf(v))))
            else {
              emit(delete = SurveyDef(map_config = MapConfig(layers = listOf(LayerDef(id = id)))))
            }
          }
        }
      }
    }
    return mutations
  }

  /** Sparse ACL mutations (one per changed collaborator, plus access rules if any changed). */
  fun acl(old: SurveyAcl, new: SurveyAcl): List<SurveyMutation> {
    val mutations = mutableListOf<SurveyMutation>()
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
    var up = SurveyAcl()
    var del = SurveyAcl()
    var hasUp = false
    var hasDel = false
    if (old.sharing_policy != new.sharing_policy) {
      if (new.sharing_policy == SharingPolicy.SHARING_POLICY_UNSPECIFIED) {
        del = del.copy(sharing_policy = old.sharing_policy)
        hasDel = true
      } else {
        up = up.copy(sharing_policy = new.sharing_policy)
        hasUp = true
      }
    }
    if (old.peer_data_visibility != new.peer_data_visibility) {
      if (new.peer_data_visibility == PeerDataVisibility.PEER_DATA_VISIBILITY_UNSPECIFIED) {
        del = del.copy(peer_data_visibility = old.peer_data_visibility)
        hasDel = true
      } else {
        up = up.copy(peer_data_visibility = new.peer_data_visibility)
        hasUp = true
      }
    }
    if (old.collector_consent_required != new.collector_consent_required) {
      if (new.collector_consent_required) {
        up = up.copy(collector_consent_required = true)
        hasUp = true
      } else {
        del = del.copy(collector_consent_required = true)
        hasDel = true
      }
    }
    if (old.collector_consent_text != new.collector_consent_text) {
      if (new.collector_consent_text.isEmpty()) {
        del = del.copy(collector_consent_text = old.collector_consent_text)
        hasDel = true
      } else {
        up = up.copy(collector_consent_text = new.collector_consent_text)
        hasUp = true
      }
    }
    if (old.care_sovereignty_applied != new.care_sovereignty_applied) {
      if (new.care_sovereignty_applied) {
        up = up.copy(care_sovereignty_applied = true)
        hasUp = true
      } else {
        del = del.copy(care_sovereignty_applied = true)
        hasDel = true
      }
    }
    if (old.owner_id != new.owner_id) {
      if (new.owner_id.isEmpty()) {
        del = del.copy(owner_id = old.owner_id)
        hasDel = true
      } else {
        up = up.copy(owner_id = new.owner_id)
        hasUp = true
      }
    }
    if (old.default_role != new.default_role) {
      if (new.default_role == openforis.collectone.v1.survey.Role.ROLE_UNSPECIFIED) {
        del = del.copy(default_role = old.default_role)
        hasDel = true
      } else {
        up = up.copy(default_role = new.default_role)
        hasUp = true
      }
    }
    if (hasUp || hasDel) {
      mutations +=
        SurveyMutation(acl_delete = del.takeIf { hasDel }, acl_upsert = up.takeIf { hasUp })
    }
    return mutations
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
}

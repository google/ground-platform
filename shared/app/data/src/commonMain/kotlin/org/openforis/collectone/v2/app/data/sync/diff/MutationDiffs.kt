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

import openforis.collectone.v1.data.EntityRecord
import openforis.collectone.v1.data.Geometry
import openforis.collectone.v1.data.ReviewStatus
import openforis.collectone.v1.data.SubmissionRecord
import openforis.collectone.v1.forms.TypedValue
import openforis.collectone.v1.survey.SurveyDef

/** A sparse `(delete, upsert)` pair describing a change to a domain proto [T]. */
data class SparseDiff<T>(val delete: T? = null, val upsert: T? = null) {
  val isEmpty: Boolean
    get() = delete == null && upsert == null
}

/**
 * Turns a record's old and new proto values into the fine-grained sparse `delete` and `upsert`
 * masks that transform one into the other. Server bookkeeping (revisions, versions, commit
 * timestamps, sync status) and server-owned fields (audit info, saved revision number) are ignored:
 * the client reads the server's values but never edits them. Keyed collection items are compared
 * one by one, so editing one form, member, or concept produces one sparse mutation.
 *
 * Applying the returned mutations to `old` with the shared core `*Mutations` objects reproduces
 * `new` for every field the RPCs can mutate; `requiresUpsert` reports changes outside those fields.
 *
 * proto3 can't tell an unset scalar from one upserted to its default, so clearing a field (empty
 * string, `false`, `*_UNSPECIFIED`, removed message) is sent as a `delete` mask that names the
 * field, never as an upsert of the default. Removed keyed items are deleted by key alone.
 */
object MutationDiffs {
  /** Sparse diff for an entity, and whether other fields changed too. */
  data class EntityDiff(val diff: SparseDiff<EntityRecord>, val requiresUpsert: Boolean) {
    val isEmpty: Boolean
      get() = diff.isEmpty && !requiresUpsert
  }

  private class EntityDiffBuilder {
    private var up = EntityRecord()
    private var del = EntityRecord()
    private var hasUp = false
    private var hasDel = false

    fun recordUpsert(transform: (EntityRecord) -> EntityRecord) {
      up = transform(up)
      hasUp = true
    }

    fun recordDelete(transform: (EntityRecord) -> EntityRecord) {
      del = transform(del)
      hasDel = true
    }

    fun <T> diffScalar(
      oldVal: T,
      newVal: T,
      isEmpty: (T) -> Boolean,
      apply: EntityRecord.(T) -> EntityRecord,
    ) {
      if (oldVal == newVal) return
      if (isEmpty(newVal)) {
        recordDelete { it.apply(oldVal) }
      } else {
        recordUpsert { it.apply(newVal) }
      }
    }

    fun toSparseDiff(): SparseDiff<EntityRecord> =
      SparseDiff(delete = del.takeIf { hasDel }, upsert = up.takeIf { hasUp })
  }

  /**
   * The label, geometry, and properties as sparse masks. Canonical and legacy geometry fields are
   * compared together: any change upserts the new one, and removing every geometry deletes it.
   */
  fun entity(old: EntityRecord, new: EntityRecord): EntityDiff {
    val builder = EntityDiffBuilder()
    builder.diffScalar(old.label, new.label, String::isEmpty) { copy(label = it) }
    diffEntityGeometry(old, new, builder)
    diffEntityProperties(old, new, builder)
    builder.diffScalar(old.dataset_name, new.dataset_name, String::isEmpty) {
      copy(dataset_name = it)
    }
    builder.diffScalar(old.layer_id, new.layer_id, String::isEmpty) { copy(layer_id = it) }
    builder.diffScalar(old.geo_id, new.geo_id, String::isEmpty) { copy(geo_id = it) }
    builder.diffScalar(old.area_hectares, new.area_hectares, { it == 0.0 }) {
      copy(area_hectares = it)
    }
    builder.diffScalar(old.perimeter_meters, new.perimeter_meters, { it == 0 }) {
      copy(perimeter_meters = it)
    }
    builder.diffScalar(old.color_hex, new.color_hex, { it == 0L }) { copy(color_hex = it) }
    builder.diffScalar(old.singular_type_label, new.singular_type_label, String::isEmpty) {
      copy(singular_type_label = it)
    }

    return EntityDiff(
      builder.toSparseDiff(),
      unpatchableEntityFields(old) != unpatchableEntityFields(new),
    )
  }

  private fun diffEntityGeometry(
    old: EntityRecord,
    new: EntityRecord,
    builder: EntityDiffBuilder,
  ) {
    if (geometryFields(old) == geometryFields(new)) return
    when {
      new.geometry != null -> builder.recordUpsert { it.copy(geometry = new.geometry) }
      new.point != null -> builder.recordUpsert { it.copy(point = new.point) }
      new.trace != null -> builder.recordUpsert { it.copy(trace = new.trace) }
      new.shape != null -> builder.recordUpsert { it.copy(shape = new.shape) }
      else -> builder.recordDelete { it.copy(geometry = Geometry()) }
    }
  }

  private fun diffEntityProperties(
    old: EntityRecord,
    new: EntityRecord,
    builder: EntityDiffBuilder,
  ) {
    val upProps = LinkedHashMap<String, TypedValue>()
    val delProps = LinkedHashMap<String, TypedValue>()
    for (key in (old.properties.keys + new.properties.keys).distinct()) {
      val value = new.properties[key]
      if (old.properties[key] != value) {
        if (value != null) upProps[key] = value else delProps[key] = TypedValue()
      }
    }
    if (upProps.isNotEmpty()) builder.recordUpsert { it.copy(properties = upProps) }
    if (delProps.isNotEmpty()) builder.recordDelete { it.copy(properties = delProps) }
  }

  private fun unpatchableEntityFields(record: EntityRecord): EntityRecord =
    normalize(record)
      .copy(
        label = "",
        geometry = null,
        point = null,
        trace = null,
        shape = null,
        properties = emptyMap(),
        dataset_name = "",
        layer_id = "",
        geo_id = "",
        area_hectares = 0.0,
        perimeter_meters = 0,
        color_hex = 0L,
        singular_type_label = "",
      )

  /** Sparse diff for a submission, and whether other fields changed too. */
  data class SubmissionDiff(val diff: SparseDiff<SubmissionRecord>, val requiresUpsert: Boolean) {
    val isEmpty: Boolean
      get() = diff.isEmpty && !requiresUpsert
  }

  /**
   * The map feature link, form version, quarantine flag, and review status as sparse masks; the
   * answers themselves (`record`) change only through a whole-record upsert ([upsertOf]).
   */
  fun submission(old: SubmissionRecord, new: SubmissionRecord): SubmissionDiff {
    var up = SubmissionRecord()
    var del = SubmissionRecord()
    var hasUp = false
    var hasDel = false

    if (old.entity_id != new.entity_id) {
      if (new.entity_id.isEmpty()) {
        del = del.copy(entity_id = old.entity_id)
        hasDel = true
      } else {
        up = up.copy(entity_id = new.entity_id)
        hasUp = true
      }
    }
    if (old.form_version != new.form_version) {
      if (new.form_version.isEmpty()) {
        del = del.copy(form_version = old.form_version)
        hasDel = true
      } else {
        up = up.copy(form_version = new.form_version)
        hasUp = true
      }
    }
    if (old.is_quarantined != new.is_quarantined) {
      if (new.is_quarantined) {
        up = up.copy(is_quarantined = true)
        hasUp = true
      } else {
        del = del.copy(is_quarantined = true)
        hasDel = true
      }
    }
    if (old.review_status != new.review_status) {
      if (new.review_status == ReviewStatus.REVIEW_STATUS_UNSPECIFIED) {
        del = del.copy(review_status = old.review_status)
        hasDel = true
      } else {
        up = up.copy(review_status = new.review_status)
        hasUp = true
      }
    }
    val patchable = { r: SubmissionRecord ->
      normalize(r)
        .copy(
          entity_id = "",
          form_version = "",
          is_quarantined = false,
          review_status = SubmissionRecord().review_status,
        )
    }
    return SubmissionDiff(
      SparseDiff(delete = del.takeIf { hasDel }, upsert = up.takeIf { hasUp }),
      patchable(old) != patchable(new),
    )
  }

  /**
   * [def] as a whole-record upsert: without the saved revision number, which the server numbers
   * itself. The server also ignores the `audit_info` of an upsert and stamps its own.
   */
  fun upsertOf(def: SurveyDef): SurveyDef = def.copy(saved_revision_number = 0L)

  /**
   * [record] as a whole-record upsert: without `server_updated_at`, which the server sets when it
   * accepts the upload. The server also ignores the `audit_info` of an upsert and stamps its own.
   */
  fun upsertOf(record: SubmissionRecord): SubmissionRecord = record.copy(server_updated_at = null)

  /** The canonical and legacy geometry fields of [r]. */
  private fun geometryFields(r: EntityRecord) = listOf(r.geometry, r.point, r.trace, r.shape)

  private fun normalize(r: EntityRecord) =
    r.copy(
      revision = 0L,
      commit_timestamp = null,
      sync_status_key = "",
      is_deleted = false,
      audit_info = null,
    )

  private fun normalize(r: SubmissionRecord) =
    r.copy(
      revision = 0L,
      commit_timestamp = null,
      server_updated_at = null,
      sync_status_key = "",
      is_deleted = false,
      audit_info = null,
    )

  /** Calls [emit] for every key whose item was added, changed (new value), or removed (`null`). */
  internal inline fun <T> keyed(
    old: List<T>,
    new: List<T>,
    keyOf: (T) -> String,
    emit: (String, T?) -> Unit,
  ) {
    val before = old.associateBy(keyOf)
    val after = new.associateBy(keyOf)
    for ((key, value) in after) if (before[key] != value) emit(key, value)
    for (key in before.keys) if (key !in after) emit(key, null)
  }
}

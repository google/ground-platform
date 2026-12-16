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

import org.openforis.collectone.proto.common.Geometry
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.PlotLock
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.data.SyncStatus
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.survey.SurveyDef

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
    builder.diffScalar(old.perimeter_meters, new.perimeter_meters, { it == 0.0 }) {
      copy(perimeter_meters = it)
    }
    builder.diffScalar(old.color, new.color, { it == null }) { copy(color = it) }
    builder.diffScalar(old.singular_type_label, new.singular_type_label, String::isEmpty) {
      copy(singular_type_label = it)
    }
    if (old.is_field_created != new.is_field_created) {
      if (new.is_field_created) builder.recordUpsert { it.copy(is_field_created = true) }
      else builder.recordDelete { it.copy(is_field_created = true) }
    }
    builder.diffScalar(old.s2_cell_token, new.s2_cell_token, String::isEmpty) {
      copy(s2_cell_token = it)
    }
    if (old.active_lock != new.active_lock) {
      val lock = new.active_lock
      if (lock == null) builder.recordDelete { it.copy(active_lock = PlotLock()) }
      else builder.recordUpsert { it.copy(active_lock = lock) }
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
        perimeter_meters = 0.0,
        color = null,
        singular_type_label = "",
        is_field_created = false,
        s2_cell_token = "",
        active_lock = null,
      )

  /** Sparse diff for a submission, and whether other fields changed too. */
  data class SubmissionDiff(val diff: SparseDiff<SubmissionRecord>, val requiresUpsert: Boolean) {
    val isEmpty: Boolean
      get() = diff.isEmpty && !requiresUpsert
  }

  /**
   * Sparse `(delete, upsert)` masks for every mutable field of a submission, including keyed
   * `field_entries`, keyed `geometry_polygons`, and recursive `record` fields. Only identity
   * changes (`submission_id`, `survey_id`, `form_id`) require a whole-record upsert ([upsertOf]).
   */
  fun submission(old: SubmissionRecord, new: SubmissionRecord): SubmissionDiff =
    SubmissionMutationDiffs.diff(old, new)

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
      sync_status = SyncStatus.SYNC_STATUS_UNSPECIFIED,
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

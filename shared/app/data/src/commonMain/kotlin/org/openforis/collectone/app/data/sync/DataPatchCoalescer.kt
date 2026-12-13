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
package org.openforis.collectone.app.data.sync

import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.ReviewStatus
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordNodeList
import org.openforis.collectone.proto.survey.QuotaLimits
import org.openforis.collectone.proto.survey.QuotaTier

/**
 * Granular field-key extraction and stripping helpers for [OutboxCoalescer] across sparse entity,
 * submission (including keyed `field_entries`, keyed `geometry_polygons`, and recursive `record`
 * answers), and organization `quota_limits` patches.
 */
internal object DataPatchCoalescer {
  fun entityKeys(record: EntityRecord, out: MutableSet<String>) {
    if (record.label.isNotEmpty()) out += "label"
    if (GeometryProtos.hasGeometry(record)) out += "geometry"
    for (k in record.properties.keys) out += "properties/$k"
    if (record.is_field_created) out += "is_field_created"
    if (record.s2_cell_token.isNotEmpty()) out += "s2_cell_token"
    if (record.active_lock != null) out += "active_lock"
    if (record.dataset_name.isNotEmpty()) out += "dataset_name"
    if (record.layer_id.isNotEmpty()) out += "layer_id"
    if (record.geo_id.isNotEmpty()) out += "geo_id"
    if (record.area_hectares != 0.0) out += "area_hectares"
    if (record.perimeter_meters != 0) out += "perimeter_meters"
    if (record.color_hex != 0L) out += "color_hex"
    if (record.singular_type_label.isNotEmpty()) out += "singular_type_label"
  }

  fun stripEntity(record: EntityRecord, superseded: (String) -> Boolean): EntityRecord? {
    val clearGeometry = GeometryProtos.hasGeometry(record) && superseded("geometry")
    val core =
      record.copy(
        label = clearString(record.label, "label", superseded),
        geometry = if (clearGeometry) null else record.geometry,
        point = if (clearGeometry) null else record.point,
        trace = if (clearGeometry) null else record.trace,
        shape = if (clearGeometry) null else record.shape,
        properties = record.properties.filterKeys { !superseded("properties/$it") },
        is_field_created = record.is_field_created && !superseded("is_field_created"),
        s2_cell_token = clearString(record.s2_cell_token, "s2_cell_token", superseded),
        active_lock = clearNullable(record.active_lock, "active_lock", superseded),
      )
    val next = stripEntityMetadata(core, superseded)
    return next.takeIf { it != EntityRecord() }
  }

  private fun stripEntityMetadata(
    record: EntityRecord,
    superseded: (String) -> Boolean,
  ): EntityRecord =
    record.copy(
      dataset_name = clearString(record.dataset_name, "dataset_name", superseded),
      layer_id = clearString(record.layer_id, "layer_id", superseded),
      geo_id = clearString(record.geo_id, "geo_id", superseded),
      area_hectares = if (superseded("area_hectares")) 0.0 else record.area_hectares,
      perimeter_meters = if (superseded("perimeter_meters")) 0 else record.perimeter_meters,
      color_hex = if (superseded("color_hex")) 0L else record.color_hex,
      singular_type_label =
        clearString(record.singular_type_label, "singular_type_label", superseded),
    )

  fun submissionKeys(record: SubmissionRecord, isUpsert: Boolean, out: MutableSet<String>) {
    submissionScalarKeys(record, out)
    keyedListKeys(record.field_entries, "field_entries", { it.question_name }, out)
    keyedListKeys(record.geometry_polygons, "geometry_polygons", { it.id }, out)
    keyedListKeys(record.media_attachments, "media_attachments", { it.file_name }, out)
    if (record.raw_payload != null) {
      out += "raw_payload"
      // Upserting `raw_payload` clears `record` (they share the `payload` oneof).
      if (isUpsert) out += "record"
    }
    val rec = record.record
    if (rec != null) {
      recordInstanceKeys(rec, out)
      // Upserting `record` clears `raw_payload` (they share the `payload` oneof).
      if (isUpsert) out += "raw_payload"
    }
  }

  private fun submissionScalarKeys(record: SubmissionRecord, out: MutableSet<String>) {
    if (record.entity_id.isNotEmpty()) out += "entity_id"
    if (record.form_version.isNotEmpty()) out += "form_version"
    if (record.is_quarantined) out += "is_quarantined"
    if (record.review_status != ReviewStatus.REVIEW_STATUS_UNSPECIFIED) out += "review_status"
    if (record.entity_label.isNotEmpty()) out += "entity_label"
    if (record.form_title.isNotEmpty()) out += "form_title"
    if (record.collector_name.isNotEmpty()) out += "collector_name"
    if (record.collector_email.isNotEmpty()) out += "collector_email"
    if (record.target_type_label.isNotEmpty()) out += "target_type_label"
    if (record.location != null) out += "location"
    if (record.metadata != null) out += "metadata"
    if (record.client_updated_at != null) out += "client_updated_at"
  }

  fun stripSubmission(
    record: SubmissionRecord,
    superseded: (String) -> Boolean,
  ): SubmissionRecord? {
    var r = stripSubmissionScalars(record, superseded)
    if (r.field_entries.isNotEmpty()) {
      r =
        r.copy(
          field_entries =
            stripKeyedList(r.field_entries, "field_entries", { it.question_name }, superseded)
        )
    }
    if (r.geometry_polygons.isNotEmpty()) {
      r =
        r.copy(
          geometry_polygons =
            stripKeyedList(r.geometry_polygons, "geometry_polygons", { it.id }, superseded)
        )
    }
    if (r.media_attachments.isNotEmpty()) {
      r =
        r.copy(
          media_attachments =
            stripKeyedList(r.media_attachments, "media_attachments", { it.file_name }, superseded)
        )
    }
    if (r.raw_payload != null && superseded("raw_payload")) r = r.copy(raw_payload = null)
    val rec = r.record
    if (rec != null) r = r.copy(record = stripRecordInstance(rec, superseded))
    return r.takeIf { it != SubmissionRecord() }
  }

  private fun stripSubmissionScalars(
    record: SubmissionRecord,
    superseded: (String) -> Boolean,
  ): SubmissionRecord =
    record.copy(
      entity_id = clearString(record.entity_id, "entity_id", superseded),
      form_version = clearString(record.form_version, "form_version", superseded),
      is_quarantined = record.is_quarantined && !superseded("is_quarantined"),
      review_status =
        if (superseded("review_status")) ReviewStatus.REVIEW_STATUS_UNSPECIFIED
        else record.review_status,
      entity_label = clearString(record.entity_label, "entity_label", superseded),
      form_title = clearString(record.form_title, "form_title", superseded),
      collector_name = clearString(record.collector_name, "collector_name", superseded),
      collector_email = clearString(record.collector_email, "collector_email", superseded),
      target_type_label = clearString(record.target_type_label, "target_type_label", superseded),
      location = clearNullable(record.location, "location", superseded),
      metadata = clearNullable(record.metadata, "metadata", superseded),
      client_updated_at = clearNullable(record.client_updated_at, "client_updated_at", superseded),
    )

  private fun clearString(value: String, key: String, superseded: (String) -> Boolean): String =
    if (value.isNotEmpty() && superseded(key)) "" else value

  private fun <T : Any> clearNullable(
    value: T?,
    key: String,
    superseded: (String) -> Boolean,
  ): T? = if (value != null && superseded(key)) null else value

  private fun <T> keyedListKeys(
    items: List<T>,
    prefix: String,
    keyOf: (T) -> String,
    out: MutableSet<String>,
  ) {
    if (items.isEmpty()) return
    if (items.all { keyOf(it).isNotEmpty() }) {
      for (item in items) out += "$prefix/${keyOf(item)}"
    } else {
      out += prefix
    }
  }

  private fun <T> stripKeyedList(
    items: List<T>,
    prefix: String,
    keyOf: (T) -> String,
    superseded: (String) -> Boolean,
  ): List<T> =
    if (items.all { keyOf(it).isNotEmpty() }) {
      items.filterNot { superseded("$prefix/${keyOf(it)}") }
    } else if (superseded(prefix)) {
      emptyList()
    } else {
      items
    }

  private fun recordInstanceKeys(rec: RecordInstance, out: MutableSet<String>) {
    if (rec == RecordInstance()) {
      out += "record"
      return
    }
    if (rec.form_id.isNotEmpty()) out += "record/form_id"
    if (rec.form_version.isNotEmpty()) out += "record/form_version"
    if (rec.metadata != null) out += "record/metadata"
    if (rec.audit_log != null) out += "record/audit_log"
    rec.data_?.let { recordNodeKeys(it, "record/data", out) }
  }

  private fun recordNodeKeys(node: RecordNode, prefix: String, out: MutableSet<String>) {
    if (node == RecordNode()) {
      out += prefix
      return
    }
    if (node.id.isNotEmpty()) out += "$prefix/@id"
    if (node.sort_order != 0) out += "$prefix/@sort_order"
    for ((k, v) in node.fields) {
      fieldValueKeys(v, "$prefix/$k", out)
    }
  }

  private fun fieldValueKeys(value: FieldValue, path: String, out: MutableSet<String>) {
    val group = value.node_value
    if (group != null && group != RecordNode()) {
      recordNodeKeys(group, path, out)
      return
    }
    val repeat = value.repeat_value
    if (repeat != null && repeat.nodes.isNotEmpty() && repeat.nodes.all { it.id.isNotEmpty() }) {
      for (entry in repeat.nodes) {
        val entryPath = "$path/${entry.id}"
        if (entry.fields.isEmpty() && entry.sort_order == 0) {
          out += entryPath
        } else {
          if (entry.sort_order != 0) out += "$entryPath/@sort_order"
          for ((k, v) in entry.fields) fieldValueKeys(v, "$entryPath/$k", out)
        }
      }
      return
    }
    out += path
  }

  private fun stripRecordInstance(
    rec: RecordInstance,
    superseded: (String) -> Boolean,
  ): RecordInstance? {
    if (rec == RecordInstance()) return if (superseded("record")) null else rec
    var r = rec
    if (r.form_id.isNotEmpty() && superseded("record/form_id")) r = r.copy(form_id = "")
    if (r.form_version.isNotEmpty() && superseded("record/form_version")) {
      r = r.copy(form_version = "")
    }
    if (r.metadata != null && superseded("record/metadata")) r = r.copy(metadata = null)
    if (r.audit_log != null && superseded("record/audit_log")) r = r.copy(audit_log = null)
    val data = r.data_
    if (data != null) r = r.copy(data_ = stripRecordNode(data, "record/data", superseded))
    // Never turn a branch delete/upsert into an empty `RecordInstance()` whole-record mask.
    return r.takeIf { it != RecordInstance() }
  }

  private fun stripRecordNode(
    node: RecordNode,
    prefix: String,
    superseded: (String) -> Boolean,
  ): RecordNode? {
    if (node == RecordNode()) return if (superseded(prefix)) null else node
    val remainingId = if (node.id.isNotEmpty() && superseded("$prefix/@id")) "" else node.id
    val remainingOrder =
      if (node.sort_order != 0 && superseded("$prefix/@sort_order")) 0 else node.sort_order
    val remainingFields = LinkedHashMap<String, FieldValue>(node.fields.size)
    for ((k, v) in node.fields) {
      stripFieldValue(v, "$prefix/$k", superseded)?.let { remainingFields[k] = it }
    }
    val next = node.copy(id = remainingId, sort_order = remainingOrder, fields = remainingFields)
    // Never turn a branch mask into an empty `RecordNode()` whole-node mask.
    return next.takeIf { it != RecordNode() }
  }

  private fun stripFieldValue(
    value: FieldValue,
    path: String,
    superseded: (String) -> Boolean,
  ): FieldValue? {
    val group = value.node_value
    if (group != null && group != RecordNode()) {
      return stripRecordNode(group, path, superseded)?.let { value.copy(node_value = it) }
    }
    val repeat = value.repeat_value
    if (repeat != null && repeat.nodes.isNotEmpty() && repeat.nodes.all { it.id.isNotEmpty() }) {
      val remaining = repeat.nodes.mapNotNull { entry -> stripRepeatEntry(entry, path, superseded) }
      return remaining
        .takeIf { it.isNotEmpty() }
        ?.let { value.copy(repeat_value = RecordNodeList(nodes = it)) }
    }
    return if (superseded(path)) null else value
  }

  private fun stripRepeatEntry(
    entry: RecordNode,
    repeatPath: String,
    superseded: (String) -> Boolean,
  ): RecordNode? {
    val entryPath = "$repeatPath/${entry.id}"
    if (entry.fields.isEmpty() && entry.sort_order == 0) {
      return if (superseded(entryPath)) null else entry
    }
    val remainingOrder =
      if (entry.sort_order != 0 && superseded("$entryPath/@sort_order")) 0 else entry.sort_order
    val remainingFields = LinkedHashMap<String, FieldValue>(entry.fields.size)
    for ((k, v) in entry.fields) {
      stripFieldValue(v, "$entryPath/$k", superseded)?.let { remainingFields[k] = it }
    }
    // Never turn a branch repeat mask into a bare-key leaf delete.
    if (remainingFields.isEmpty() && remainingOrder == 0) return null
    return entry.copy(sort_order = remainingOrder, fields = remainingFields)
  }

  fun quotaLimitsKeys(limits: QuotaLimits, out: MutableSet<String>) {
    if (limits == QuotaLimits()) {
      out += "quota_limits"
      return
    }
    if (limits.tier != QuotaTier.QUOTA_TIER_UNSPECIFIED) out += "quota_limits/tier"
    if (limits.max_surveys_per_owner != 0) out += "quota_limits/max_surveys_per_owner"
    if (limits.max_forms_per_survey != 0) out += "quota_limits/max_forms_per_survey"
    if (limits.max_questions_per_form != 0) out += "quota_limits/max_questions_per_form"
    if (limits.max_photo_questions_per_form != 0) out += "quota_limits/max_photo_questions_per_form"
    if (limits.max_predefined_entities != 0) out += "quota_limits/max_predefined_entities"
    if (limits.max_acl_users != 0) out += "quota_limits/max_acl_users"
    if (limits.max_surveys_per_user != 0) out += "quota_limits/max_surveys_per_user"
    if (limits.max_adhoc_entities_per_user != 0) out += "quota_limits/max_adhoc_entities_per_user"
    if (limits.max_submissions_per_entity_per_user != 0) {
      out += "quota_limits/max_submissions_per_entity_per_user"
    }
    if (limits.max_generated_entities != 0) out += "quota_limits/max_generated_entities"
    if (limits.max_area_vertices != 0) out += "quota_limits/max_area_vertices"
  }
}

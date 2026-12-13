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

import org.openforis.collectone.proto.data.ReviewStatus
import org.openforis.collectone.proto.data.SubmissionFieldEntryDef
import org.openforis.collectone.proto.data.SubmissionGeometryPolygonDef
import org.openforis.collectone.proto.data.SubmissionMediaDef
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.forms.AuditLog
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordMetadata
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordNodeList

/**
 * Sparse `(delete, upsert)` diff for [SubmissionRecord], including keyed `field_entries` (by
 * `question_name`), keyed `geometry_polygons` (by `id`), and recursive `record` answers (nested
 * groups and repeat entries keyed by `id`). Only identity fields (`submission_id`, `survey_id`,
 * `form_id`) require a whole-record upsert.
 */
internal object SubmissionMutationDiffs {
  private class Builder {
    private var up = SubmissionRecord()
    private var del = SubmissionRecord()
    private var hasUp = false
    private var hasDel = false

    fun upsert(transform: (SubmissionRecord) -> SubmissionRecord) {
      up = transform(up)
      hasUp = true
    }

    fun delete(transform: (SubmissionRecord) -> SubmissionRecord) {
      del = transform(del)
      hasDel = true
    }

    fun diffString(
      oldVal: String,
      newVal: String,
      apply: SubmissionRecord.(String) -> SubmissionRecord,
    ) {
      if (oldVal == newVal) return
      if (newVal.isEmpty()) delete { it.apply(oldVal) } else upsert { it.apply(newVal) }
    }

    fun <T : Any> diffMessage(
      oldVal: T?,
      newVal: T?,
      emptyMask: () -> T,
      apply: SubmissionRecord.(T?) -> SubmissionRecord,
    ) {
      if (oldVal == newVal) return
      if (newVal == null) delete { it.apply(emptyMask()) } else upsert { it.apply(newVal) }
    }

    fun toSparseDiff(): SparseDiff<SubmissionRecord> =
      SparseDiff(delete = del.takeIf { hasDel }, upsert = up.takeIf { hasUp })
  }

  fun diff(old: SubmissionRecord, new: SubmissionRecord): MutationDiffs.SubmissionDiff {
    val builder = Builder()
    diffScalars(old, new, builder)
    diffKeyedList(
      old = old.field_entries,
      new = new.field_entries,
      keyOf = { it.question_name },
      keyOnly = { SubmissionFieldEntryDef(question_name = it) },
      emptyClearMask = SubmissionFieldEntryDef(),
      onDelete = { items -> builder.delete { it.copy(field_entries = items) } },
      onUpsert = { items -> builder.upsert { it.copy(field_entries = items) } },
    )
    diffKeyedList(
      old = old.geometry_polygons,
      new = new.geometry_polygons,
      keyOf = { it.id },
      keyOnly = { SubmissionGeometryPolygonDef(id = it) },
      emptyClearMask = SubmissionGeometryPolygonDef(),
      onDelete = { items -> builder.delete { it.copy(geometry_polygons = items) } },
      onUpsert = { items -> builder.upsert { it.copy(geometry_polygons = items) } },
    )
    diffKeyedList(
      old = old.media_attachments,
      new = new.media_attachments,
      keyOf = { it.file_name },
      keyOnly = { SubmissionMediaDef(file_name = it) },
      emptyClearMask = SubmissionMediaDef(),
      onDelete = { items -> builder.delete { it.copy(media_attachments = items) } },
      onUpsert = { items -> builder.upsert { it.copy(media_attachments = items) } },
    )
    diffPayload(old, new, builder)
    val identityChanged =
      old.submission_id != new.submission_id ||
        old.survey_id != new.survey_id ||
        old.form_id != new.form_id
    return MutationDiffs.SubmissionDiff(builder.toSparseDiff(), requiresUpsert = identityChanged)
  }

  private fun diffScalars(old: SubmissionRecord, new: SubmissionRecord, builder: Builder) {
    builder.diffString(old.entity_id, new.entity_id) { copy(entity_id = it) }
    builder.diffString(old.form_version, new.form_version) { copy(form_version = it) }
    if (old.is_quarantined != new.is_quarantined) {
      if (new.is_quarantined) builder.upsert { it.copy(is_quarantined = true) }
      else builder.delete { it.copy(is_quarantined = true) }
    }
    if (old.review_status != new.review_status) {
      if (new.review_status == ReviewStatus.REVIEW_STATUS_UNSPECIFIED) {
        builder.delete { it.copy(review_status = old.review_status) }
      } else {
        builder.upsert { it.copy(review_status = new.review_status) }
      }
    }
    builder.diffString(old.entity_label, new.entity_label) { copy(entity_label = it) }
    builder.diffString(old.form_title, new.form_title) { copy(form_title = it) }
    builder.diffString(old.collector_name, new.collector_name) { copy(collector_name = it) }
    builder.diffString(old.collector_email, new.collector_email) { copy(collector_email = it) }
    builder.diffString(old.target_type_label, new.target_type_label) {
      copy(target_type_label = it)
    }
    builder.diffMessage(old.location, new.location, ::GeoPoint) { copy(location = it) }
    builder.diffMessage(old.metadata, new.metadata, ::RecordMetadata) { copy(metadata = it) }
    if (old.client_updated_at != new.client_updated_at) {
      val next = new.client_updated_at
      if (next == null) builder.delete { it.copy(client_updated_at = old.client_updated_at) }
      else builder.upsert { it.copy(client_updated_at = next) }
    }
  }

  private fun <T> diffKeyedList(
    old: List<T>,
    new: List<T>,
    keyOf: (T) -> String,
    keyOnly: (String) -> T,
    emptyClearMask: T,
    onDelete: (List<T>) -> Unit,
    onUpsert: (List<T>) -> Unit,
  ) {
    if (old == new) return
    val oldKeyed = old.hasUniqueKeys(keyOf)
    if (new.isEmpty()) {
      onDelete(if (oldKeyed) old.map { keyOnly(keyOf(it)) } else listOf(emptyClearMask))
      return
    }
    if (!oldKeyed || !new.hasUniqueKeys(keyOf)) {
      onUpsert(new)
      return
    }
    val deletes = mutableListOf<T>()
    val upserts = mutableListOf<T>()
    MutationDiffs.keyed(old, new, keyOf) { key, value ->
      if (value != null) upserts += value else deletes += keyOnly(key)
    }
    // Preserve pure reorders of existing keys without dropping untouched concurrent additions.
    if (deletes.isEmpty() && upserts.isEmpty()) {
      onDelete(old.map { keyOnly(keyOf(it)) })
      onUpsert(new)
      return
    }
    if (deletes.isNotEmpty()) onDelete(deletes)
    if (upserts.isNotEmpty()) onUpsert(upserts)
  }

  private fun diffPayload(old: SubmissionRecord, new: SubmissionRecord, builder: Builder) {
    if (old.record == new.record && old.raw_payload == new.raw_payload) return
    val newRaw = new.raw_payload
    if (newRaw != null) {
      builder.upsert { it.copy(raw_payload = newRaw) }
      return
    }
    val newRec = new.record
    if (newRec != null) {
      val oldRec = old.record
      if (oldRec == null) {
        builder.upsert { it.copy(record = newRec) }
      } else {
        val recDiff = diffRecordInstance(oldRec, newRec)
        recDiff.delete?.let { d -> builder.delete { it.copy(record = d) } }
        recDiff.upsert?.let { u -> builder.upsert { it.copy(record = u) } }
      }
      return
    }
    if (old.raw_payload != null) builder.delete { it.copy(raw_payload = old.raw_payload) }
    if (old.record != null) builder.delete { it.copy(record = RecordInstance()) }
  }

  private fun diffRecordInstance(
    old: RecordInstance,
    new: RecordInstance,
  ): SparseDiff<RecordInstance> {
    var del = RecordInstance()
    var up = RecordInstance()
    var hasDel = false
    var hasUp = false
    if (old.form_id != new.form_id) {
      if (new.form_id.isEmpty()) {
        del = del.copy(form_id = old.form_id)
        hasDel = true
      } else {
        up = up.copy(form_id = new.form_id)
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
    if (old.metadata != new.metadata) {
      if (new.metadata == null) {
        del = del.copy(metadata = RecordMetadata())
        hasDel = true
      } else {
        up = up.copy(metadata = new.metadata)
        hasUp = true
      }
    }
    if (old.audit_log != new.audit_log) {
      if (new.audit_log == null) {
        del = del.copy(audit_log = AuditLog())
        hasDel = true
      } else {
        up = up.copy(audit_log = new.audit_log)
        hasUp = true
      }
    }
    val dataDiff = diffRootRecordNode(old.data_, new.data_)
    if (dataDiff.delete != null) {
      del = del.copy(data_ = dataDiff.delete)
      hasDel = true
    }
    if (dataDiff.upsert != null) {
      up = up.copy(data_ = dataDiff.upsert)
      hasUp = true
    }
    return SparseDiff(delete = del.takeIf { hasDel }, upsert = up.takeIf { hasUp })
  }

  private fun diffRootRecordNode(old: RecordNode?, new: RecordNode?): SparseDiff<RecordNode> {
    if (old == new) return SparseDiff()
    if (new == null) return SparseDiff(delete = RecordNode())
    if (old == null || nodeClearsIdentity(old, new)) {
      return SparseDiff(delete = if (old != null) RecordNode() else null, upsert = new)
    }
    val fieldDiff = diffRecordNodeFields(old, new)
    val idChanged = old.id != new.id
    val orderChanged = old.sort_order != new.sort_order
    val upsert =
      if (fieldDiff.upsert != null || idChanged || orderChanged) {
        (fieldDiff.upsert ?: RecordNode()).copy(
          id = if (idChanged) new.id else "",
          sort_order = if (orderChanged) new.sort_order else 0,
        )
      } else {
        null
      }
    return SparseDiff(delete = fieldDiff.delete, upsert = upsert)
  }

  private fun diffRecordNodeFields(old: RecordNode, new: RecordNode): SparseDiff<RecordNode> {
    val delFields = LinkedHashMap<String, FieldValue>()
    val upFields = LinkedHashMap<String, FieldValue>()
    for (key in (old.fields.keys + new.fields.keys).distinct()) {
      val oldVal = old.fields[key]
      val newVal = new.fields[key]
      if (oldVal == newVal) continue
      val oldNode = oldVal?.node_value
      val newNode = newVal?.node_value
      val oldRepeat = oldVal?.repeat_value
      val newRepeat = newVal?.repeat_value
      when {
        newVal == null -> delFields[key] = FieldValue()
        oldVal == null -> upFields[key] = newVal
        oldNode != null && newNode != null ->
          diffNestedGroup(key, oldNode, newNode, newVal, delFields, upFields)
        oldRepeat != null && newRepeat != null ->
          diffRepeatList(key, oldRepeat.nodes, newRepeat.nodes, newVal, delFields, upFields)
        else -> upFields[key] = newVal
      }
    }
    return SparseDiff(
      delete = RecordNode(fields = delFields).takeIf { delFields.isNotEmpty() },
      upsert = RecordNode(fields = upFields).takeIf { upFields.isNotEmpty() },
    )
  }

  private fun diffNestedGroup(
    key: String,
    oldNode: RecordNode,
    newNode: RecordNode,
    newVal: FieldValue,
    delFields: MutableMap<String, FieldValue>,
    upFields: MutableMap<String, FieldValue>,
  ) {
    if (nodeClearsIdentity(oldNode, newNode)) {
      delFields[key] = FieldValue()
      upFields[key] = newVal
      return
    }
    val child = diffRecordNodeFields(oldNode, newNode)
    child.delete?.let { delFields[key] = FieldValue(node_value = it) }
    val idChanged = oldNode.id != newNode.id
    val orderChanged = oldNode.sort_order != newNode.sort_order
    if (child.upsert != null || idChanged || orderChanged) {
      upFields[key] =
        FieldValue(
          node_value =
            (child.upsert ?: RecordNode()).copy(
              id = if (idChanged) newNode.id else "",
              sort_order = if (orderChanged) newNode.sort_order else 0,
            )
        )
    }
  }

  private fun diffRepeatList(
    key: String,
    oldNodes: List<RecordNode>,
    newNodes: List<RecordNode>,
    newVal: FieldValue,
    delFields: MutableMap<String, FieldValue>,
    upFields: MutableMap<String, FieldValue>,
  ) {
    if (!oldNodes.hasUniqueKeys { it.id } || !newNodes.hasUniqueKeys { it.id }) {
      upFields[key] = newVal
      return
    }
    if (newNodes.isEmpty()) {
      delFields[key] =
        FieldValue(repeat_value = RecordNodeList(nodes = oldNodes.map { RecordNode(id = it.id) }))
      return
    }
    val oldById = oldNodes.associateBy { it.id }
    val newById = newNodes.associateBy { it.id }
    val delNodes = mutableListOf<RecordNode>()
    val upNodes = mutableListOf<RecordNode>()
    for (oldNode in oldNodes) {
      if (oldNode.id !in newById) delNodes += RecordNode(id = oldNode.id)
    }
    for (newNode in newNodes) {
      val oldNode = oldById[newNode.id]
      if (oldNode == null) {
        upNodes += newNode
      } else if (oldNode != newNode) {
        diffRepeatEntry(oldNode, newNode, delNodes, upNodes)
      }
    }
    if (delNodes.isEmpty() && upNodes.isEmpty()) {
      delNodes += oldNodes.map { RecordNode(id = it.id) }
      upNodes += newNodes
    }
    if (delNodes.isNotEmpty()) {
      delFields[key] = FieldValue(repeat_value = RecordNodeList(nodes = delNodes))
    }
    if (upNodes.isNotEmpty()) {
      upFields[key] = FieldValue(repeat_value = RecordNodeList(nodes = upNodes))
    }
  }

  private fun diffRepeatEntry(
    oldNode: RecordNode,
    newNode: RecordNode,
    delNodes: MutableList<RecordNode>,
    upNodes: MutableList<RecordNode>,
  ) {
    // `mergeRecordNode` treats `sort_order == 0` as unset, so resetting to 0 replaces the entry.
    if (oldNode.sort_order != 0 && newNode.sort_order == 0) {
      delNodes += RecordNode(id = newNode.id)
      upNodes += newNode
      return
    }
    val child = diffRecordNodeFields(oldNode, newNode)
    child.delete?.let { delNodes += it.copy(id = newNode.id) }
    val orderChanged = oldNode.sort_order != newNode.sort_order
    if (child.upsert != null || orderChanged) {
      upNodes +=
        (child.upsert ?: RecordNode()).copy(
          id = newNode.id,
          sort_order = if (orderChanged) newNode.sort_order else 0,
        )
    }
  }

  private fun nodeClearsIdentity(old: RecordNode, new: RecordNode): Boolean =
    (old.id.isNotEmpty() && new.id.isEmpty()) || (old.sort_order != 0 && new.sort_order == 0)

  private fun <T> List<T>.hasUniqueKeys(keyOf: (T) -> String): Boolean {
    if (isEmpty()) return true
    val seen = HashSet<String>(size)
    return all { item ->
      val key = keyOf(item)
      key.isNotEmpty() && seen.add(key)
    }
  }
}

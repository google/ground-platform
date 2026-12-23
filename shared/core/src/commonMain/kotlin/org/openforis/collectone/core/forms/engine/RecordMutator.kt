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
package org.openforis.collectone.core.forms.engine

import org.openforis.collectone.core.forms.xpath.model.XPathValue
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.RecordMetadata
import org.openforis.collectone.proto.forms.RecordNode

/**
 * Immutable tree manipulation and path resolution utilities for [RecordNode], [RecordMetadata], and
 * [FieldDefinition] hierarchies.
 */
internal object RecordMutator {
  /** Returns true if a [FieldValue] is null or contains an empty/unpopulated answer. */
  fun isFieldValueEmpty(fv: FieldValue?): Boolean {
    if (fv == null) return true
    return when {
      fv.scalar_value != null -> XPathValue.fromTypedValue(fv.scalar_value).isEmptyValue()
      fv.list_value != null ->
        fv.list_value.values.isEmpty() ||
          fv.list_value.values.all { XPathValue.fromTypedValue(it).isEmptyValue() }
      fv.node_value != null -> fv.node_value.fields.values.all { isFieldValueEmpty(it) }
      else -> true
    }
  }

  /**
   * Reads a [FieldValue] at [canonicalPath] from [rootNode] (or [metadata] if targeting
   * `meta/...`).
   */
  fun getFieldValue(
    rootNode: RecordNode,
    metadata: RecordMetadata?,
    rootAliases: Set<String>,
    canonicalPath: String,
  ): FieldValue? {
    val segments = RecordPaths.parseSegments(canonicalPath)
    val steps =
      if (segments.isNotEmpty() && segments.first() in rootAliases) {
        segments.drop(1)
      } else {
        segments
      }
    if (steps.isEmpty()) return FieldValue(node_value = rootNode)

    // Check if targeting <meta>
    if (steps.first() == "meta" && steps.size == 2) {
      val metaField = steps[1]
      RecordMetadataFields.readMetadataFieldValue(metadata, metaField)?.let {
        return it
      }
    }

    return getFromRecordNode(rootNode, steps, 0)
  }

  private fun getFromRecordNode(node: RecordNode, steps: List<String>, index: Int): FieldValue? {
    val fv = node.fields[steps[index]] ?: return null
    return when {
      index == steps.lastIndex -> fv
      fv.node_value != null -> getFromRecordNode(fv.node_value, steps, index + 1)
      else -> null
    }
  }

  /**
   * Writes [newValue] at [canonicalPath] into [rootNode] and/or [metadata], returning both updated
   * parts as a [RecordUpdate].
   */
  fun setFieldValue(
    rootNode: RecordNode,
    metadata: RecordMetadata?,
    rootAliases: Set<String>,
    canonicalPath: String,
    newValue: FieldValue?,
  ): RecordUpdate {
    val segments = RecordPaths.parseSegments(canonicalPath)
    val steps =
      if (segments.isNotEmpty() && segments.first() in rootAliases) {
        segments.drop(1)
      } else {
        segments
      }
    if (steps.isEmpty()) return RecordUpdate(rootNode, metadata)

    var updatedMetadata = metadata
    if (steps.first() == "meta" && steps.size == 2) {
      val metaField = steps[1]
      val metaUpdated =
        RecordMetadataFields.updateMetadataField(metadata ?: RecordMetadata(), metaField, newValue)
      if (metaUpdated != null) {
        updatedMetadata = metaUpdated
      }
    }

    val updatedRoot = setInRecordNode(rootNode, steps, 0, newValue)
    return RecordUpdate(updatedRoot, updatedMetadata)
  }

  private fun setInRecordNode(
    node: RecordNode,
    steps: List<String>,
    index: Int,
    newValue: FieldValue?,
  ): RecordNode {
    val seg = steps[index]
    val mutableFields = node.fields.toMutableMap()

    if (index == steps.lastIndex) {
      if (newValue == null) {
        mutableFields.remove(seg)
      } else {
        mutableFields[seg] = newValue
      }
      return RecordNode(fields = mutableFields)
    }

    val childNode = mutableFields[seg]?.node_value ?: RecordNode()
    mutableFields[seg] =
      FieldValue(node_value = setInRecordNode(childNode, steps, index + 1, newValue))
    return RecordNode(fields = mutableFields)
  }

  /**
   * Produces a pruned [RecordNode] omitting any fields and nested nodes marked non-relevant in
   * [relevancyMap] (per the XForms specification).
   */
  fun pruneNonRelevantNodes(
    node: RecordNode,
    currentPathPrefix: String,
    relevancyMap: Map<String, Boolean>,
  ): RecordNode {
    val prunedFields = linkedMapOf<String, FieldValue>()
    for ((fieldName, fv) in node.fields) {
      val fieldPath = "$currentPathPrefix/$fieldName"
      if (relevancyMap[fieldPath] == false) {
        continue
      }
      when {
        fv.node_value != null -> {
          prunedFields[fieldName] =
            FieldValue(
              node_value =
                pruneNonRelevantNodes(
                  node = fv.node_value,
                  currentPathPrefix = fieldPath,
                  relevancyMap = relevancyMap,
                )
            )
        }
        else -> {
          prunedFields[fieldName] = fv
        }
      }
    }
    return RecordNode(fields = prunedFields)
  }
}

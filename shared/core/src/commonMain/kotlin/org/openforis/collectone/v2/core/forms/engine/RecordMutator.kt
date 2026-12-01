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
package org.openforis.collectone.v2.core.forms.engine

import openforis.collectone.v1.forms.FieldDefinition
import openforis.collectone.v1.forms.FieldValue
import openforis.collectone.v1.forms.RecordMetadata
import openforis.collectone.v1.forms.RecordNode
import openforis.collectone.v1.forms.RecordNodeList
import org.openforis.collectone.v2.core.forms.xpath.model.XPathValue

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
      fv.repeat_value != null -> fv.repeat_value.nodes.isEmpty()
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
      if (segments.isNotEmpty() && segments.first().name in rootAliases) {
        segments.drop(1)
      } else {
        segments
      }
    if (steps.isEmpty()) return FieldValue(node_value = rootNode)

    // Check if targeting <meta>
    if (steps.first().name == "meta" && steps.size == 2) {
      val metaField = steps[1].name
      RecordMetadataFields.readMetadataFieldValue(metadata, metaField)?.let {
        return it
      }
    }

    return getFromRecordNode(rootNode, steps, 0)
  }

  private fun getFromRecordNode(
    node: RecordNode,
    steps: List<RecordPaths.PathSegment>,
    index: Int,
  ): FieldValue? {
    val seg = steps[index]
    val fv = node.fields[seg.name] ?: return null
    if (index == steps.lastIndex) {
      if (fv.repeat_value != null && seg.repeatIndex != null) {
        val targetNode = fv.repeat_value.nodes.getOrNull(seg.repeatIndex - 1) ?: return null
        return FieldValue(node_value = targetNode)
      }
      return fv
    }

    return when {
      fv.node_value != null -> getFromRecordNode(fv.node_value, steps, index + 1)
      fv.repeat_value != null -> {
        val repIdx = (seg.repeatIndex ?: 1) - 1
        val childNode = fv.repeat_value.nodes.getOrNull(repIdx) ?: return null
        getFromRecordNode(childNode, steps, index + 1)
      }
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
      if (segments.isNotEmpty() && segments.first().name in rootAliases) {
        segments.drop(1)
      } else {
        segments
      }
    if (steps.isEmpty()) return RecordUpdate(rootNode, metadata)

    var updatedMetadata = metadata
    if (steps.first().name == "meta" && steps.size == 2) {
      val metaField = steps[1].name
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
    steps: List<RecordPaths.PathSegment>,
    index: Int,
    newValue: FieldValue?,
  ): RecordNode {
    val seg = steps[index]
    val mutableFields = node.fields.toMutableMap()

    if (index == steps.lastIndex) {
      if (newValue == null) {
        mutableFields.remove(seg.name)
      } else {
        mutableFields[seg.name] = newValue
      }
      return RecordNode(fields = mutableFields)
    }

    val existing = mutableFields[seg.name]
    if (seg.repeatIndex != null || existing?.repeat_value != null) {
      val currentList = existing?.repeat_value?.nodes?.toMutableList() ?: mutableListOf()
      val targetIdx = (seg.repeatIndex ?: 1) - 1
      while (currentList.size <= targetIdx) {
        currentList.add(RecordNode())
      }
      currentList[targetIdx] = setInRecordNode(currentList[targetIdx], steps, index + 1, newValue)
      mutableFields[seg.name] = FieldValue(repeat_value = RecordNodeList(nodes = currentList))
    } else {
      val childNode = existing?.node_value ?: RecordNode()
      val updatedChild = setInRecordNode(childNode, steps, index + 1, newValue)
      mutableFields[seg.name] = FieldValue(node_value = updatedChild)
    }
    return RecordNode(fields = mutableFields)
  }

  /** Reads the list of repeat item [RecordNode]s at [repeatCanonicalPath]. */
  fun getRepeatInstances(
    rootNode: RecordNode,
    rootAliases: Set<String>,
    repeatCanonicalPath: String,
  ): List<RecordNode> {
    val segments = RecordPaths.parseSegments(repeatCanonicalPath)
    val steps =
      if (segments.isNotEmpty() && segments.first().name in rootAliases) {
        segments.drop(1)
      } else {
        segments
      }
    if (steps.isEmpty()) return emptyList()
    val fv = getFromRecordNode(rootNode, steps, 0)
    return fv?.repeat_value?.nodes ?: emptyList()
  }

  /** Replaces the list of repeat item [RecordNode]s at [repeatCanonicalPath]. */
  fun setRepeatInstances(
    rootNode: RecordNode,
    rootAliases: Set<String>,
    repeatCanonicalPath: String,
    instances: List<RecordNode>,
  ): RecordNode {
    val segments = RecordPaths.parseSegments(repeatCanonicalPath)
    val steps =
      if (segments.isNotEmpty() && segments.first().name in rootAliases) {
        segments.drop(1)
      } else {
        segments
      }
    if (steps.isEmpty()) return rootNode
    val repeatFv = FieldValue(repeat_value = RecordNodeList(nodes = instances))
    return setInRecordNode(rootNode, steps, 0, repeatFv)
  }

  /**
   * Produces a pruned [RecordNode] omitting any fields, groups, or repeat instances marked
   * non-relevant in [relevancyMap] (per the XForms specification).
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
        fv.repeat_value != null -> {
          val total = fv.repeat_value.nodes.size
          val keptNodes = mutableListOf<RecordNode>()
          for ((idx, itemNode) in fv.repeat_value.nodes.withIndex()) {
            val idx1 = idx + 1
            val indexedPath = "$fieldPath[$idx1]"
            val unindexedPath = if (total == 1) fieldPath else indexedPath
            val isInstanceRelevant =
              relevancyMap[indexedPath] ?: relevancyMap[unindexedPath] ?: true
            if (isInstanceRelevant) {
              keptNodes.add(
                pruneNonRelevantNodes(
                  node = itemNode,
                  currentPathPrefix = indexedPath,
                  relevancyMap = relevancyMap,
                )
              )
            }
          }
          prunedFields[fieldName] = FieldValue(repeat_value = RecordNodeList(nodes = keptNodes))
        }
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

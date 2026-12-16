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

import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordNodeList
import org.openforis.collectone.proto.forms.RecordSchema

/**
 * Builds the initial record of a form and the default node of a new repeat item from the schema's
 * template.
 */
internal object RecordTemplates {
  /**
   * Builds the initial [RecordNode] for a new form session by merging schema structure and default
   * values from `FormDef.model.primary_instance`.
   */
  fun buildInitialRecordNode(
    schema: RecordSchema?,
    defaultValues: RecordNode?,
    existingNode: RecordNode? = null,
  ): RecordNode {
    if (existingNode != null) {
      return mergeNodes(
        base = buildTemplateNode(schema?.fields ?: emptyList(), defaultValues),
        override = existingNode,
      )
    }
    return buildTemplateNode(schema?.fields ?: emptyList(), defaultValues)
  }

  /** Builds a default [RecordNode] for a newly inserted repeat instance. */
  fun buildDefaultRepeatItemNode(
    repeatFieldDef: FieldDefinition?,
    defaultTemplateNode: RecordNode? = null,
  ): RecordNode = buildTemplateNode(repeatFieldDef?.fields ?: emptyList(), defaultTemplateNode)

  private fun buildTemplateNode(
    schemaFields: List<FieldDefinition>,
    defaults: RecordNode?,
  ): RecordNode {
    val map = linkedMapOf<String, FieldValue>()
    val schemaByName = schemaFields.associateBy { it.name }

    for (fieldDef in schemaFields) {
      val defaultVal = defaults?.fields?.get(fieldDef.name)
      if (fieldDef.is_repeated && fieldDef.type == DataType.DATA_TYPE_MESSAGE) {
        val defaultRepeatItems = defaultVal?.repeat_value?.nodes ?: emptyList()
        val mergedItems = defaultRepeatItems.map { itemNode ->
          buildTemplateNode(fieldDef.fields, itemNode)
        }
        map[fieldDef.name] = FieldValue(repeat_value = RecordNodeList(nodes = mergedItems))
      } else if (fieldDef.type == DataType.DATA_TYPE_MESSAGE) {
        val childNode = buildTemplateNode(fieldDef.fields, defaultVal?.node_value)
        map[fieldDef.name] = FieldValue(node_value = childNode)
      } else if (defaultVal != null) {
        map[fieldDef.name] = defaultVal
      }
    }

    // Also include any default fields not explicitly listed in schemaFields
    for ((k, v) in defaults?.fields ?: emptyMap()) {
      if (!schemaByName.containsKey(k)) {
        map[k] = v
      }
    }
    return RecordNode(fields = map)
  }

  private fun mergeNodes(base: RecordNode, override: RecordNode): RecordNode {
    val merged = linkedMapOf<String, FieldValue>()
    merged.putAll(base.fields)
    for ((key, overVal) in override.fields) {
      val baseVal = merged[key]
      if (baseVal?.node_value != null && overVal.node_value != null) {
        merged[key] = FieldValue(node_value = mergeNodes(baseVal.node_value, overVal.node_value))
      } else {
        merged[key] = overVal
      }
    }
    return RecordNode(fields = merged)
  }
}

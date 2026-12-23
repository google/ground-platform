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

import kotlin.math.roundToInt
import org.openforis.collectone.core.forms.model.EntityState
import org.openforis.collectone.core.forms.model.FieldState
import org.openforis.collectone.core.forms.xpath.EvaluationContext
import org.openforis.collectone.core.forms.xpath.model.XPathValue
import org.openforis.collectone.proto.forms.EntityDeclaration
import org.openforis.collectone.proto.forms.TypedValue

/**
 * Evaluates the form's ODK Entities declarations: whether each entity is created or updated, its
 * id, label, offline sync versions and the properties saved from `entities:saveto` fields.
 */
internal class EntityStateEvaluator(private val compiled: CompiledForm) {

  /** Evaluates every declaration against [rootEvalContext] using the given [fieldStates]. */
  fun evaluate(
    fieldStates: Map<String, FieldState>,
    rootEvalContext: EvaluationContext,
  ): List<EntityState> {
    val declarations = compiled.formDef.model?.entities ?: emptyList()
    if (declarations.isEmpty()) return emptyList()
    val saveToProperties = collectSaveToProperties(fieldStates)
    return declarations.map { decl ->
      evaluateDeclaration(decl, fieldStates, saveToProperties, rootEvalContext)
    }
  }

  private fun collectSaveToProperties(
    fieldStates: Map<String, FieldState>
  ): Map<String, TypedValue> {
    val saveToProperties = linkedMapOf<String, TypedValue>()
    for (fs in fieldStates.values) {
      val saveTo =
        if (fs.isRelevant && !fs.isEmpty) {
          fs.binding?.entity_saveto?.takeIf { it.isNotEmpty() }
        } else null
      if (saveTo != null) {
        extractTypedValue(fs)?.let { saveToProperties[saveTo] = it }
      }
    }
    return saveToProperties
  }

  private fun evaluateDeclaration(
    decl: EntityDeclaration,
    fieldStates: Map<String, FieldState>,
    saveToProperties: Map<String, TypedValue>,
    rootEvalContext: EvaluationContext,
  ): EntityState {
    val createExpr = compiled.compileExpression(decl.create_condition)
    val updateExpr = compiled.compileExpression(decl.update_condition)
    val shouldCreate =
      when {
        createExpr != null -> createExpr.evaluateBoolean(rootEvalContext)
        updateExpr == null -> true
        else -> false
      }
    val shouldUpdate = updateExpr?.evaluateBoolean(rootEvalContext) ?: false
    val entityId =
      compiled.compileExpression(decl.entity_id_expression)?.evaluateString(rootEvalContext) ?: ""
    val label =
      compiled.compileExpression(decl.label_expression)?.evaluateString(rootEvalContext) ?: ""
    val sync = decl.sync_metadata

    return EntityState(
      dataset = decl.dataset,
      declaration = decl,
      shouldCreate = shouldCreate,
      shouldUpdate = shouldUpdate,
      entityId = entityId,
      label = label,
      baseVersion = evalOptionalInt(sync?.base_version_expression, rootEvalContext),
      trunkVersion = evalOptionalInt(sync?.trunk_version_expression, rootEvalContext),
      branchId =
        compiled
          .compileExpression(sync?.branch_id_expression)
          ?.evaluateString(rootEvalContext)
          ?.takeIf { it.isNotEmpty() },
      properties = collectMappedProperties(decl, fieldStates, saveToProperties),
    )
  }

  private fun evalOptionalInt(expr: String?, rootEvalContext: EvaluationContext): Int? =
    compiled
      .compileExpression(expr)
      ?.evaluateNumber(rootEvalContext)
      ?.takeIf { !it.isNaN() }
      ?.roundToInt()

  private fun collectMappedProperties(
    decl: EntityDeclaration,
    fieldStates: Map<String, FieldState>,
    saveToProperties: Map<String, TypedValue>,
  ): Map<String, TypedValue> {
    val mappedProps = linkedMapOf<String, TypedValue>()
    mappedProps.putAll(saveToProperties)
    for (mapping in decl.property_mappings) {
      if (mapping.entity_property.isEmpty() || mapping.source_field_path.isEmpty()) continue
      val canonicalSource =
        RecordPaths.resolveCanonicalPath(
          rawPath = mapping.source_field_path,
          rootName = compiled.rootName,
          rootAliases = compiled.rootAliases,
        )
      val sourceState = fieldStates[canonicalSource]
      if (sourceState != null && sourceState.isRelevant && !sourceState.isEmpty) {
        extractTypedValue(sourceState)?.let { mappedProps[mapping.entity_property] = it }
      }
    }
    return mappedProps
  }

  private fun extractTypedValue(fs: FieldState): TypedValue? =
    fs.value?.scalar_value ?: XPathValue.fromFieldValue(fs.value).toTypedValue(fs.dataType)
}

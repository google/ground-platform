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
package org.openforis.collectone.v2.core.forms.engine

import openforis.collectone.v1.forms.DataType
import openforis.collectone.v1.forms.FieldValue
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.RecordInstance
import openforis.collectone.v1.forms.RecordNode
import org.openforis.collectone.v2.core.forms.model.FormState
import org.openforis.collectone.v2.core.forms.xpath.model.XPathValue

/**
 * The evaluation pass behind every `FormEngine` operation: runs the record to convergence and
 * assembles the resulting form state.
 */
internal object FormEvaluationPipeline {
  internal fun evaluateInternal(
    pass: EvaluationPass,
    baseRecord: RecordInstance,
    rawRecordNode: RecordNode,
  ): FormState {
    val compiled = pass.compiled
    val record = ConvergenceLoop(pass).converge(baseRecord, rawRecordNode)
    val effectiveRecord =
      baseRecord.copy(
        form_id = baseRecord.form_id.ifEmpty { compiled.formDef.form_id },
        form_version = baseRecord.form_version.ifEmpty { compiled.formDef.version },
        metadata = record.metadata,
        data_ = record.prunedNode,
      )
    val rootEvalContext = pass.evaluationContext(effectiveRecord)

    val (fieldStates, validationErrors) =
      FieldStateEvaluator(
          pass = pass,
          effectiveRecord = effectiveRecord,
          rawNode = record.rawNode,
          relevancyMap = record.relevancyMap,
          rootEvalContext = rootEvalContext,
        )
        .evaluate()
    val rootComponents =
      ViewMaterializer(
          pass = pass,
          fieldStates = fieldStates,
          relevancyMap = record.relevancyMap,
          dynamicRepeatCounts = record.repeatCounts,
          effectiveRecord = effectiveRecord,
          rootEvalContext = rootEvalContext,
        )
        .materialize()
    val entityStates =
      EntityStateEvaluator(compiled)
        .evaluate(fieldStates = fieldStates, rootEvalContext = rootEvalContext)

    return FormState(
      formDef = compiled.formDef,
      recordInstance = effectiveRecord,
      rawRecordNode = record.rawNode,
      activeLanguage = pass.activeLanguage,
      availableLanguages =
        (compiled.formDef.model?.translations?.languages ?: emptyList()).map { it.language },
      fieldStates = fieldStates,
      rootComponents = rootComponents,
      entityStates = entityStates,
      validationErrors = validationErrors,
      pendingRequests = pass.pendingRequests.toList(),
      didNotConverge = !record.converged,
    )
  }

  internal fun resolveActiveLanguage(formDef: FormDef, requestedLanguage: String?): String {
    if (!requestedLanguage.isNullOrBlank()) return requestedLanguage
    if (formDef.default_language.isNotBlank()) return formDef.default_language
    val catalog = formDef.model?.translations
    return catalog?.languages?.find { it.is_default }?.language
      ?: catalog?.languages?.firstOrNull()?.language
      ?: "default"
  }

  internal fun coerceFieldValueToType(fv: FieldValue?, targetType: DataType): FieldValue? {
    if (fv == null) return null
    if (fv.list_value != null || fv.node_value != null || fv.repeat_value != null) return fv
    val scalar = fv.scalar_value ?: return fv
    if (targetType == DataType.DATA_TYPE_UNSPECIFIED) return fv
    val xpVal = XPathValue.fromTypedValue(scalar)
    return xpVal.toFieldValue(targetType) ?: fv
  }
}

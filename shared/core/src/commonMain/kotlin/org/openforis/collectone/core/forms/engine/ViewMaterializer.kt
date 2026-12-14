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

import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.model.ControlState
import org.openforis.collectone.core.forms.model.FieldState
import org.openforis.collectone.core.forms.model.ResolvedIntent
import org.openforis.collectone.core.forms.model.ResolvedLabel
import org.openforis.collectone.core.forms.model.ValidationStatus
import org.openforis.collectone.core.forms.model.WebHintAttribute
import org.openforis.collectone.core.forms.xpath.EvaluationContext
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.IntentConfig

/**
 * Turns the form's view controls into the [ControlState]s the runners render: resolves their
 * relevance, labels, hints, choices and intents.
 *
 * @property fieldStates every field's state, from [FieldStateEvaluator].
 * @property relevancyMap relevance keyed by canonical path, from [RelevanceEvaluator].
 * @property rootEvalContext an XPath context over the record without non-relevant values.
 */
internal class ViewMaterializer(
  private val pass: EvaluationPass,
  private val fieldStates: Map<String, FieldState>,
  private val relevancyMap: Map<String, Boolean>,
  private val rootEvalContext: EvaluationContext,
) {

  private val compiled = pass.compiled
  private val labels = LabelResolver(compiled, pass.activeLanguage)
  private val choices = ChoiceOptionsResolver(pass, labels)

  /** Resolves labels in the form's default language, the language web hints are written in. */
  private val defaultLanguageLabels by lazy {
    LabelResolver(compiled, FormEvaluationPipeline.resolveActiveLanguage(compiled.formDef, null))
  }

  /** Materializes the form's view controls. */
  fun materialize(): List<ControlState> =
    (compiled.formDef.view?.components ?: emptyList()).mapIndexedNotNull { idx, comp ->
      comp.control?.let { materializeControl(it, idx) }
    }

  private fun materializeControl(control: ControlDef, idx: Int): ControlState {
    val relPath = compiled.relativePathOf(control.field_ref)
    val canonicalPath =
      if (control.field_ref.isNotEmpty()) {
        RecordPaths.resolveCanonicalPath(
          rawPath = control.field_ref,
          rootName = compiled.rootName,
          rootAliases = compiled.rootAliases,
        )
      } else {
        "${pass.rootCanonicalPath}/_control_$idx"
      }

    val fieldState =
      fieldStates[canonicalPath]
        ?: FieldState(
          canonicalPath = canonicalPath,
          relativePath = relPath,
          binding = compiled.bindingsByRelativePath[relPath]?.binding,
          dataType = compiled.resolveDataType(relPath),
          value = null,
          rawValue = null,
          isEmpty = true,
          isRelevant = relevancyMap[canonicalPath] ?: true,
          isRequired = false,
          isReadOnly = control.type == ControlType.CONTROL_TRIGGER,
          isCalculated = false,
          validationStatus = ValidationStatus.Valid,
        )
    val isRelevant = fieldState.isRelevant
    val nodeCtx = positionContextAtPath(rootEvalContext, canonicalPath)
    val hint = labels.resolve(control.hint, nodeCtx)
    return ControlState(
      canonicalPath = canonicalPath,
      controlDef = control,
      fieldState = fieldState,
      isRelevant = isRelevant,
      label = labels.resolve(control.label, nodeCtx),
      hint = hint,
      webHint = resolveWebHint(control, fieldState.binding, hint, nodeCtx),
      appearance = control.appearance,
      options = if (isRelevant) choices.resolve(control, nodeCtx) else emptyList(),
      resolvedIntent = control.intent?.let { resolveIntentConfig(it, nodeCtx) },
      mediaCapture = MediaCapture.resolveSpec(control, fieldState.binding),
    )
  }

  /**
   * The [hint] of [control] with the wording of its `collectone:webHint` ([WebHintAttribute]), or
   * null when [binding] has none. A web hint is written in the form's default language, so it also
   * gives null when [hint] is a translation that reads differently from the default-language hint.
   */
  private fun resolveWebHint(
    control: ControlDef,
    binding: FieldBinding?,
    hint: ResolvedLabel?,
    evalContext: EvaluationContext,
  ): ResolvedLabel? {
    val webText = WebHintAttribute.textOf(binding) ?: return null
    if (hint == null) return ResolvedLabel(text = webText)
    val defaultLanguageHint = defaultLanguageLabels.resolve(control.hint, evalContext)
    return if (defaultLanguageHint?.text == hint.text) hint.copy(text = webText) else null
  }

  private fun resolveIntentConfig(
    intentConfig: IntentConfig,
    evalContext: EvaluationContext,
  ): ResolvedIntent {
    val evaluatedParams =
      intentConfig.parameters.mapValues { (_, rawExprOrLiteral) ->
        try {
          val expr = compiled.compileExpression(rawExprOrLiteral)
          expr?.evaluateString(evalContext) ?: rawExprOrLiteral
        } catch (_: Exception) {
          rawExprOrLiteral
        }
      }
    return ResolvedIntent(
      intentUri = intentConfig.intent_uri,
      parameters = evaluatedParams,
      responseMappings = intentConfig.response_mappings,
    )
  }
}

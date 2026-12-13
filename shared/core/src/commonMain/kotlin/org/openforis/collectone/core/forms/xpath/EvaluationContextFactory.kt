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
package org.openforis.collectone.core.forms.xpath

import org.openforis.collectone.core.forms.xpath.model.XPathNode
import org.openforis.collectone.core.forms.xpath.model.XPathValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordSchema

/**
 * Creates an [EvaluationContext] directly from a [RecordInstance] and optional [FormDef].
 *
 * @param recordInstance The populated form submission record.
 * @param formDef Optional form definition supplying schema, translations, choices, and inline
 *   datasets.
 * @param contextPath Optional slash-separated path to set as the initial context node (`.`).
 * @param secondaryInstanceProvider Optional custom secondary instance provider.
 */
public fun EvaluationContext.Companion.fromRecordInstance(
  recordInstance: RecordInstance,
  formDef: FormDef? = null,
  schema: RecordSchema? = formDef?.model?.primary_instance?.record_schema,
  contextPath: String? = null,
  secondaryInstanceProvider: SecondaryInstanceProvider? = null,
  activeLanguage: String? = formDef?.default_language,
  variables: Map<String, XPathValue> = emptyMap(),
  clockEpochMillis: () -> Long = { EvaluationContext.DEFAULT_EPOCH_MILLIS },
  utcOffsetMillis: (epochMillis: Long) -> Long = { 0L },
  randomSeed: Long? = null,
): EvaluationContext {
  val docRoot = XPathNode.fromRecordInstance(recordInstance, schema)
  val provider =
    secondaryInstanceProvider
      ?: (if (formDef != null) InMemorySecondaryInstanceProvider.fromFormDef(formDef)
      else SecondaryInstanceProvider.EMPTY)

  val baseContext =
    EvaluationContext(
      rootNode = docRoot,
      contextNode = docRoot.instanceElementNode,
      currentQuestionNode = docRoot.instanceElementNode,
      secondaryInstanceProvider = provider,
      formDef = formDef,
      activeLanguage = activeLanguage,
      variables = variables,
      clockEpochMillis = clockEpochMillis,
      utcOffsetMillis = utcOffsetMillis,
      randomSeed = randomSeed,
    )

  if (contextPath.isNullOrBlank()) {
    return baseContext
  }

  // Resolve initial context node from path
  val resolved = XPathEngine.evaluate(contextPath, baseContext)
  val targetNode =
    if (resolved is XPathValue.NodeSet && resolved.nodes.isNotEmpty()) {
      resolved.nodes.first()
    } else {
      docRoot.instanceElementNode
    }
  return baseContext.copy(
    contextNode = targetNode,
    currentQuestionNode = targetNode,
    contextPosition = targetNode.repeatIndex,
    contextSize = targetNode.siblingRepeatCount,
  )
}

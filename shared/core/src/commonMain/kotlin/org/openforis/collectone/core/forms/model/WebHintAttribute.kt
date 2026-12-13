/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.model

import org.openforis.collectone.core.forms.serialization.COLLECT_ONE_XFORMS_NAMESPACE
import org.openforis.collectone.core.forms.serialization.COLLECT_ONE_XFORMS_PREFIX
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.ForeignAttribute

/**
 * The `collectone:webHint` attribute of a question's `<bind>`: the wording of the question's hint
 * for web presentations, where the answer is given with a keyboard and pointer rather than in the
 * field (e.g. `Draw the plot boundary.` for a hint that reads `Walk or draw the plot boundary.`).
 *
 * It is a Collect One extension, so ProtoForms doesn't model it: it travels as one of
 * `FieldBinding.foreign_attributes`, which round-trip through XForms and XLSForm
 * (`bind::collectone:webHint`), and other XForms tools ignore it and show the `<hint>`.
 *
 * The value is plain text in the form's default language. It has no translations and no `<output>`
 * interpolation.
 */
public object WebHintAttribute {
  /** Local name of the attribute. */
  public const val LOCAL_NAME: String = "webHint"

  /** Qualified name under the conventional prefix. */
  public const val QUALIFIED_NAME: String = "$COLLECT_ONE_XFORMS_PREFIX:$LOCAL_NAME"

  /** Whether [namespaceUri] / [qualifiedName] name a `collectone:webHint` attribute, any prefix. */
  public fun matches(namespaceUri: String, qualifiedName: String): Boolean =
    namespaceUri == COLLECT_ONE_XFORMS_NAMESPACE && qualifiedName.substringAfter(':') == LOCAL_NAME

  /** The web hint of [binding], or null when it has none (or a blank one). */
  public fun textOf(binding: FieldBinding?): String? =
    binding
      ?.foreign_attributes
      .orEmpty()
      .firstOrNull { matches(it.namespace_uri, it.qualified_name) }
      ?.value_
      ?.takeIf { it.isNotBlank() }

  /** A `collectone:webHint` attribute holding [text]. */
  public fun attribute(text: String): ForeignAttribute =
    ForeignAttribute(
      namespace_uri = COLLECT_ONE_XFORMS_NAMESPACE,
      qualified_name = QUALIFIED_NAME,
      value_ = text,
    )
}

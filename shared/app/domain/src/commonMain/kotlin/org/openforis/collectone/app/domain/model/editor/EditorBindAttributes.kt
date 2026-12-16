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
package org.openforis.collectone.app.domain.model.editor

import org.openforis.collectone.core.forms.model.COLLECT_ONE_XFORMS_NAMESPACE
import org.openforis.collectone.core.forms.model.COLLECT_ONE_XFORMS_PREFIX
import org.openforis.collectone.core.forms.model.LEGACY_GROUND_XFORMS_NAMESPACE
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.ForeignAttribute

/**
 * Collect One's XForms `<bind>` foreign attributes (`collectone:deleted`, `collectone:label`,
 * `collectone:entity-label`) and generic foreign-attribute preservation.
 */
object EditorBindAttributes {
  /** Namespace of Collect One's XForms extensions. */
  const val COLLECT_ONE_NAMESPACE: String = COLLECT_ONE_XFORMS_NAMESPACE

  /** Qualified name Collect One writes on `<bind>` for soft-deleted questions. */
  const val DELETED_ATTRIBUTE: String = "$COLLECT_ONE_XFORMS_PREFIX:deleted"

  /** Qualified name Collect One writes on `<bind>` to preserve a soft-deleted question's label. */
  const val LABEL_ATTRIBUTE: String = "$COLLECT_ONE_XFORMS_PREFIX:label"

  /** Qualified name Collect One writes on `<bind>` when a question labels map features. */
  const val ENTITY_LABEL_ATTRIBUTE: String = "$COLLECT_ONE_XFORMS_PREFIX:entity-label"

  private const val DELETED_LOCAL_NAME = "deleted"
  private const val LABEL_LOCAL_NAME = "label"
  private const val ENTITY_LABEL_LOCAL_NAME = "entity-label"

  /** Whether [namespaceUri] / [qualifiedName] name a `collectone:deleted` attribute. */
  fun isDeletedAttribute(namespaceUri: String, qualifiedName: String): Boolean =
    (namespaceUri == COLLECT_ONE_NAMESPACE || namespaceUri == LEGACY_GROUND_XFORMS_NAMESPACE) &&
      qualifiedName.substringAfter(':') == DELETED_LOCAL_NAME

  /** Whether [namespaceUri] / [qualifiedName] name a `collectone:label` attribute. */
  fun isLabelAttribute(namespaceUri: String, qualifiedName: String): Boolean =
    (namespaceUri == COLLECT_ONE_NAMESPACE || namespaceUri == LEGACY_GROUND_XFORMS_NAMESPACE) &&
      qualifiedName.substringAfter(':') == LABEL_LOCAL_NAME

  /** Whether [namespaceUri] / [qualifiedName] name a `collectone:entity-label` attribute. */
  fun isEntityLabelAttribute(namespaceUri: String, qualifiedName: String): Boolean =
    (namespaceUri == COLLECT_ONE_NAMESPACE || namespaceUri == LEGACY_GROUND_XFORMS_NAMESPACE) &&
      qualifiedName.substringAfter(':') == ENTITY_LABEL_LOCAL_NAME

  /** Whether [binding] is flagged with `collectone:entity-label="true"`. */
  fun isEntityLabel(binding: FieldBinding?): Boolean =
    binding?.foreign_attributes.orEmpty().any {
      isEntityLabelAttribute(it.namespace_uri, it.qualified_name) &&
        it.value_.equals("true", ignoreCase = true)
    }

  /** Whether [binding] is flagged with `collectone:deleted="true"`. */
  fun isDeleted(binding: FieldBinding?): Boolean =
    binding?.foreign_attributes.orEmpty().any {
      isDeletedAttribute(it.namespace_uri, it.qualified_name) &&
        it.value_.equals("true", ignoreCase = true)
    }

  /** Preserved label stored in `collectone:label` on a soft-deleted [binding], if any. */
  fun deletedLabel(binding: FieldBinding?): String? =
    binding
      ?.foreign_attributes
      .orEmpty()
      .firstOrNull { isLabelAttribute(it.namespace_uri, it.qualified_name) }
      ?.value_
      ?.takeIf { it.isNotBlank() }

  /**
   * The foreign attributes of [question]'s `<bind>`: its preserved ones, then `collectone:deleted`
   * / `collectone:label` when [EditorQuestion.isDeleted] is true, and `collectone:entity-label`
   * when [EditorQuestion.useAsLabel] is true.
   */
  fun bindAttributes(question: EditorQuestion): List<ForeignAttribute> {
    val preserved =
      question.foreignAttributes
        .filterNot {
          isDeletedAttribute(it.namespaceUri, it.qualifiedName) ||
            isLabelAttribute(it.namespaceUri, it.qualifiedName) ||
            isEntityLabelAttribute(it.namespaceUri, it.qualifiedName)
        }
        .map {
          ForeignAttribute(
            namespace_uri = it.namespaceUri,
            qualified_name = it.qualifiedName,
            value_ = it.value,
          )
        }
    return buildList {
      addAll(preserved)
      if (question.isDeleted) {
        add(
          ForeignAttribute(
            namespace_uri = COLLECT_ONE_NAMESPACE,
            qualified_name = DELETED_ATTRIBUTE,
            value_ = "true",
          )
        )
        if (question.label.isNotBlank()) {
          add(
            ForeignAttribute(
              namespace_uri = COLLECT_ONE_NAMESPACE,
              qualified_name = LABEL_ATTRIBUTE,
              value_ = question.label,
            )
          )
        }
      }
      if (!question.isDeleted && question.useAsLabel && question.type.canLabelMapFeature) {
        add(
          ForeignAttribute(
            namespace_uri = COLLECT_ONE_NAMESPACE,
            qualified_name = ENTITY_LABEL_ATTRIBUTE,
            value_ = "true",
          )
        )
      }
    }
  }

  /** Generic foreign attributes of [binding], excluding Collect One's modeled attributes. */
  fun fromBinding(binding: FieldBinding?): List<EditorForeignAttribute> =
    binding
      ?.foreign_attributes
      .orEmpty()
      .filterNot { attribute ->
        isDeletedAttribute(attribute.namespace_uri, attribute.qualified_name) ||
          isLabelAttribute(attribute.namespace_uri, attribute.qualified_name) ||
          isEntityLabelAttribute(attribute.namespace_uri, attribute.qualified_name)
      }
      .map { attribute ->
        EditorForeignAttribute(attribute.namespace_uri, attribute.qualified_name, attribute.value_)
      }
}

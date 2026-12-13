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
package org.openforis.collectone.core.forms.model

import org.openforis.collectone.core.model.FormId
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.SecondaryInstance
import org.openforis.collectone.proto.forms.TypedValue

/**
 * Core domain model wrapping a [FormDef] Protocol Buffer message.
 *
 * Provides strongly typed access to form metadata, schema, bindings, secondary instances, and UI
 * view hierarchy without exposing raw interchange strings (such as XML or JSON) internally.
 */
public data class FormDefinition(val proto: FormDef) {
  val id: String
    get() = proto.form_id

  /** Strongly typed form identifier wrapping [id]. */
  public val formId: FormId
    get() = FormId(proto.form_id)

  val title: String
    get() = proto.title

  val version: String
    get() = proto.version

  val defaultLanguage: String
    get() = proto.default_language
}

/**
 * Core domain model wrapping a [RecordInstance] Protocol Buffer message.
 *
 * Represents a populated form record instance in memory and local storage.
 */
public data class FormRecordInstance(val proto: RecordInstance) {
  val formId: String
    get() = proto.form_id

  val formVersion: String
    get() = proto.form_version

  val instanceId: String
    get() = proto.metadata?.instance_id.orEmpty()
}

/** Constructs a [RecordNode] row for a [SecondaryInstance] from string column key-value pairs. */
public fun secondaryInstanceRow(vararg columns: Pair<String, String>): RecordNode =
  RecordNode(
    fields =
      columns.associate { (k, v) -> k to FieldValue(scalar_value = TypedValue(string_value = v)) }
  )

/** Constructs a [RecordNode] row for a [SecondaryInstance] from a string column map. */
public fun secondaryInstanceRow(columns: Map<String, String>): RecordNode =
  RecordNode(
    fields = columns.mapValues { (_, v) -> FieldValue(scalar_value = TypedValue(string_value = v)) }
  )

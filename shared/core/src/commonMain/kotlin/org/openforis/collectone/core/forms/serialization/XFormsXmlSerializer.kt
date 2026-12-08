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
package org.openforis.collectone.core.forms.serialization

import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.RecordInstance
import openforis.collectone.v1.forms.RecordSchema
import org.openforis.collectone.core.forms.serialization.xforms.FormDefXmlDeserializer
import org.openforis.collectone.core.forms.serialization.xforms.FormDefXmlSerializer
import org.openforis.collectone.core.forms.serialization.xforms.RecordInstanceXmlDeserializer
import org.openforis.collectone.core.forms.serialization.xforms.RecordInstanceXmlSerializer

/**
 * Primary Kotlin Multiplatform serializer and deserializer for XForms XML documents to and from
 * ProtoForms protocol buffer models ([FormDef] and [RecordInstance]).
 */
public object XFormsXmlSerializer {

  /**
   * Deserializes an XForms XML form definition (`<h:html>...</h:html>`) into a [FormDef] protobuf
   * model.
   */
  public fun deserializeFormDef(xml: String): FormDef = FormDefXmlDeserializer.deserialize(xml)

  /**
   * Serializes a [FormDef] protobuf model into an XForms XML form definition string
   * (`<h:html>...</h:html>`).
   */
  public fun serialize(formDef: FormDef, prettyPrint: Boolean = true): String =
    FormDefXmlSerializer.serialize(formDef, prettyPrint = prettyPrint)

  /** Explicit alias for [serialize] on a [FormDef] protobuf model. */
  public fun serializeFormDef(formDef: FormDef, prettyPrint: Boolean = true): String =
    FormDefXmlSerializer.serialize(formDef, prettyPrint = prettyPrint)

  /**
   * Deserializes an XForms submission instance XML (`<data id="...">...</data>`) into a
   * [RecordInstance] protobuf model.
   *
   * @param xml The XML string representing the submission instance.
   * @param schema Optional [RecordSchema] to guide field type resolution.
   * @param formDef Optional [FormDef] from which schema and bindings can be resolved.
   */
  public fun deserializeRecordInstance(
    xml: String,
    schema: RecordSchema? = null,
    formDef: FormDef? = null,
  ): RecordInstance =
    RecordInstanceXmlDeserializer.deserialize(xml = xml, schema = schema, formDef = formDef)

  /**
   * Serializes a [RecordInstance] protobuf model into an XForms submission instance XML string
   * (`<data id="...">...</data>`).
   */
  public fun serialize(
    record: RecordInstance,
    rootElementName: String = "data",
    prettyPrint: Boolean = true,
  ): String =
    RecordInstanceXmlSerializer.serialize(
      record = record,
      rootElementName = rootElementName,
      prettyPrint = prettyPrint,
    )

  /** Explicit alias for [serialize] on a [RecordInstance] protobuf model. */
  public fun serializeRecordInstance(
    record: RecordInstance,
    rootElementName: String = "data",
    prettyPrint: Boolean = true,
  ): String =
    RecordInstanceXmlSerializer.serialize(
      record = record,
      rootElementName = rootElementName,
      prettyPrint = prettyPrint,
    )

  /** Formats a [FormDef] protobuf model into a `textproto` string. */
  public fun serializeFormDefToTextProto(formDef: FormDef): String =
    TextProtoSerializer.serializeFormDef(formDef)

  /** Parses a `textproto` string into a [FormDef] protobuf model. */
  public fun deserializeFormDefFromTextProto(textproto: String): FormDef =
    TextProtoSerializer.deserializeFormDef(textproto)

  /** Formats a [RecordInstance] protobuf model into a `textproto` string. */
  public fun serializeRecordInstanceToTextProto(record: RecordInstance): String =
    TextProtoSerializer.serializeRecordInstance(record)

  /** Parses a `textproto` string into a [RecordInstance] protobuf model. */
  public fun deserializeRecordInstanceFromTextProto(textproto: String): RecordInstance =
    TextProtoSerializer.deserializeRecordInstance(textproto)
}

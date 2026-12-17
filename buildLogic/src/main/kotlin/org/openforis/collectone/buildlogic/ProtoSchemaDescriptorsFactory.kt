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
package org.openforis.collectone.buildlogic

import com.squareup.wire.schema.EnumType
import com.squareup.wire.schema.Extend
import com.squareup.wire.schema.Field
import com.squareup.wire.schema.MessageType
import com.squareup.wire.schema.ProtoType
import com.squareup.wire.schema.Schema
import com.squareup.wire.schema.SchemaHandler
import com.squareup.wire.schema.Service
import com.squareup.wire.schema.Type
import okio.Path
import okio.buffer

/**
 * Wire schema handler that writes a Kotlin table of the messages and enums reachable from some root
 * messages: each message's fields (name, number, type, presence, `oneof`) in declaration order, and
 * each enum's constants.
 *
 * Wire's generated Kotlin classes carry no field metadata outside the JVM, so codecs in common code
 * (the ProtoJSON and textproto serializers of `shared/core`) read this table instead of naming
 * every field by hand. Configure it in a `wire { custom { … } }` block with these options:
 * - `roots`: comma-separated fully qualified message names to start from.
 * - `package`: package of the generated file.
 * - `name`: name of the generated `ProtoSchema` value (and of the file).
 *
 * Map fields are described like `protoc` does: as repeated messages of a synthetic
 * `<FieldName>Entry` type with a `key` (1) and a `value` (2) field.
 */
class ProtoSchemaDescriptorsFactory : SchemaHandler.Factory {
  override fun create(
    includes: List<String>,
    excludes: List<String>,
    exclusive: Boolean,
    outDirectory: String,
    options: Map<String, String>,
  ): SchemaHandler {
    val roots = options.require("roots").split(',').map(String::trim).filter(String::isNotEmpty)
    require(roots.isNotEmpty()) { "Option 'roots' names no message" }
    return ProtoSchemaDescriptorsHandler(
      roots = roots,
      packageName = options.require("package"),
      valueName = options.require("name"),
    )
  }

  private fun Map<String, String>.require(key: String): String =
    get(key)?.trim()?.takeIf(String::isNotEmpty)
      ?: throw IllegalArgumentException("Missing option '$key'")

  private companion object {
    private const val serialVersionUID = 1L
  }
}

private class ProtoSchemaDescriptorsHandler(
  private val roots: List<String>,
  private val packageName: String,
  private val valueName: String,
) : SchemaHandler() {

  override fun handle(schema: Schema, context: Context) {
    val source = ProtoSchemaDescriptorsSource(schema, roots, packageName, valueName).render()
    val directory = context.outDirectory / packageName.replace('.', '/')
    context.fileSystem.createDirectories(directory)
    context.fileSystem.sink(directory / "$valueName.kt").buffer().use { it.writeUtf8(source) }
  }

  // Everything is written by handle(Schema, Context) above, as one file.
  override fun handle(type: Type, context: Context): Path? = null

  override fun handle(service: Service, context: Context): List<Path> = emptyList()

  override fun handle(extend: Extend, field: Field, context: Context): Path? = null
}

/** Renders the generated Kotlin source. */
private class ProtoSchemaDescriptorsSource(
  private val schema: Schema,
  private val roots: List<String>,
  private val packageName: String,
  private val valueName: String,
) {
  private val messages = linkedMapOf<String, List<FieldLine>>()
  private val mapEntries = mutableSetOf<String>()
  /** The constants (name and number) of each enum, by the enum's full name. */
  private val enums = linkedMapOf<String, List<Pair<String, Int>>>()

  fun render(): String {
    roots.forEach { visit(ProtoType.get(it)) }
    return buildString {
      appendLine(
        "// Generated from the .proto files by ProtoSchemaDescriptorsFactory (buildLogic)."
      )
      appendLine("// Do not edit.")
      appendLine("package $packageName")
      appendLine()
      for (type in IMPORTED_TYPES) {
        appendLine("import org.openforis.collectone.core.proto.schema.$type")
      }
      appendLine()
      appendLine("/** The messages and enums reachable from ${roots.joinToString()}. */")
      appendLine("internal val $valueName: ProtoSchema by lazy {")
      appendLine("  ProtoSchema(")
      appendLine("    messages =")
      appendLine("      listOf(")
      repeat(messages.size) { appendLine("        message$it(),") }
      appendLine("      ),")
      appendLine("    enums =")
      appendLine("      listOf(")
      repeat(enums.size) { appendLine("        enum$it(),") }
      appendLine("      ),")
      appendLine("  )")
      appendLine("}")
      messages.entries.forEachIndexed { i, (name, fields) ->
        appendLine()
        appendLine("private fun message$i() =")
        appendLine("  ProtoMessageDescriptor(")
        appendLine("    \"$name\",")
        appendLine("    listOf(")
        fields.forEach { appendLine("      ${it.render()},") }
        appendLine("    ),")
        if (name in mapEntries) appendLine("    isMapEntry = true,")
        appendLine("  )")
      }
      enums.entries.forEachIndexed { i, (name, constants) ->
        appendLine()
        appendLine("private fun enum$i() =")
        appendLine("  ProtoEnumDescriptor(")
        appendLine("    \"$name\",")
        appendLine("    listOf(")
        constants.forEach { (constant, number) ->
          appendLine("      \"$constant\" to $number,")
        }
        appendLine("    ),")
        appendLine("  )")
      }
    }
  }

  private fun visit(type: ProtoType) {
    val name = type.toString()
    if (type.isScalar || name in messages || name in enums) return
    when (val resolved = schema.getType(type)) {
      is EnumType -> enums[name] = resolved.constants.map { it.name to it.tag }
      is MessageType -> {
        messages[name] = emptyList() // Marks the type visited before recursing.
        val wellKnown = WELL_KNOWN_TYPES[name]
        messages[name] = wellKnown ?: fieldsOf(resolved)
        require(!name.startsWith("google.protobuf.") || wellKnown != null) {
          "Add the layout of $name to WELL_KNOWN_TYPES"
        }
        wellKnown?.forEach { field -> field.typeName?.let(::visitWellKnown) }
      }
      null ->
        throw IllegalArgumentException(
          "Proto type $name is not in the schema; check the imports and the source paths"
        )
      else -> throw IllegalArgumentException("Unsupported proto type $name")
    }
  }

  /**
   * Adds the well-known type [name] a well-known message refers to, and the ones it refers to in
   * turn. Their layouts come from the tables below rather than from the schema, which doesn't link
   * the members of well-known types nothing else refers to.
   */
  private fun visitWellKnown(name: String) {
    if (name in messages || name in enums) return
    WELL_KNOWN_ENUMS[name]?.let {
      enums[name] = it
      return
    }
    val fields =
      WELL_KNOWN_TYPES[name]
        ?: WELL_KNOWN_MAP_ENTRIES[name]?.also { mapEntries += name }
        ?: throw IllegalArgumentException("Add the layout of $name to WELL_KNOWN_TYPES")
    messages[name] = fields
    fields.forEach { field -> field.typeName?.let(::visitWellKnown) }
  }

  /** The fields of [message] in declaration order, `oneof` members included. */
  private fun fieldsOf(message: MessageType): List<FieldLine> =
    message.fieldsAndOneOfFields
      .sortedWith(compareBy({ it.location.line }, { it.location.column }))
      .map { field ->
        val type =
          requireNotNull(field.type) {
            "${message.type}.${field.name} has no resolved type; link the schema first"
          }
        if (type.isMap) {
          val entryName = "${message.type}.${entryTypeName(field.name)}"
          visitMapEntry(entryName, type)
          FieldLine(field.name, field.tag, "MESSAGE", "REPEATED", typeName = entryName)
        } else {
          visit(type)
          FieldLine(
            name = field.name,
            number = field.tag,
            type = fieldType(type),
            label = label(field, type),
            oneof = message.oneOfs.firstOrNull { field in it.fields }?.name,
            typeName = typeNameOf(type),
          )
        }
      }

  private fun visitMapEntry(entryName: String, mapType: ProtoType) {
    if (entryName in messages) return
    mapEntries += entryName
    val key = requireNotNull(mapType.keyType) { "$entryName: $mapType is not a map type" }
    val value = requireNotNull(mapType.valueType) { "$entryName: $mapType is not a map type" }
    visit(value)
    // Entry fields are always written, like protoc's map entries.
    messages[entryName] =
      listOf(
        FieldLine("key", 1, fieldType(key), "EXPLICIT"),
        FieldLine("value", 2, fieldType(value), "EXPLICIT", typeName = typeNameOf(value)),
      )
  }

  private fun label(field: Field, type: ProtoType): String =
    when {
      field.isRepeated -> "REPEATED"
      field.isOneOf || field.label == Field.Label.OPTIONAL || fieldType(type) == "MESSAGE" ->
        "EXPLICIT"
      else -> "IMPLICIT"
    }

  private fun fieldType(type: ProtoType): String =
    when {
      type.isScalar -> type.simpleName.uppercase()
      schema.getType(type) is EnumType -> "ENUM"
      else -> "MESSAGE"
    }

  private fun typeNameOf(type: ProtoType): String? = if (type.isScalar) null else type.toString()

  private fun entryTypeName(fieldName: String): String =
    fieldName.split('_').joinToString("") { it.replaceFirstChar(Char::uppercaseChar) } + "Entry"

  private class FieldLine(
    val name: String,
    val number: Int,
    val type: String,
    val label: String,
    val oneof: String? = null,
    val typeName: String? = null,
  ) {
    fun render(): String = buildString {
      append(
        "ProtoFieldDescriptor(\"$name\", $number, ProtoFieldType.$type, ProtoFieldLabel.$label"
      )
      oneof?.let { append(", oneof = \"$it\"") }
      typeName?.let { append(", typeName = \"$it\"") }
      append(")")
    }
  }

  private companion object {
    val IMPORTED_TYPES =
      listOf(
        "ProtoEnumDescriptor",
        "ProtoFieldDescriptor",
        "ProtoFieldLabel",
        "ProtoFieldType",
        "ProtoMessageDescriptor",
        "ProtoSchema",
      )

    const val STRUCT_FIELDS_ENTRY = "google.protobuf.Struct.FieldsEntry"

    /**
     * Wire links only the referenced members of the types it loads from the proto path, like the
     * well-known `google.protobuf` types it bundles, so their fields aren't in the schema. Their
     * layout is fixed by the protobuf specification.
     */
    val WELL_KNOWN_TYPES =
      mapOf(
        "google.protobuf.Any" to
          listOf(
            FieldLine("type_url", 1, "STRING", "IMPLICIT"),
            FieldLine("value", 2, "BYTES", "IMPLICIT"),
          ),
        "google.protobuf.Duration" to
          listOf(
            FieldLine("seconds", 1, "INT64", "IMPLICIT"),
            FieldLine("nanos", 2, "INT32", "IMPLICIT"),
          ),
        // The wrapper of `google.type.Color.alpha`.
        "google.protobuf.FloatValue" to listOf(FieldLine("value", 1, "FLOAT", "IMPLICIT")),
        "google.protobuf.Timestamp" to
          listOf(
            FieldLine("seconds", 1, "INT64", "IMPLICIT"),
            FieldLine("nanos", 2, "INT32", "IMPLICIT"),
          ),
        "google.protobuf.Struct" to
          listOf(FieldLine("fields", 1, "MESSAGE", "REPEATED", typeName = STRUCT_FIELDS_ENTRY)),
        "google.protobuf.Value" to
          listOf(
            FieldLine("null_value", 1, "ENUM", "EXPLICIT", "kind", "google.protobuf.NullValue"),
            FieldLine("number_value", 2, "DOUBLE", "EXPLICIT", "kind"),
            FieldLine("string_value", 3, "STRING", "EXPLICIT", "kind"),
            FieldLine("bool_value", 4, "BOOL", "EXPLICIT", "kind"),
            FieldLine("struct_value", 5, "MESSAGE", "EXPLICIT", "kind", "google.protobuf.Struct"),
            FieldLine("list_value", 6, "MESSAGE", "EXPLICIT", "kind", "google.protobuf.ListValue"),
          ),
        "google.protobuf.ListValue" to
          listOf(FieldLine("values", 1, "MESSAGE", "REPEATED", typeName = "google.protobuf.Value")),
      )

    /** The synthetic entry types of the map fields of [WELL_KNOWN_TYPES]. */
    val WELL_KNOWN_MAP_ENTRIES =
      mapOf(
        STRUCT_FIELDS_ENTRY to
          listOf(
            FieldLine("key", 1, "STRING", "EXPLICIT"),
            FieldLine("value", 2, "MESSAGE", "EXPLICIT", typeName = "google.protobuf.Value"),
          )
      )

    /** The constants of the enums [WELL_KNOWN_TYPES] refer to. */
    val WELL_KNOWN_ENUMS = mapOf("google.protobuf.NullValue" to listOf("NULL_VALUE" to 0))
  }
}

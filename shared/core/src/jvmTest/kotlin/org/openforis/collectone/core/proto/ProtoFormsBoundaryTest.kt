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
package org.openforis.collectone.core.proto

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Guards the boundary between `.proto` files in `shared/protos/forms/` and the XForms codec under
 * `shared/core/src/commonMain/kotlin/org/openforis/collectone/core/forms/serialization/xforms/`.
 *
 * Every top-level message declared in `shared/protos/forms/` (and every nested/reachable
 * `org.openforis.collectone.proto.forms` message) is inspected via [FullyPopulatedProtos] Wire
 * metadata. Each field must either be referenced by the XForms serializer/deserializer package
 * (both its declaring message's simple name and a property/named-arg reference to its Wire Kotlin
 * field name appear in non-comment code) or be listed in one of the documented, shrink-only
 * exclusion sets below.
 *
 * Note: text-level matching intentionally allows shared field names (such as sparse-mutation `id`)
 * when the declaring message itself participates in the XForms codec, keeping the check free of
 * brittle false positives while immediately flagging new fields and unhandled messages.
 */
class ProtoFormsBoundaryTest {
  private val repoRoot = File("../..").canonicalFile
  private val formsProtoDir = File(repoRoot, "shared/protos/forms")
  private val xformsDir =
    File(
      repoRoot,
      "shared/core/src/commonMain/kotlin/org/openforis/collectone/core/forms/serialization/xforms",
    )

  private fun discoverFormsMessageClasses(): List<Class<*>> {
    val protoFiles =
      formsProtoDir.listFiles { file -> file.isFile && file.extension == "proto" }.orEmpty()
    assertTrue(protoFiles.isNotEmpty(), "No .proto files found in $formsProtoDir (run from core)")

    val discovered = linkedSetOf<Class<*>>()
    for (proto in protoFiles.sorted()) {
      val stripped = stripComments(proto.readText())
      TOP_LEVEL_MESSAGE.findAll(stripped).forEach { match ->
        val className = "$FORMS_PACKAGE.${match.groupValues[1]}"
        val root = Class.forName(className)
        FullyPopulatedProtos.walkMessageTypes(root) { type ->
          if (type.name.startsWith("$FORMS_PACKAGE.")) {
            discovered += type
          }
        }
      }
    }
    return discovered.sortedBy { it.name }
  }

  private fun xformsSourceText(): String {
    val files = xformsDir.listFiles { file -> file.isFile && file.extension == "kt" }.orEmpty()
    assertTrue(files.isNotEmpty(), "No XForms Kotlin files found in $xformsDir")
    return files.sorted().joinToString("\n") { stripComments(it.readText()) }
  }

  private fun stripComments(source: String): String =
    LINE_COMMENT.replace(BLOCK_COMMENT.replace(source, ""), "")

  private fun isReferenced(
    type: Class<*>,
    field: FullyPopulatedProtos.ProtoField,
    xformsCode: String,
  ): Boolean {
    val messageRegex = Regex("""\b${Regex.escape(type.simpleName)}\b""")
    if (!messageRegex.containsMatchIn(xformsCode)) return false
    val ktName = Regex.escape(field.javaField.name)
    val fieldRegex = Regex("""(?:\.|::)$ktName\b|\b$ktName\s*=""")
    return fieldRegex.containsMatchIn(xformsCode)
  }

  @Test
  fun formsProtoDiscoveryCoversEveryProtoFile() {
    val classes = discoverFormsMessageClasses()
    assertTrue(classes.size >= 30, "Expected at least 30 forms proto messages, got ${classes.size}")
    assertEquals(
      emptySet(),
      EXCLUDED_FIELDS.filter { '.' !in it }.toSet(),
      "Exclusion keys must be DeclaringMessage.field_name",
    )
  }

  @Test
  fun everyFormsProtoFieldIsReferencedByXFormsOrExcluded() {
    val xformsCode = xformsSourceText()
    val allFields = sortedSetOf<String>()
    val unreferenced = sortedSetOf<String>()

    for (type in discoverFormsMessageClasses()) {
      for (field in FullyPopulatedProtos.fieldsOf(type)) {
        val key = "${type.simpleName}.${field.name}"
        allFields += key
        if (!isReferenced(type, field, xformsCode)) {
          unreferenced += key
        }
      }
    }

    val unexpected = unreferenced - EXCLUDED_FIELDS
    val stale = EXCLUDED_FIELDS - unreferenced
    val unknown = EXCLUDED_FIELDS - allFields
    if (unexpected.isEmpty() && stale.isEmpty() && unknown.isEmpty()) return

    fail(
      buildString {
        if (unexpected.isNotEmpty()) {
          appendLine("Forms proto fields not referenced in xforms/ and missing from allowlist:")
          unexpected.forEach { appendLine("  \"$it\",") }
        }
        if (stale.isNotEmpty()) {
          appendLine("Allowlisted fields now referenced in xforms/ (or removed); delete them:")
          stale.forEach { appendLine("  \"$it\",") }
        }
        if (unknown.isNotEmpty()) {
          appendLine("Allowlisted fields not found in shared/protos/forms/*.proto:")
          unknown.forEach { appendLine("  \"$it\",") }
        }
      }
    )
  }

  private companion object {
    const val FORMS_PACKAGE = "org.openforis.collectone.proto.forms"
    val BLOCK_COMMENT = Regex("""/\*[\s\S]*?\*/""")
    val LINE_COMMENT = Regex("""//.*""")
    val TOP_LEVEL_MESSAGE = Regex("""(?m)^message\s+([A-Za-z0-9_]+)\s*\{""")

    /**
     * Explicit 0-based list ordering used for sparse-mutation addressing. ODK XForms XML preserves
     * order positionally via element sequence rather than an explicit attribute.
     */
    val SPARSE_MUTATION_ORDERING =
      setOf(
        "ActionDef.sort_order",
        "ChoiceItem.sort_order",
        "FieldDefinition.sort_order",
        "FormDef.sort_order",
        "LanguageTranslation.sort_order",
        "RecordNode.sort_order",
        "SecondaryInstance.sort_order",
        "ViewComponent.sort_order",
      )

    /**
     * `google.protobuf.Struct` extension data: ProtoJSON and textproto read and write it, but it
     * has no XForms XML form and is not emitted there.
     */
    val STRUCT_EXTENSIONS =
      setOf(
        "ControlDef.custom_extensions",
        "FieldBinding.custom_extensions",
        "FormDef.custom_extensions",
        "ModelDef.custom_extensions",
      )

    /**
     * Client audit logging configuration and recorded telemetry events (`audit_log.proto`). Stored
     * as a sidecar CSV/audit payload rather than serialized inline into the XForms XML codec.
     */
    val AUDIT_LOG_TELEMETRY =
      setOf(
        "AuditConfig.enabled",
        "AuditConfig.location_max_age_seconds",
        "AuditConfig.location_min_interval_seconds",
        "AuditConfig.location_priority",
        "AuditConfig.track_changes",
        "AuditConfig.track_changes_reasons",
        "AuditEvent.end_time",
        "AuditEvent.event",
        "AuditEvent.field_path",
        "AuditEvent.location",
        "AuditEvent.new_value",
        "AuditEvent.old_value",
        "AuditEvent.start_time",
        "AuditLog.events",
        "ModelDef.audit_config",
        "RecordInstance.audit_log",
        "RecordMetadata.audit_config",
      )

    /** Optional compiled protobuf type names for pre-compiled schemas (not part of ODK XForms). */
    val COMPILED_SCHEMA_METADATA =
      setOf("FieldDefinition.type_name", "PrimaryInstance.message_type_name")

    /**
     * Editor/runtime cascading-select and inline choice metadata not emitted directly into XForms
     * `<item>` / control XML attributes.
     */
    val CASCADE_AND_CHOICE_METADATA =
      setOf("ChoiceItem.parent_value", "ChoiceItem.properties", "ControlDef.parent_question_key")

    /** External intent result-key mappings not serialized in the XForms XML codec. */
    val INTENT_RESPONSE_MAPPINGS = setOf("IntentConfig.response_mappings")

    val EXCLUDED_FIELDS =
      SPARSE_MUTATION_ORDERING +
        STRUCT_EXTENSIONS +
        AUDIT_LOG_TELEMETRY +
        COMPILED_SCHEMA_METADATA +
        CASCADE_AND_CHOICE_METADATA +
        INTENT_RESPONSE_MAPPINGS
  }
}

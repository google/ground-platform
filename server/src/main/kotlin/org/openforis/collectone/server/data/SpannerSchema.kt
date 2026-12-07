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
package org.openforis.collectone.server.data

import com.google.cloud.spanner.DatabaseAdminClient
import com.google.protobuf.DescriptorProtos.DescriptorProto
import com.google.protobuf.DescriptorProtos.FileDescriptorSet
import com.google.protobuf.Message
import org.slf4j.LoggerFactory

/**
 * The user data service's Spanner schema (`src/main/resources/spanner/schema.sql`) and the proto
 * descriptors its `PROTO` columns use (`spanner/descriptors.pb`, generated from `shared/protos` at
 * build time).
 */
object SpannerSchema {
  private const val SCHEMA_RESOURCE = "/spanner/schema.sql"
  private const val DESCRIPTORS_RESOURCE = "/spanner/descriptors.pb"

  private val logger = LoggerFactory.getLogger(SpannerSchema::class.java)

  /** The schema's DDL statements, in order, with `CREATE PROTO BUNDLE` transitively expanded. */
  val statements: List<String> by lazy {
    rawStatements.map { statement ->
      if (statement.startsWith("CREATE PROTO BUNDLE")) {
        protoBundleTypes.joinToString(
          separator = ",\n  ",
          prefix = "CREATE PROTO BUNDLE (\n  ",
          postfix = "\n)",
        ) {
          "`$it`"
        }
      } else {
        statement
      }
    }
  }

  private val rawStatements: List<String> by lazy {
    resource(SCHEMA_RESOURCE)
      .decodeToString()
      .lines()
      .filterNot { it.trimStart().startsWith("--") }
      .joinToString("\n")
      .split(Regex(";\\s*\n"))
      .map { it.trim().removeSuffix(";").trim() }
      .filter { it.isNotEmpty() }
  }

  /** `FileDescriptorSet` of the protos stored in `PROTO` columns. */
  val descriptors: ByteArray by lazy { resource(DESCRIPTORS_RESOURCE) }

  /**
   * Fully qualified proto types included in `CREATE PROTO BUNDLE`: the root types declared in
   * `schema.sql` plus every message and enum transitively referenced by their fields (excluding
   * synthetic protobuf `map_entry` messages). Cloud Spanner requires this closure at DDL time even
   * though the local emulator does not.
   */
  val protoBundleTypes: List<String> by lazy {
    val roots = bundleTypesIn(rawStatements.first { it.startsWith("CREATE PROTO BUNDLE") })
    expandProtoBundle(roots, descriptors)
  }

  internal fun expandProtoBundle(roots: List<String>, descriptorSet: ByteArray): List<String> {
    val fieldRefs = mutableMapOf<String, List<String>>()
    val mapEntries = mutableSetOf<String>()
    fun indexMessage(prefix: String, message: DescriptorProto) {
      val name = if (prefix.isEmpty()) message.name else "$prefix.${message.name}"
      if (message.options.mapEntry) mapEntries += name
      fieldRefs[name] =
        message.fieldList.mapNotNull { field ->
          field.typeName.takeIf { it.isNotEmpty() }?.trimStart('.')
        }
      message.nestedTypeList.forEach { indexMessage(name, it) }
    }
    for (file in FileDescriptorSet.parseFrom(descriptorSet).fileList) {
      file.messageTypeList.forEach { indexMessage(file.`package`, it) }
    }
    val visited = mutableSetOf<String>()
    val queue = ArrayDeque(roots)
    while (queue.isNotEmpty()) {
      val type = queue.removeFirst()
      if (!visited.add(type)) continue
      fieldRefs[type].orEmpty().forEach { ref -> if (ref !in visited) queue.addLast(ref) }
    }
    return (visited - mapEntries).sorted()
  }

  private fun bundleTypesIn(statement: String): List<String> =
    statement
      .substringAfter("(")
      .substringBeforeLast(")")
      .split(",")
      .map { it.trim().trim('`') }
      .filter { it.isNotEmpty() }

  /** Tables the schema creates. */
  val tables: List<String> by lazy {
    statements.mapNotNull { Regex("^CREATE TABLE (\\w+)").find(it)?.groupValues?.get(1) }
  }

  /**
   * Creates the schema in an empty database, or updates an existing database with any new bundled
   * proto types, updated proto descriptors, and newly added tables, columns, and indexes. Changes
   * to existing columns or indexes aren't applied.
   */
  fun apply(admin: DatabaseAdminClient, settings: SpannerSettings) {
    val existing = admin.getDatabaseDdlResponse(settings.instanceId, settings.databaseId)
    val database =
      admin.newDatabaseBuilder(settings.database).setProtoDescriptors(descriptors).build()
    if (existing.statementsList.none { it.startsWith("CREATE TABLE Surveys") }) {
      admin.updateDatabaseDdl(database, statements, null).get()
      return
    }
    val upgrade =
      upgradeStatements(existing.statementsList, existing.protoDescriptors.toByteArray())
    if (upgrade.isEmpty()) return
    if (settings.emulatorHost != null && upgrade.any { it.startsWith("ALTER PROTO BUNDLE") }) {
      // The emulator breaks existing generated columns when the proto bundle changes. Its data is
      // in memory and disposable, so recreate the database; the store then loads the seed.
      logger.warn(
        "Spanner emulator: the proto bundle changed; recreating database {} with the current " +
          "schema (its data is reset).",
        settings.databaseId,
      )
      admin.dropDatabase(settings.instanceId, settings.databaseId)
      admin.createDatabase(settings.instanceId, settings.databaseId, emptyList()).get()
      admin.updateDatabaseDdl(database, statements, null).get()
      return
    }
    admin.updateDatabaseDdl(database, upgrade, null).get()
  }

  private fun upgradeStatements(
    existingStatements: List<String>,
    existingDescriptors: ByteArray,
  ): List<String> = buildList {
    val existingBundle =
      existingStatements.firstOrNull { it.startsWith("CREATE PROTO BUNDLE") }?.let(::bundleTypesIn)
        ?: emptyList()
    val addedTypes = protoBundleTypes - existingBundle.toSet()
    val existingTypeDescriptors = bundleTypes(existingDescriptors)
    val wantedTypeDescriptors = bundleTypes(descriptors)
    val changedTypes = existingBundle.filter {
      it in wantedTypeDescriptors && existingTypeDescriptors[it] != wantedTypeDescriptors[it]
    }
    if (addedTypes.isNotEmpty() || changedTypes.isNotEmpty()) {
      add(
        buildString {
          append("ALTER PROTO BUNDLE")
          if (addedTypes.isNotEmpty()) {
            append(" INSERT (${addedTypes.joinToString { "`$it`" }})")
          }
          if (changedTypes.isNotEmpty()) {
            append(" UPDATE (${changedTypes.joinToString { "`$it`" }})")
          }
        }
      )
    }
    val existingNames = existingStatements.mapNotNull(::objectName).toSet()
    val existingColumns =
      existingStatements
        .filter { it.startsWith("CREATE TABLE") }
        .associate {
          objectName(it) to columnDefinitions(it).keys
        }
    for (statement in statements) {
      val name = objectName(statement) ?: continue
      if (name !in existingNames) {
        add(statement)
      } else if (statement.startsWith("CREATE TABLE")) {
        val present = existingColumns[name].orEmpty()
        for ((column, definition) in columnDefinitions(statement)) {
          if (column !in present) add("ALTER TABLE $name ADD COLUMN $definition")
        }
      }
    }
  }

  /** Column name → definition of a `CREATE TABLE` statement, one column per line. */
  private fun columnDefinitions(statement: String): Map<String, String> =
    statement
      .substringAfter("(")
      .substringBeforeLast(") PRIMARY KEY")
      .lines()
      .map { it.trim().removeSuffix(",").trim() }
      .filter { it.isNotEmpty() && !it.startsWith("CONSTRAINT") }
      .associateBy { it.substringBefore(" ") }

  private fun objectName(statement: String): String? =
    Regex("^CREATE (?:(?:UNIQUE )?(?:NULL_FILTERED )?(?:SEARCH )?INDEX|TABLE) (\\w+)")
      .find(statement)
      ?.groupValues
      ?.get(1)

  /**
   * The descriptors of the bundled types in a descriptor set. Spanner returns only the files the
   * bundle needs, so sets are compared by type rather than byte for byte.
   */
  private fun bundleTypes(descriptorSet: ByteArray): Map<String, Message> {
    if (descriptorSet.isEmpty()) return emptyMap()
    val types = mutableMapOf<String, Message>()
    fun addMessage(prefix: String, message: DescriptorProto) {
      val name = "$prefix.${message.name}"
      types[name] = message
      message.nestedTypeList.forEach { addMessage(name, it) }
      message.enumTypeList.forEach { types["$name.${it.name}"] = it }
    }
    for (file in FileDescriptorSet.parseFrom(descriptorSet).fileList) {
      file.messageTypeList.forEach { addMessage(file.`package`, it) }
      file.enumTypeList.forEach { types["${file.`package`}.${it.name}"] = it }
    }
    return protoBundleTypes.mapNotNull { type -> types[type]?.let { type to it } }.toMap()
  }

  private fun resource(name: String): ByteArray =
    checkNotNull(SpannerSchema::class.java.getResourceAsStream(name)) {
        "Missing classpath resource $name"
      }
      .use { it.readBytes() }
}

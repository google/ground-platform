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
package org.openforis.collectone.core.forms.serialization.xforms

import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.EventType
import org.openforis.collectone.proto.forms.PreloadType

/**
 * Rules the XForms parsers share: node paths, XForms type and event names, and boolean attributes
 * and expressions.
 */
internal object XFormsParseRules {
  internal val WHITESPACE_REGEX = Regex("\\s+")

  /**
   * [path] relative to the primary instance root `/<rootName>`: drops a leading `current()/` or
   * `./` and the root itself, so `/data/plot/tree`, `./plot/tree`, and `plot/tree` all become
   * `plot/tree` (the root alone becomes `""`).
   */
  internal fun stripRootPrefix(path: String, rootName: String): String {
    var trimmed = path.trim()
    if (trimmed.startsWith("current()/")) {
      trimmed = trimmed.removePrefix("current()/")
    }
    if (trimmed.startsWith("./")) {
      trimmed = trimmed.removePrefix("./")
    }
    val prefix = "/$rootName/"
    return when {
      trimmed.startsWith(prefix) -> trimmed.removePrefix(prefix)
      trimmed == "/$rootName" -> ""
      else -> trimmed.removePrefix("/")
    }
  }

  internal fun resolveNodeFullPath(
    rawRef: String,
    rootName: String,
    enclosingPath: String,
  ): String {
    var cleaned = rawRef.trim()
    if (cleaned.isEmpty()) return ""
    if (cleaned.startsWith("current()/")) {
      cleaned = cleaned.removePrefix("current()/")
    }
    if (cleaned.startsWith("./")) {
      cleaned = cleaned.removePrefix("./")
    }
    if (cleaned == "." || cleaned == "current()") {
      return enclosingPath
    }
    val rootPrefix = "/$rootName/"
    return when {
      cleaned.startsWith(rootPrefix) -> cleaned.removePrefix(rootPrefix)
      cleaned == "/$rootName" -> ""
      cleaned.startsWith("/") -> cleaned.removePrefix("/")
      enclosingPath.isNotEmpty() && !cleaned.startsWith("$enclosingPath/") ->
        "$enclosingPath/$cleaned"
      else -> cleaned
    }
  }

  internal fun relativizePath(fullPath: String, enclosingPath: String): String =
    if (enclosingPath.isNotEmpty()) fullPath.removePrefix("$enclosingPath/") else fullPath

  /**
   * Maps a bind `type` (ODK XForms spec "Data Types"; an optional `xsd:` or other prefix is
   * ignored) to its [DataType]. Aliases seen in real forms (`integer`, `decimal`, `barcode`,
   * `dateTime`) are accepted; unknown types become [DataType.DATA_TYPE_UNSPECIFIED].
   */
  internal fun mapXFormsTypeToDataType(typeStr: String): DataType {
    val clean = typeStr.substringAfter(':').lowercase()
    return when (clean) {
      "string",
      "text",
      "barcode" -> DataType.DATA_TYPE_STRING
      "int",
      "integer" -> DataType.DATA_TYPE_INT32
      "long" -> DataType.DATA_TYPE_INT64
      "decimal",
      "double",
      "float" -> DataType.DATA_TYPE_DOUBLE
      "boolean",
      "bool" -> DataType.DATA_TYPE_BOOLEAN
      "date" -> DataType.DATA_TYPE_DATE
      "time" -> DataType.DATA_TYPE_TIME
      "datetime",
      "timestamp" -> DataType.DATA_TYPE_DATETIME
      "geopoint" -> DataType.DATA_TYPE_GEOPOINT
      "geotrace" -> DataType.DATA_TYPE_GEOTRACE
      "geoshape" -> DataType.DATA_TYPE_GEOSHAPE
      "binary" -> DataType.DATA_TYPE_BINARY
      "select1" -> DataType.DATA_TYPE_SELECT_ONE
      "select",
      "rank" -> DataType.DATA_TYPE_SELECT_MULTIPLE
      else -> DataType.DATA_TYPE_UNSPECIFIED
    }
  }

  internal fun mapPreloadType(preloadStr: String): PreloadType =
    when (preloadStr.lowercase()) {
      "timestamp" -> PreloadType.PRELOAD_TYPE_TIMESTAMP
      "date" -> PreloadType.PRELOAD_TYPE_DATE
      "time" -> PreloadType.PRELOAD_TYPE_TIME
      "uid" -> PreloadType.PRELOAD_TYPE_UID
      "property" -> PreloadType.PRELOAD_TYPE_PROPERTY
      "context" -> PreloadType.PRELOAD_TYPE_CONTEXT
      else -> PreloadType.PRELOAD_TYPE_UNSPECIFIED
    }

  internal fun mapEventType(eventStr: String): EventType? =
    when (eventStr) {
      "odk-instance-first-load" -> EventType.EVENT_TYPE_INSTANCE_FIRST_LOAD
      "odk-instance-load" -> EventType.EVENT_TYPE_INSTANCE_LOAD
      "xforms-value-changed" -> EventType.EVENT_TYPE_VALUE_CHANGED
      "odk-new-repeat" -> EventType.EVENT_TYPE_REPEAT_INSERT
      else -> null
    }

  internal fun parseBoolAttr(value: String?): Boolean =
    when (value?.trim()?.lowercase()) {
      "true",
      "true()",
      "1",
      "yes" -> true
      else -> false
    }

  internal fun parseBoolExpr(expr: String?): Boolean =
    when (expr?.trim()?.lowercase()) {
      "true()",
      "true",
      "1" -> true
      else -> false
    }

  internal fun isStaticFalseExpr(expr: String?): Boolean =
    when (expr?.trim()?.lowercase()) {
      "false()",
      "false",
      "0" -> true
      else -> false
    }
}

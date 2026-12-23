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

import org.openforis.collectone.core.forms.model.NodePath
import org.openforis.collectone.proto.forms.FormDef

/**
 * Paths into a record: root names and aliases, schema paths, canonical paths of relative
 * references, and path segments.
 */
internal object RecordPaths {
  /**
   * Determines the canonical root element name for a [FormDef] (e.g., `"household"` or `"data"`).
   */
  fun resolveRootName(formDef: FormDef): String =
    formDef.model?.primary_instance?.record_schema?.name?.takeIf { it.isNotEmpty() }
      ?: formDef.form_id.takeIf { it.isNotEmpty() }
      ?: "data"

  /** Returns all accepted root element aliases for a [FormDef]. */
  fun resolveRootAliases(formDef: FormDef): Set<String> {
    val rootName = resolveRootName(formDef)
    return setOfNotNull(
      rootName,
      "data",
      formDef.form_id.takeIf { it.isNotEmpty() },
      formDef.model?.primary_instance?.record_schema?.name?.takeIf { it.isNotEmpty() },
    )
  }

  /**
   * Normalizes a raw binding or control path into a schema-relative path without leading `/` or
   * root element prefix, and with predicates (`[1]`) stripped.
   *
   * Example: `"/household/age"` -> `"age"`; `"orx:meta/instanceID"` -> `"meta/instanceID"`.
   */
  fun normalizeSchemaPath(rawPath: String, rootAliases: Set<String>): String {
    val trimmed = rawPath.trim()
    if (trimmed.isEmpty() || trimmed == "/" || trimmed == ".") return ""
    val rawSegments = NodePath(trimmed).withoutPredicates().segments.filter { it != "." }
    if (rawSegments.isEmpty()) return ""
    val withoutRoot =
      if (rawSegments.first() in rootAliases) {
        rawSegments.drop(1)
      } else {
        rawSegments
      }
    return withoutRoot.map { seg -> if (seg == "orx:meta") "meta" else seg }.joinToString("/")
  }

  /**
   * Returns the parent of [canonicalPath], falling back to [rootCanonical] when [canonicalPath] is
   * already at the root element or has no enclosing parent.
   */
  fun parentCanonicalPath(canonicalPath: NodePath, rootCanonical: NodePath): NodePath =
    canonicalPath.parent?.takeUnless { it == NodePath.ROOT } ?: rootCanonical

  /**
   * Resolves [rawPath] against [contextCanonicalPath] to produce a canonical path rooted at
   * `/$rootName/...`.
   */
  fun resolveCanonicalPath(
    rawPath: String,
    rootName: String,
    rootAliases: Set<String>,
    contextCanonicalPath: String = "/$rootName",
  ): String {
    val trimmed = rawPath.trim()
    if (trimmed.isEmpty() || trimmed == ".") return contextCanonicalPath
    if (trimmed == "/") return "/$rootName"

    val contextSegments = parseSegments(NodePath(contextCanonicalPath).toRelative().value)
    val rawParts = NodePath(trimmed).segments
    val (resolvedSegments, tailParts) =
      initialResolutionState(trimmed, rawParts, rootName, rootAliases, contextSegments)

    for (part in tailParts) {
      applyRelativePart(resolvedSegments, part)
    }

    return "/" + resolvedSegments.joinToString("/")
  }

  private fun initialResolutionState(
    trimmed: String,
    rawParts: List<String>,
    rootName: String,
    rootAliases: Set<String>,
    contextSegments: List<String>,
  ): Pair<MutableList<String>, List<String>> {
    val firstName = segmentName(rawParts.firstOrNull() ?: rootName)
    return when {
      trimmed.startsWith('/') -> {
        val tail = if (firstName in rootAliases) rawParts.drop(1) else rawParts
        mutableListOf(rootName) to tail
      }
      firstName in rootAliases && rawParts.size > 1 -> mutableListOf(rootName) to rawParts.drop(1)
      isTopLevelSchemaPath(rawParts, firstName, contextSegments) ->
        mutableListOf(rootName) to rawParts
      else -> {
        val base = contextSegments.toMutableList()
        if (base.isEmpty()) base.add(rootName)
        base to rawParts
      }
    }
  }

  private fun isTopLevelSchemaPath(
    rawParts: List<String>,
    firstName: String,
    contextSegments: List<String>,
  ): Boolean =
    !rawParts.first().startsWith(".") &&
      contextSegments.size > 1 &&
      firstName == contextSegments.getOrNull(1)

  private fun applyRelativePart(stack: MutableList<String>, part: String) {
    when (part) {
      "." -> {}
      ".." -> {
        if (stack.size > 1) {
          stack.removeAt(stack.lastIndex)
        }
      }
      else -> stack.add(segmentName(part))
    }
  }

  /** The node names of [path]'s segments, without predicates and with `orx:meta` as `meta`. */
  fun parseSegments(path: String): List<String> = NodePath(path).segments.map(::segmentName)

  private fun segmentName(segment: String): String {
    val bracketStart = segment.indexOf('[')
    val name = if (bracketStart > 0) segment.substring(0, bracketStart) else segment
    return if (name == "orx:meta") "meta" else name
  }
}

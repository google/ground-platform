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
  /** A single step in a canonical or relative instance path (e.g., `person[2]` or `age`). */
  data class PathSegment(
    val name: String,
    /** 1-based repeat index if explicitly specified (`[1]`), or `null` otherwise. */
    val repeatIndex: Int? = null,
  ) {
    fun format(includeDefaultRepeatIndex: Boolean = true): String =
      when {
        repeatIndex != null && (repeatIndex > 1 || includeDefaultRepeatIndex) ->
          "$name[$repeatIndex]"
        else -> name
      }
  }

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
   * root element prefix, and with repeat index predicates (`[1]`) stripped.
   *
   * Example: `"/household/person[2]/age"` -> `"person/age"`; `"orx:meta/instanceID"` ->
   * `"meta/instanceID"`.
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
   *
   * Preserves repeat indices inherited from [contextCanonicalPath] when [rawPath] references a
   * descendant or sibling within the same repeat instance.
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
      applyRelativePart(resolvedSegments, part, contextSegments)
    }

    return "/" + resolvedSegments.joinToString("/") { it.format() }
  }

  private fun initialResolutionState(
    trimmed: String,
    rawParts: List<String>,
    rootName: String,
    rootAliases: Set<String>,
    contextSegments: List<PathSegment>,
  ): Pair<MutableList<PathSegment>, List<String>> {
    val firstName = stripPredicate(rawParts.firstOrNull() ?: rootName)
    return when {
      trimmed.startsWith('/') -> {
        val tail = if (firstName in rootAliases) rawParts.drop(1) else rawParts
        mutableListOf(PathSegment(rootName)) to tail
      }
      firstName in rootAliases && rawParts.size > 1 ->
        mutableListOf(PathSegment(rootName)) to rawParts.drop(1)
      isTopLevelSchemaPath(rawParts, firstName, contextSegments) ->
        mutableListOf(PathSegment(rootName)) to rawParts
      else -> {
        val base = contextSegments.toMutableList()
        if (base.isEmpty()) base.add(PathSegment(rootName))
        base to rawParts
      }
    }
  }

  private fun isTopLevelSchemaPath(
    rawParts: List<String>,
    firstName: String,
    contextSegments: List<PathSegment>,
  ): Boolean =
    !rawParts.first().startsWith(".") &&
      contextSegments.size > 1 &&
      firstName == contextSegments.getOrNull(1)?.name

  private fun applyRelativePart(
    stack: MutableList<PathSegment>,
    part: String,
    contextSegments: List<PathSegment>,
  ) {
    when (part) {
      "." -> {}
      ".." -> {
        if (stack.size > 1) {
          stack.removeAt(stack.lastIndex)
        }
      }
      else -> {
        val parsed = parseSingleSegment(if (part == "orx:meta") "meta" else part)
        val inheritedIndex =
          if (canInheritRepeatIndex(parsed, stack, contextSegments)) {
            contextSegments[stack.size].repeatIndex
          } else {
            parsed.repeatIndex
          }
        stack.add(PathSegment(parsed.name, inheritedIndex))
      }
    }
  }

  private fun canInheritRepeatIndex(
    parsed: PathSegment,
    stack: List<PathSegment>,
    contextSegments: List<PathSegment>,
  ): Boolean {
    val depthIndex = stack.size
    val matchesStep =
      depthIndex < contextSegments.size && contextSegments[depthIndex].name == parsed.name
    return parsed.repeatIndex == null &&
      matchesStep &&
      prefixMatches(stack, contextSegments, depthIndex)
  }

  private fun prefixMatches(a: List<PathSegment>, b: List<PathSegment>, length: Int): Boolean {
    for (i in 1 until length) {
      if (a[i].name != b[i].name) return false
      val idxA = a[i].repeatIndex ?: 1
      val idxB = b[i].repeatIndex ?: 1
      if (idxA != idxB) return false
    }
    return true
  }

  fun parseSegments(path: String): List<PathSegment> =
    NodePath(path).segments.map { parseSingleSegment(it) }

  fun parseSingleSegment(segment: String): PathSegment {
    val bracketStart = segment.indexOf('[')
    val bracketEnd = segment.indexOf(']')
    if (bracketStart > 0 && bracketEnd > bracketStart) {
      val rawName = segment.substring(0, bracketStart)
      val name = if (rawName == "orx:meta") "meta" else rawName
      val idx = segment.substring(bracketStart + 1, bracketEnd).trim().toIntOrNull()
      return PathSegment(name, idx)
    }
    val name = if (segment == "orx:meta") "meta" else segment
    return PathSegment(name, null)
  }

  private fun stripPredicate(segment: String): String {
    val idx = segment.indexOf('[')
    return if (idx > 0) segment.substring(0, idx) else segment
  }
}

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
package org.openforis.collectone.app.domain.importer.formdef

import org.openforis.collectone.app.domain.importer.ImportXPath.stripOuterParens
import org.openforis.collectone.app.domain.model.editor.EditorForm

// Field paths of a Form being imported: joining references to their enclosing group and resolving
// the references of expressions to questions.

internal fun FormDefImporter.join(enclosing: String, ref: String): String {
  if (ref.trim().startsWith("/")) return rootRelative(ref)
  val clean = ref.trim()
  return when {
    clean.isEmpty() -> enclosing
    enclosing.isEmpty() || clean.startsWith("$enclosing/") -> clean
    else -> "$enclosing/$clean"
  }
}

/**
 * [path] relative to the primary instance root, so `/data/plot/tree` and `plot/tree` both become
 * `plot/tree`. Forms saved by earlier editor versions wrote the paths of questions in sections
 * absolutely, and XForms allows either form.
 */
internal fun FormDefImporter.rootRelative(path: String): String {
  val trimmed = path.trim()
  if (!trimmed.startsWith("/")) return trimmed
  val withoutSlash = trimmed.removePrefix("/")
  val root =
    listOf(rootName, EditorForm.INSTANCE_ROOT).firstOrNull {
      withoutSlash == it || withoutSlash.startsWith("$it/")
    }
  return if (root == null) withoutSlash else withoutSlash.removePrefix(root).removePrefix("/")
}

internal fun FormDefImporter.resolvePath(rawRef: String, contextPath: String): String? {
  val stripped = stripOuterParens(rawRef)
  if (stripped.isEmpty() || stripped.startsWith("'") || stripped.startsWith("\"")) return null
  if (stripped.startsWith("\${") && stripped.endsWith("}")) {
    return resolveByShortName(stripped.substring(2, stripped.length - 1).trim(), contextPath)
  }
  val ref = normalizeCurrentPrefix(stripped)
  val resolved = resolveNormalizedPath(ref, contextPath)
  return if (keyByPath.containsKey(resolved)) resolved
  else resolveByShortName(resolved, contextPath)
}

private fun normalizeCurrentPrefix(ref: String): String =
  when {
    ref.startsWith("current()/") -> ref.removePrefix("current()/")
    ref == "current()" -> "."
    else -> ref
  }

private fun FormDefImporter.resolveNormalizedPath(ref: String, contextPath: String): String =
  when {
    ref.startsWith("/") -> stripKnownRootPrefix(ref.removePrefix("/"))
    hasUnmatchedRootPrefix(ref, contextPath, "$rootName/") -> ref.removePrefix("$rootName/")
    hasUnmatchedRootPrefix(ref, contextPath, "data/") -> ref.removePrefix("data/")
    else -> resolveRelativeSegments(ref, contextPath)
  }

private fun FormDefImporter.stripKnownRootPrefix(trimmed: String): String =
  when {
    trimmed.startsWith("$rootName/") -> trimmed.removePrefix("$rootName/")
    trimmed.startsWith("data/") -> trimmed.removePrefix("data/")
    else -> trimmed
  }

private fun FormDefImporter.hasUnmatchedRootPrefix(
  ref: String,
  contextPath: String,
  prefix: String,
): Boolean = ref.startsWith(prefix) && !keyByPath.containsKey(join(contextPath, ref))

private fun resolveRelativeSegments(ref: String, contextPath: String): String {
  val baseSegments = contextPath.split('/').filter { it.isNotEmpty() }.toMutableList()
  val relSegments = ref.split('/').filter { it.isNotEmpty() }
  // In XForms `<bind nodeset="foo" relevant="../bar"/>`, `..` steps to the parent of `foo`.
  if (relSegments.firstOrNull() in setOf("..", ".") && baseSegments.isNotEmpty()) {
    baseSegments.removeAt(baseSegments.lastIndex)
  }
  for (seg in relSegments) {
    when (seg) {
      "." -> Unit
      ".." -> if (baseSegments.isNotEmpty()) baseSegments.removeAt(baseSegments.lastIndex)
      else -> baseSegments.add(seg)
    }
  }
  return baseSegments.joinToString("/")
}

internal fun FormDefImporter.resolveByShortName(name: String, contextPath: String): String? {
  if (keyByPath.containsKey(name)) return name
  val parent = contextPath.substringBeforeLast('/', "")
  if (parent.isNotEmpty()) {
    val sibling = "$parent/$name"
    if (keyByPath.containsKey(sibling)) return sibling
  }
  val suffixMatches = keyByPath.keys.filter { it.endsWith("/$name") }
  return suffixMatches.singleOrNull()
}

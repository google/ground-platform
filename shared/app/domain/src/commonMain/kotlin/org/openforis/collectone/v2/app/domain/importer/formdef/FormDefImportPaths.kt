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
package org.openforis.collectone.v2.app.domain.importer.formdef

import org.openforis.collectone.v2.app.domain.importer.ImportXPath.stripOuterParens
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm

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
  var ref = stripOuterParens(rawRef)
  if (ref.isEmpty()) return null
  if (ref.startsWith("'") || ref.startsWith("\"")) return null
  if (ref.startsWith("\${") && ref.endsWith("}")) {
    val varName = ref.substring(2, ref.length - 1).trim()
    return resolveByShortName(varName, contextPath)
  }
  if (ref.startsWith("current()/")) {
    ref = ref.removePrefix("current()/")
  } else if (ref == "current()") {
    ref = "."
  }
  val resolved =
    if (ref.startsWith("/")) {
      val trimmed = ref.removePrefix("/")
      when {
        trimmed.startsWith("$rootName/") -> trimmed.removePrefix("$rootName/")
        trimmed.startsWith("data/") -> trimmed.removePrefix("data/")
        else -> trimmed
      }
    } else if (ref.startsWith("$rootName/") && !keyByPath.containsKey(join(contextPath, ref))) {
      ref.removePrefix("$rootName/")
    } else if (ref.startsWith("data/") && !keyByPath.containsKey(join(contextPath, ref))) {
      ref.removePrefix("data/")
    } else {
      val baseSegments = contextPath.split('/').filter { it.isNotEmpty() }.toMutableList()
      val relSegments = ref.split('/').filter { it.isNotEmpty() }
      // In XForms `<bind nodeset="foo" relevant="../bar"/>`, `..` steps to the parent of `foo`.
      if (relSegments.firstOrNull() == ".." || relSegments.firstOrNull() == ".") {
        if (baseSegments.isNotEmpty()) baseSegments.removeAt(baseSegments.lastIndex)
      }
      for (seg in relSegments) {
        when (seg) {
          "." -> Unit
          ".." -> if (baseSegments.isNotEmpty()) baseSegments.removeAt(baseSegments.lastIndex)
          else -> baseSegments.add(seg)
        }
      }
      baseSegments.joinToString("/")
    }
  if (keyByPath.containsKey(resolved)) return resolved
  return resolveByShortName(resolved, contextPath)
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

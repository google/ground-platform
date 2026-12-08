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

import kotlin.jvm.JvmInline

/**
 * Strongly typed path to a node in a form schema or record instance tree (for example
 * `"/household/person[2]/age"` for a canonical instance path, or `"person/age"` for a
 * schema-relative path).
 *
 * The primary constructor accepts any string (including [EMPTY] for root-relative contexts) so
 * wrapping raw proto fields or empty sentinels never throws unexpectedly. Use [parseOrNull] when
 * rejecting blank inputs.
 */
@JvmInline
public value class NodePath(public val value: String) : Comparable<NodePath> {
  /** True when [value] is empty. */
  public val isEmpty: Boolean
    get() = value.isEmpty()

  /** True when [value] is empty or contains only whitespace. */
  public val isBlank: Boolean
    get() = value.isBlank()

  /** True when this path starts with `'/'`. */
  public val isAbsolute: Boolean
    get() = value.startsWith('/')

  /** True when this path does not start with `'/'`. */
  public val isRelative: Boolean
    get() = !isAbsolute

  /** Non-empty `'/'`-separated path segments (preserving any repeat predicates such as `[2]`). */
  public val segments: List<String>
    get() = value.split('/').filter { it.isNotEmpty() }

  /** Number of non-empty segments in this path (`0` for [EMPTY] and [ROOT]). */
  public val depth: Int
    get() = segments.size

  /**
   * The last non-empty segment of this path (for example `"age"` for `"/data/person[1]/age"` or
   * `"person[1]"` for `"/data/person[1]"`), or `""` when [segments] is empty.
   */
  public val leafName: String
    get() = segments.lastOrNull().orEmpty()

  /**
   * The parent path of this node, or `null` when this path has no parent ([EMPTY], [ROOT], or a
   * single-segment relative path like `"age"`).
   *
   * For a single-segment absolute path such as `"/data"`, the parent is [ROOT] (`"/"`).
   */
  public val parent: NodePath?
    get() {
      val segs = segments
      if (segs.isEmpty()) return null
      val parentSegs = segs.dropLast(1)
      return when {
        parentSegs.isEmpty() -> if (isAbsolute) ROOT else null
        isAbsolute -> NodePath("/" + parentSegs.joinToString("/"))
        else -> NodePath(parentSegs.joinToString("/"))
      }
    }

  /**
   * Returns a child path formed by appending [segment] to this path without introducing duplicate
   * slashes. Leading/trailing whitespace and slashes on [segment] are trimmed; a blank [segment]
   * returns this path unchanged.
   */
  public fun child(segment: String): NodePath {
    val clean = segment.trim().trim('/')
    if (clean.isEmpty()) return this
    return when {
      value.isEmpty() -> NodePath(clean)
      value == "/" -> NodePath("/$clean")
      else -> NodePath("${value.trimEnd('/')}/$clean")
    }
  }

  /**
   * Appends a 1-based repeat index predicate (for example `NodePath("/data/person").indexed(2)` →
   * `NodePath("/data/person[2]")`) to the final segment of this path.
   */
  public fun indexed(index: Int): NodePath {
    require(index >= 1) { "Repeat index must be >= 1, was $index" }
    val trimmed = value.trimEnd('/')
    require(trimmed.isNotEmpty()) { "Cannot index an empty or root path: '$value'" }
    return NodePath("$trimmed[$index]")
  }

  /**
   * Returns a normalized copy of this path: trims surrounding whitespace, collapses repeated `'/'`,
   * removes trailing `'/'` (except for [ROOT]), drops `'.'` segments, and resolves `'..'` segments
   * (clamping above root for absolute paths and preserving leading `'..'` for relative paths).
   */
  public fun normalized(): NodePath {
    val trimmed = value.trim()
    if (trimmed.isEmpty()) return EMPTY
    val absolute = trimmed.startsWith('/')
    val stack = mutableListOf<String>()
    for (part in trimmed.split('/')) {
      when {
        part.isEmpty() || part == "." -> Unit
        part == ".." -> {
          if (stack.isNotEmpty() && stack.last() != "..") {
            stack.removeAt(stack.lastIndex)
          } else if (!absolute) {
            stack.add("..")
          }
        }
        else -> stack.add(part)
      }
    }
    return when {
      absolute && stack.isEmpty() -> ROOT
      absolute -> NodePath("/" + stack.joinToString("/"))
      else -> NodePath(stack.joinToString("/"))
    }
  }

  /**
   * Returns a copy of this path with `[...]` repeat predicates stripped from every segment,
   * preserving whether the path is absolute or relative.
   */
  public fun withoutPredicates(): NodePath {
    val segs = segments
    if (segs.isEmpty()) return if (isAbsolute) ROOT else EMPTY
    val stripped = segs.map { seg ->
      val bracketIdx = seg.indexOf('[')
      if (bracketIdx > 0) seg.substring(0, bracketIdx) else seg
    }
    return fromSegments(stripped, absolute = isAbsolute)
  }

  /** Returns a relative [NodePath] with any leading `'/'` characters removed. */
  public fun toRelative(): NodePath = if (isAbsolute) NodePath(value.trimStart('/')) else this

  /** Returns an absolute [NodePath] starting with `'/'`. */
  public fun toAbsolute(): NodePath =
    when {
      isAbsolute -> this
      isEmpty -> ROOT
      else -> NodePath("/$value")
    }

  /**
   * Returns `true` if this path has the same absolute/relative rootness as [prefix] and begins with
   * all of [prefix]'s segments on segment boundaries.
   */
  public fun startsWith(prefix: NodePath): Boolean {
    if (isAbsolute != prefix.isAbsolute) return false
    val mySegs = segments
    val prefixSegs = prefix.segments
    return mySegs.size >= prefixSegs.size && mySegs.subList(0, prefixSegs.size) == prefixSegs
  }

  override fun compareTo(other: NodePath): Int = value.compareTo(other.value)

  override fun toString(): String = value

  public companion object {
    /** An empty relative path (`""`). */
    public val EMPTY: NodePath = NodePath("")

    /** The root absolute path (`"/"`). */
    public val ROOT: NodePath = NodePath("/")

    /**
     * Parses [raw] into a [NodePath] after trimming surrounding whitespace, or returns `null` when
     * [raw] is `null` or blank.
     */
    public fun parseOrNull(raw: String?): NodePath? =
      raw?.trim()?.takeIf { it.isNotEmpty() }?.let(::NodePath)

    /** Builds a [NodePath] from non-empty [segments], optionally rooted with `'/'`. */
    public fun fromSegments(segments: Iterable<String>, absolute: Boolean = true): NodePath {
      val clean = segments.map { it.trim().trim('/') }.filter { it.isNotEmpty() }
      return when {
        clean.isEmpty() -> if (absolute) ROOT else EMPTY
        absolute -> NodePath("/" + clean.joinToString("/"))
        else -> NodePath(clean.joinToString("/"))
      }
    }

    /** Convenience overload of [fromSegments] accepting vararg segments. */
    public fun of(vararg segments: String, absolute: Boolean = true): NodePath =
      fromSegments(segments.asList(), absolute = absolute)
  }
}

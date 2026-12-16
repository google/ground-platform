/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.engine

import org.openforis.collectone.core.forms.model.NodePath
import org.openforis.collectone.core.forms.model.walkComponents
import org.openforis.collectone.core.forms.model.walkComponentsWithContext
import org.openforis.collectone.core.forms.xpath.CompiledXPathExpression
import org.openforis.collectone.core.forms.xpath.InMemorySecondaryInstanceProvider
import org.openforis.collectone.core.forms.xpath.SecondaryInstanceProvider
import org.openforis.collectone.core.forms.xpath.XPathEngine
import org.openforis.collectone.core.forms.xpath.ast.XPathDependency
import org.openforis.collectone.proto.forms.ActionDef
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.EventType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.RepeatDef

/**
 * Pre-compiled representation of a [FormDef] with cached XPath ASTs, indexed schema/view
 * definitions, and a topologically sorted recalculation DAG.
 *
 * The indexes never change after construction, but [compileExpression]'s cache fills lazily and
 * isn't synchronized, so use one instance from one thread at a time (a [FormSession] compiles its
 * own).
 */
public class CompiledForm internal constructor(public val formDef: FormDef) {

  /** Canonical primary instance root element name (e.g., `"household"` or `"data"`). */
  public val rootName: String = RecordPaths.resolveRootName(formDef)

  /** All accepted root element aliases (`rootName`, `"data"`, `form_id`). */
  public val rootAliases: Set<String> = RecordPaths.resolveRootAliases(formDef)

  /** Default inline secondary dataset provider parsed from `FormDef.model.secondary_instances`. */
  public val inlineSecondaryInstanceProvider: SecondaryInstanceProvider by lazy {
    InMemorySecondaryInstanceProvider.fromFormDef(formDef)
  }

  /** Cache of compiled XPath expressions keyed by source expression string. */
  private val expressionCache = mutableMapOf<String, CompiledXPathExpression>()

  /** Compiles [expr] or returns the cached [CompiledXPathExpression] (`null` if blank). */
  public fun compileExpression(expr: String?): CompiledXPathExpression? {
    val trimmed = expr?.trim() ?: return null
    if (trimmed.isEmpty()) return null
    return expressionCache.getOrPut(trimmed) { XPathEngine.compile(trimmed) }
  }

  /** Number of distinct XPath expressions parsed by this instance so far. */
  internal val parsedExpressionCount: Int
    get() = expressionCache.size

  /** Schema [FieldDefinition]s indexed by normalized relative path (e.g., `"person/age"`). */
  public val schemaByRelativePath: Map<String, FieldDefinition> = buildSchemaIndex()

  /** Pre-compiled [CompiledFieldBinding]s indexed by normalized relative path. */
  public val bindingsByRelativePath: Map<String, CompiledFieldBinding> = buildBindingsIndex()

  /**
   * All [CompiledFieldBinding]s sorted in topological dependency order so upstream calculations and
   * parent group relevancy rules evaluate before downstream dependent fields.
   */
  public val topologicalBindings: List<CompiledFieldBinding> = computeTopologicalOrder()

  /** Repeat definitions discovered in the view hierarchy, paired with their relative path. */
  public val repeatDefsByRelativePath: Map<String, RepeatDef> = buildRepeatIndex()

  /** Actions triggered on `EVENT_VALUE_CHANGED`, keyed by watched source field relative path. */
  public val valueChangedActionsBySourcePath: Map<String, List<ActionDef>> =
    buildValueChangedActionIndex()

  /**
   * Actions triggered on `EVENT_REPEAT_INSERT`, keyed by the target repeat group's relative path.
   */
  public val repeatInsertActionsByRepeatPath: Map<String, List<ActionDef>> =
    buildRepeatInsertActionIndex()

  /**
   * Actions triggered on `EVENT_INSTANCE_FIRST_LOAD` or `EVENT_INSTANCE_LOAD`, collected from model
   * and view definitions.
   */
  public val startupActions: List<ActionDef> = buildStartupActionIndex()

  /** Resolves the [DataType] for a relative path from its binding or schema definition. */
  public fun resolveDataType(relativePath: String): DataType {
    val bindingType = bindingsByRelativePath[relativePath]?.binding?.type
    if (bindingType != null && bindingType != DataType.DATA_TYPE_UNSPECIFIED) {
      return bindingType
    }
    val schemaType = schemaByRelativePath[relativePath]?.type
    if (schemaType != null && schemaType != DataType.DATA_TYPE_UNSPECIFIED) {
      return schemaType
    }
    return DataType.DATA_TYPE_STRING
  }

  private fun buildSchemaIndex(): Map<String, FieldDefinition> {
    val map = linkedMapOf<String, FieldDefinition>()
    fun visit(fields: List<FieldDefinition>, prefix: NodePath) {
      for (f in fields) {
        val path = prefix.child(f.name)
        map[path.value] = f
        if (f.fields.isNotEmpty()) {
          visit(f.fields, path)
        }
      }
    }
    visit(formDef.model?.primary_instance?.record_schema?.fields ?: emptyList(), NodePath.EMPTY)
    return map
  }

  private fun buildBindingsIndex(): Map<String, CompiledFieldBinding> {
    val map = linkedMapOf<String, CompiledFieldBinding>()
    for (b in formDef.model?.bindings ?: emptyList()) {
      val relPath = RecordPaths.normalizeSchemaPath(b.field_path, rootAliases)
      if (relPath.isNotEmpty()) {
        map[relPath] =
          CompiledFieldBinding(
            relativePath = relPath,
            binding = b,
            relevantExpr = compileExpression(b.relevant_expression),
            calculateExpr = compileExpression(b.calculate_expression),
            constraintExpr = compileExpression(b.constraint_expression),
            requiredExpr = compileExpression(b.required_expression),
            readOnlyExpr = compileExpression(b.read_only_expression),
          )
      }
    }
    return map
  }

  private fun computeTopologicalOrder(): List<CompiledFieldBinding> {
    val allBindings = bindingsByRelativePath.values.toList()
    if (allBindings.size <= 1) return allBindings

    val indexByPath = allBindings.withIndex().associate { (i, b) -> b.relativePath to i }
    val adj = Array(allBindings.size) { mutableSetOf<Int>() }
    val inDegree = IntArray(allBindings.size)

    for ((targetIdx, compiled) in allBindings.withIndex()) {
      addBindingDependencies(targetIdx, compiled, indexByPath, adj, inDegree)
    }

    return sortTopologically(allBindings, adj, inDegree)
  }

  private fun addBindingDependencies(
    targetIdx: Int,
    compiled: CompiledFieldBinding,
    indexByPath: Map<String, Int>,
    adj: Array<MutableSet<Int>>,
    inDegree: IntArray,
  ) {
    val targetPath = compiled.relativePath
    // 1. Enclosing parent group/repeat bindings should evaluate before child bindings
    val parentPath = NodePath(targetPath).parent
    if (parentPath != null) {
      val parentIdx = indexByPath[parentPath.value]
      addDependencyEdge(parentIdx, targetIdx, adj, inDegree)
    }

    // 2. Dependencies from calculate_expression and relevant_expression
    val deps = buildSet {
      compiled.calculateExpr?.dependencies?.let { addAll(it) }
      compiled.relevantExpr?.dependencies?.let { addAll(it) }
    }
    for (dep in deps.filterIsInstance<XPathDependency.FieldDependency>()) {
      val resolvedDepPath = resolveDependencyRelativePath(dep.path, dep.isAbsolute, targetPath)
      addDependencyEdge(indexByPath[resolvedDepPath], targetIdx, adj, inDegree)
    }
  }

  private fun addDependencyEdge(
    sourceIdx: Int?,
    targetIdx: Int,
    adj: Array<MutableSet<Int>>,
    inDegree: IntArray,
  ) {
    if (sourceIdx != null && sourceIdx != targetIdx && adj[sourceIdx].add(targetIdx)) {
      inDegree[targetIdx]++
    }
  }

  private fun sortTopologically(
    allBindings: List<CompiledFieldBinding>,
    adj: Array<MutableSet<Int>>,
    inDegree: IntArray,
  ): List<CompiledFieldBinding> {
    // Kahn's algorithm preserving declaration order via queue
    val result = mutableListOf<CompiledFieldBinding>()
    val visited = BooleanArray(allBindings.size)
    val ready = ArrayDeque<Int>()
    for (i in allBindings.indices) {
      if (inDegree[i] == 0) ready.addLast(i)
    }

    while (result.size < allBindings.size) {
      if (ready.isEmpty()) {
        // Kahn's algorithm running dry with bindings left over means the dependency graph has a
        // cycle (e.g. `a = b + 1` and `b = a + 1`). Previously this picked an arbitrary unvisited
        // binding and carried on, which silently produced values that depended on declaration
        // order. Fail the compile instead, matching how ODK Collect/JavaRosa reject cyclic forms.
        val cyclePaths = allBindings.filterIndexed { i, _ -> !visited[i] }.map { it.relativePath }
        throw CyclicDependencyException(cyclePaths.sorted())
      }
      val current = ready.removeFirst()
      if (visited[current]) continue
      visited[current] = true
      result.add(allBindings[current])
      for (next in adj[current]) {
        inDegree[next]--
        if (inDegree[next] <= 0 && !visited[next]) {
          ready.addLast(next)
        }
      }
    }

    return result
  }

  private fun resolveDependencyRelativePath(
    depPath: String,
    isAbsolute: Boolean,
    contextRelativePath: String,
  ): String {
    if (isAbsolute) {
      return RecordPaths.normalizeSchemaPath(depPath, rootAliases)
    }
    // In XPath, relative paths inside a field binding (e.g. "../other" or "sibling") are evaluated
    // with `.` = the target field node itself (so `..` is the parent group/repeat).
    val contextCanonical =
      if (contextRelativePath.isEmpty()) "/$rootName" else "/$rootName/$contextRelativePath"
    val resolvedCanonical =
      RecordPaths.resolveCanonicalPath(
        rawPath = depPath,
        rootName = rootName,
        rootAliases = rootAliases,
        contextCanonicalPath = contextCanonical,
      )
    return RecordPaths.normalizeSchemaPath(resolvedCanonical, rootAliases)
  }

  private fun buildRepeatIndex(): Map<String, RepeatDef> = buildMap {
    formDef.walkComponentsWithContext(
      initialContext = "",
      onGroup = { g, parentPath -> resolveComponentRelativePath(g.field_ref, parentPath) },
      onRepeat = { r, parentPath ->
        resolveComponentRelativePath(r.field_ref, parentPath).also { rPath ->
          if (rPath.isNotEmpty()) put(rPath, r)
        }
      },
    )
  }

  private fun buildValueChangedActionIndex(): Map<String, List<ActionDef>> {
    val map = linkedMapOf<String, MutableList<ActionDef>>()
    formDef.walkComponentsWithContext(
      initialContext = "",
      onControl = { c, parentPath ->
        val cPath = resolveComponentRelativePath(c.field_ref, parentPath)
        if (cPath.isNotEmpty()) {
          for (action in c.actions) {
            if (EventType.EVENT_TYPE_VALUE_CHANGED in action.events) {
              map.getOrPut(cPath) { mutableListOf() }.add(action)
            }
          }
        }
      },
      onGroup = { g, parentPath -> resolveComponentRelativePath(g.field_ref, parentPath) },
      onRepeat = { r, parentPath -> resolveComponentRelativePath(r.field_ref, parentPath) },
    )
    return map
  }

  private fun buildRepeatInsertActionIndex(): Map<String, List<ActionDef>> {
    val map = linkedMapOf<String, MutableList<ActionDef>>()
    collectModelRepeatInsertActions(map)
    collectViewRepeatInsertActions(map)
    return map
  }

  private fun collectModelRepeatInsertActions(map: MutableMap<String, MutableList<ActionDef>>) {
    for (action in formDef.model?.actions ?: emptyList()) {
      if (EventType.EVENT_TYPE_REPEAT_INSERT in action.events) {
        val targetRel = NodePath(RecordPaths.normalizeSchemaPath(action.target_field, rootAliases))
        val matchingRepeat =
          repeatDefsByRelativePath.keys
            .filter { targetRel.startsWith(NodePath(it)) }
            .maxByOrNull { it.length } ?: ""
        map.getOrPut(matchingRepeat) { mutableListOf() }.add(action)
      }
    }
  }

  private fun collectViewRepeatInsertActions(map: MutableMap<String, MutableList<ActionDef>>) {
    formDef.walkComponentsWithContext(
      initialContext = "" to (null as String?),
      onControl = { c, (_, enclosingRepeatPath) ->
        if (enclosingRepeatPath != null) {
          val matching = c.actions.filter { EventType.EVENT_TYPE_REPEAT_INSERT in it.events }
          if (matching.isNotEmpty()) {
            map.getOrPut(enclosingRepeatPath) { mutableListOf() }.addAll(matching)
          }
        }
      },
      onGroup = { g, (parentPath, enclosingRepeatPath) ->
        resolveComponentRelativePath(g.field_ref, parentPath) to enclosingRepeatPath
      },
      onRepeat = { r, (parentPath, _) ->
        val rPath = resolveComponentRelativePath(r.field_ref, parentPath)
        if (rPath.isNotEmpty()) {
          val matching = r.actions.filter { EventType.EVENT_TYPE_REPEAT_INSERT in it.events }
          if (matching.isNotEmpty()) {
            map.getOrPut(rPath) { mutableListOf() }.addAll(matching)
          }
        }
        rPath to rPath
      },
    )
  }

  /**
   * Actions that run when a record opens: those listening for `odk-instance-first-load` or
   * `odk-instance-load` (ODK XForms spec, "Events"), model-level ones first, then the view's in
   * document order.
   */
  private fun buildStartupActionIndex(): List<ActionDef> = buildList {
    addAll((formDef.model?.actions ?: emptyList()).filter(::isStartupAction))
    formDef.walkComponents(
      onControl = { addAll(it.actions.filter(::isStartupAction)) },
      onRepeat = { addAll(it.actions.filter(::isStartupAction)) },
    )
  }

  private fun isStartupAction(action: ActionDef): Boolean =
    EventType.EVENT_TYPE_INSTANCE_FIRST_LOAD in action.events ||
      EventType.EVENT_TYPE_INSTANCE_LOAD in action.events

  /**
   * Resolves a view component's `ref` against its enclosing group's path. Absolute refs (and refs
   * at the top level) are normalized as is; a relative ref that already starts with the parent path
   * is not prefixed twice, since forms write nested refs both ways.
   */
  public fun resolveComponentRelativePath(fieldRef: String, parentRelativePath: String): String {
    val trimmed = fieldRef.trim()
    if (trimmed.isEmpty()) return parentRelativePath
    val normalized = RecordPaths.normalizeSchemaPath(trimmed, rootAliases)
    val isDirectPath =
      trimmed.startsWith('/') ||
        parentRelativePath.isEmpty() ||
        normalized == parentRelativePath ||
        normalized.startsWith("$parentRelativePath/")
    return if (isDirectPath) normalized else "$parentRelativePath/$normalized"
  }
}

/** A [FieldBinding] paired with its pre-compiled XPath expressions. */
public class CompiledFieldBinding(
  public val relativePath: String,
  public val binding: FieldBinding,
  public val relevantExpr: CompiledXPathExpression?,
  public val calculateExpr: CompiledXPathExpression?,
  public val constraintExpr: CompiledXPathExpression?,
  public val requiredExpr: CompiledXPathExpression?,
  public val readOnlyExpr: CompiledXPathExpression? = null,
)

/**
 * Thrown when a form's `calculate` / `relevant` expressions form a circular dependency, so no valid
 * evaluation order exists.
 *
 * @property paths relative paths of the bindings participating in the cycle, sorted for stable
 *   error messages.
 */
public class CyclicDependencyException(public val paths: List<String>) :
  IllegalArgumentException(
    "Circular dependency between form bindings: ${paths.joinToString(", ")}. " +
      "Check the calculate and relevant expressions on these fields."
  )

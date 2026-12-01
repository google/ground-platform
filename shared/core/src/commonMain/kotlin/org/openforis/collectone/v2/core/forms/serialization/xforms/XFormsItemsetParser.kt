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
package org.openforis.collectone.v2.core.forms.serialization.xforms

import openforis.collectone.v1.forms.ItemsetDef
import org.openforis.collectone.v2.core.forms.serialization.xml.XmlElement

/**
 * Parses the `<itemset>` of a select control: the secondary instance it reads and the nodeset path
 * within it.
 */
internal object XFormsItemsetParser {
  internal fun parseItemsetDef(itemsetEl: XmlElement): ItemsetDef {
    val rawNodeset = itemsetEl.attr("nodeset") ?: ""
    val isRandomize = rawNodeset.startsWith("randomize(") && rawNodeset.endsWith(")")
    val unwrapped =
      if (isRandomize) {
        rawNodeset.substring(10, rawNodeset.length - 1).trim()
      } else {
        rawNodeset
      }
    val commaIdx = if (isRandomize) findTopLevelComma(unwrapped) else -1
    val nodeset = if (commaIdx != -1) unwrapped.substring(0, commaIdx).trim() else unwrapped
    val seedExpr = if (commaIdx != -1) unwrapped.substring(commaIdx + 1).trim() else ""

    val instanceId = extractInstanceId(nodeset)
    val nodesetPath = extractInstanceNodesetPath(nodeset)
    val bracketStart = nodeset.indexOf('[')
    val bracketEnd = nodeset.lastIndexOf(']')
    val filter =
      if (bracketStart != -1 && bracketEnd > bracketStart) {
        nodeset.substring(bracketStart + 1, bracketEnd).trim()
      } else {
        ""
      }

    val valueRef = itemsetEl.firstChildNamed("value")?.attr("ref") ?: ""
    val labelRef = itemsetEl.firstChildNamed("label")?.attr("ref") ?: ""

    return ItemsetDef(
      instance_id = instanceId,
      nodeset_filter = filter,
      value_ref = valueRef,
      label_ref = labelRef,
      randomize = isRandomize,
      random_seed_expression = seedExpr,
      nodeset_path = nodesetPath,
    )
  }

  private fun extractInstanceId(nodeset: String): String {
    val instStart = nodeset.indexOf("instance(")
    if (instStart == -1) return ""
    val quoteStart = nodeset.indexOfAny(charArrayOf('\'', '"'), instStart + 9)
    if (quoteStart == -1) return ""
    val quoteChar = nodeset[quoteStart]
    val quoteEnd = nodeset.indexOf(quoteChar, quoteStart + 1)
    if (quoteEnd == -1) return ""
    return nodeset.substring(quoteStart + 1, quoteEnd)
  }

  private fun extractInstanceNodesetPath(nodeset: String): String {
    val instStart = nodeset.indexOf("instance(")
    if (instStart == -1) return ""
    val closeParen = nodeset.indexOf(')', instStart + 9)
    if (closeParen == -1) return ""
    val afterInstance = nodeset.substring(closeParen + 1).trim()
    val bracketStart = afterInstance.indexOf('[')
    val rawPath =
      if (bracketStart != -1) {
        afterInstance.substring(0, bracketStart).trim()
      } else {
        afterInstance
      }
    val cleaned = rawPath.removePrefix("/").removeSuffix("/")
    return if (cleaned == "root/item" || cleaned.isEmpty()) "" else cleaned
  }

  private fun findTopLevelComma(input: String): Int {
    var bracketDepth = 0
    var parenDepth = 0
    var inQuote: Char? = null
    for (i in input.indices) {
      val c = input[i]
      if (inQuote != null) {
        if (c == inQuote) inQuote = null
      } else {
        when (c) {
          '\'',
          '"' -> inQuote = c
          '[' -> bracketDepth++
          ']' -> bracketDepth--
          '(' -> parenDepth++
          ')' -> parenDepth--
          ',' -> if (bracketDepth == 0 && parenDepth == 0) return i
        }
      }
    }
    return -1
  }
}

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
package org.openforis.collectone.app.domain.usecase

import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.slugify

/**
 * Parses choice option lists from plain text (.txt), comma-separated (.csv), or tab-separated
 * (.tsv) inputs for single-choice and multiple-choice questions (including cascading select lists).
 */
object ChoiceListImporter {

  private val LIST_NAME_HEADER_NAMES =
    setOf(
      "list_name",
      "listname",
      "list",
      "choice_list",
      "choices_list",
      "choices",
      "list_id",
    )
  private val VALUE_HEADER_NAMES =
    setOf("value", "name", "code", "id", "val", "choice_value", "item_name")
  private val LABEL_HEADER_NAMES =
    setOf("label", "title", "text", "name_en", "display_name", "choice_label", "item_label")
  private val PARENT_HEADER_NAMES =
    setOf(
      "parent",
      "parent_value",
      "parent_val",
      "parent_name",
      "parent_code",
      "parent_id",
      "cascade",
      "filter",
      "filter_value",
      "parentvalue",
      "parent_choice",
      "category",
    )

  /**
   * Parses choice options from [content].
   *
   * Formats supported:
   * - 1 column (text or single CSV column): each row is a label, value is auto-slugified.
   * - 2 columns: column 0 is value, column 1 is label.
   * - 3+ columns: column 0 is parentValue, column 1 is value, column 2 is label (unless a header
   *   specifies roles).
   * - Optional header rows matching standard column names (e.g. `value,label`,
   *   `parent,value,label`, `name,label`, `cascade,value,label`).
   */
  fun parseChoices(content: String, fileName: String = ""): List<EditorChoice> {
    val trimmedContent = content.trim()
    val lines = if (trimmedContent.isEmpty()) emptyList() else splitCsvLines(trimmedContent)
    val isTsv =
      fileName.endsWith(".tsv", ignoreCase = true) ||
        (trimmedContent.contains('\t') && !trimmedContent.contains(','))
    val delimiter = if (isTsv) '\t' else ','
    val parsedRows =
      lines
        .map { parseDelimitedRow(it, delimiter) }
        .filter { row -> row.isNotEmpty() && !row.all { it.isBlank() } }
    if (parsedRows.isEmpty()) return emptyList()

    val layout = resolveColumnLayout(parsedRows)
    return buildChoices(layout)
  }

  private fun resolveColumnLayout(parsedRows: List<List<String>>): ColumnLayout {
    val headerIndices = detectHeader(parsedRows.first())
    if (headerIndices != null) {
      val (v, l, p) = headerIndices
      return ColumnLayout(parsedRows.drop(1), v, l, p)
    }
    // Without header: determine roles by column count
    val colCount = parsedRows.maxOf { it.size }
    return when {
      colCount <= 1 -> ColumnLayout(parsedRows, -1, 0, -1)
      colCount == 2 -> ColumnLayout(parsedRows, 0, 1, -1)
      colCount == 3 && hasConstantFirstColumn(parsedRows) ->
        // Ignore column 0 (XLSForm list_name), map column 1 -> value, column 2 -> label
        ColumnLayout(parsedRows, 1, 2, -1)
      else -> ColumnLayout(parsedRows, 1, 2, 0) // parentValue, value, label
    }
  }

  private fun hasConstantFirstColumn(parsedRows: List<List<String>>): Boolean {
    val firstColValues =
      parsedRows.mapNotNull { it.getOrNull(0)?.trim() }.filter { it.isNotEmpty() }
    return firstColValues.size > 1 && firstColValues.distinct().size == 1
  }

  private fun buildChoices(layout: ColumnLayout): List<EditorChoice> {
    val usedValues = mutableSetOf<String>()
    val result = mutableListOf<EditorChoice>()
    for (row in layout.dataRows) {
      val rawLabel = row.getOrNull(layout.lblIdx)?.trim().orEmpty()
      val rawVal = row.getOrNull(layout.valIdx)?.trim().orEmpty()
      val rawParent = row.getOrNull(layout.parentIdx)?.trim().orEmpty()
      if (rawLabel.isEmpty() && rawVal.isEmpty()) continue

      val label = rawLabel.ifEmpty { rawVal }
      val value = uniqueChoiceValue(rawVal.ifEmpty { slugify(label) }, usedValues)
      usedValues += value
      result += EditorChoice(value = value, label = label, parentValue = rawParent)
    }
    return result
  }

  private fun uniqueChoiceValue(baseValue: String, usedValues: Set<String>): String {
    if (baseValue !in usedValues) return baseValue
    var n = 2
    while ("${baseValue}_$n" in usedValues) n++
    return "${baseValue}_$n"
  }

  private fun detectHeader(row: List<String>): Triple<Int, Int, Int>? {
    var valIdx = -1
    var lblIdx = -1
    var parentIdx = -1
    var listNameIdx = -1

    for ((index, col) in row.withIndex()) {
      val clean = col.trim().lowercase().replace(" ", "_").replace("-", "_")
      when {
        clean in LIST_NAME_HEADER_NAMES && listNameIdx == -1 -> listNameIdx = index
        clean in VALUE_HEADER_NAMES && valIdx == -1 -> valIdx = index
        clean in LABEL_HEADER_NAMES && lblIdx == -1 -> lblIdx = index
        clean in PARENT_HEADER_NAMES && parentIdx == -1 -> parentIdx = index
      }
    }

    // A valid header must match at least label or value, or list_name with another column
    if (!hasHeaderMatch(valIdx, lblIdx, listNameIdx, row.size)) return null
    val effectiveLabel =
      when {
        lblIdx != -1 -> lblIdx
        valIdx != -1 -> valIdx
        else -> if (listNameIdx == 0) 1 else 0
      }
    return Triple(valIdx, effectiveLabel, parentIdx)
  }

  private fun hasHeaderMatch(valIdx: Int, lblIdx: Int, listNameIdx: Int, rowSize: Int): Boolean =
    valIdx != -1 || lblIdx != -1 || (listNameIdx != -1 && rowSize >= 2)

  /** Splits a CSV string into logical lines, preserving embedded newlines inside quoted fields. */
  private fun splitCsvLines(content: String): List<String> {
    val lines = mutableListOf<String>()
    val currentLine = StringBuilder()
    var inQuotes = false

    var i = 0
    while (i < content.length) {
      val c = content[i]
      when {
        c == '"' -> {
          inQuotes = !inQuotes
          currentLine.append(c)
        }
        isLineBreak(c) && !inQuotes -> {
          if (c == '\r' && content.getOrNull(i + 1) == '\n') i++
          appendContentLine(lines, currentLine.toString())
          currentLine.clear()
        }
        else -> currentLine.append(c)
      }
      i++
    }
    appendContentLine(lines, currentLine.toString())
    return lines
  }

  private fun isLineBreak(c: Char): Boolean = c == '\r' || c == '\n'

  private fun appendContentLine(lines: MutableList<String>, raw: String) {
    val trimmed = raw.trim()
    if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && !trimmed.startsWith("//")) {
      lines += trimmed
    }
  }

  /** Parses a single row into cells, taking quotes into account. */
  private fun parseDelimitedRow(line: String, delimiter: Char): List<String> {
    val cells = mutableListOf<String>()
    val currentCell = StringBuilder()
    var inQuotes = false
    var i = 0

    while (i < line.length) {
      val c = line[i]
      when {
        c == '"' -> {
          if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
            // Escaped quote
            currentCell.append('"')
            i++
          } else {
            inQuotes = !inQuotes
          }
        }
        c == delimiter && !inQuotes -> {
          cells += currentCell.toString().trim()
          currentCell.clear()
        }
        else -> currentCell.append(c)
      }
      i++
    }
    cells += currentCell.toString().trim()

    return cells
  }

  private data class ColumnLayout(
    val dataRows: List<List<String>>,
    val valIdx: Int,
    val lblIdx: Int,
    val parentIdx: Int,
  )
}

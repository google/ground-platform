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
 */ package org.openforis.collectone.app.domain.model.debug

/** A table of the device's local database, as the debug mode's inspector lists it. */
data class LocalTableSummary(val name: String, val rowCount: Long)

/**
 * The contents of a local database table: its [columns] and the first [rows] of its [rowCount]
 * rows, each with one cell per column.
 */
data class LocalTableContents(
  val name: String,
  val columns: List<String>,
  val rows: List<List<LocalCell>>,
  val rowCount: Long,
) {
  /** Whether the table has more rows than [rows] holds. */
  val isTruncated: Boolean
    get() = rowCount > rows.size
}

/** The value of one column of a local database row. */
sealed interface LocalCell {
  /** SQL `NULL`. */
  data object Null : LocalCell

  /** A text or number value, as text. */
  data class Text(val value: String) : LocalCell

  /**
   * An encoded Protocol Buffer message of type [typeName] (its full name). [text] is the message in
   * Protocol Buffer Text Format, worked out when first read since stored messages can be large.
   */
  class Proto(val typeName: String, val sizeBytes: Int, format: () -> String) : LocalCell {
    val text: String by lazy(format)

    /** The message type's name without its package. */
    val simpleTypeName: String
      get() = typeName.substringAfterLast('.')
  }

  /** Bytes that aren't a known message: their size and the first of them as hexadecimal. */
  data class Bytes(val sizeBytes: Int, val hexPreview: String) : LocalCell
}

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
 */ package org.openforis.collectone.app.data.datasource.local.persistence

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import co.touchlab.kermit.Logger
import com.squareup.wire.ProtoAdapter
import okio.IOException
import org.openforis.collectone.app.domain.model.debug.LocalCell
import org.openforis.collectone.app.domain.model.debug.LocalTableContents
import org.openforis.collectone.app.domain.model.debug.LocalTableSummary
import org.openforis.collectone.core.forms.serialization.textproto.ProtoDebugText
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.survey.Organization
import org.openforis.collectone.proto.userdata.PendingMutationRecord
import org.openforis.collectone.proto.userdata.SurveyBaseRecord
import org.openforis.collectone.proto.userdata.SyncTokensRecord

/**
 * Reads the local database as it is, table by table, for the debug mode's inspector. It asks SQLite
 * for the tables and their columns rather than naming them, so new tables show up on their own;
 * only the message types of the columns that hold encoded Protocol Buffers are listed here
 * ([RECORD_ADAPTERS]).
 */
class LocalDatabaseInspector(private val connection: LocalDatabaseConnection) {
  /** Every table with its number of rows, by name. */
  suspend fun tables(): List<LocalTableSummary> = connection.withDriver { driver ->
    driver.tableNames().map { name -> LocalTableSummary(name, driver.rowCount(name)) }
  }

  /** The first [MAX_ROWS] rows of the table [name], or null when there is no such table. */
  suspend fun table(name: String): LocalTableContents? = connection.withDriver { driver ->
    // Only names SQLite reported are put into a statement.
    if (name !in driver.tableNames()) return@withDriver null
    val columns =
      driver.query("PRAGMA table_info(\"$name\")") { cursor ->
        Column(name = cursor.getString(1).orEmpty(), type = cursor.getString(2).orEmpty())
      }
    val rows =
      driver.query("SELECT * FROM \"$name\" LIMIT $MAX_ROWS") { cursor ->
        columns.mapIndexed { index, column -> cursor.cell(index, name, column) }
      }
    LocalTableContents(
      name = name,
      columns = columns.map { it.name },
      rows = rows,
      rowCount = driver.rowCount(name),
    )
  }

  private class Column(val name: String, val type: String)

  private suspend fun SqlDriver.tableNames(): List<String> =
    query(
      "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' " +
        "ORDER BY name"
    ) { cursor ->
      cursor.getString(0).orEmpty()
    }

  private suspend fun SqlDriver.rowCount(table: String): Long =
    query("SELECT COUNT(*) FROM \"$table\"") { cursor -> cursor.getLong(0) ?: 0L }.firstOrNull()
      ?: 0L

  /** Runs [sql] and reads each row with [read]. */
  private suspend fun <R> SqlDriver.query(sql: String, read: (SqlCursor) -> R): List<R> =
    executeQuery(
        identifier = null,
        sql = sql,
        // Every driver hands the mapper a cursor it can step through without suspending.
        mapper = { cursor ->
          QueryResult.Value(buildList { while (cursor.next().value) add(read(cursor)) })
        },
        parameters = 0,
      )
      .await()

  /** The cell at [index], read by the declared type of its [column]. */
  private fun SqlCursor.cell(index: Int, table: String, column: Column): LocalCell {
    val type = column.type.uppercase()
    return when {
      "BLOB" in type -> getBytes(index)?.let { blobCell(it, table, column.name) }
      "INT" in type -> getLong(index)?.let { LocalCell.Text(it.toString()) }
      "REAL" in type -> getDouble(index)?.let { LocalCell.Text(it.toString()) }
      else -> getString(index)?.let(LocalCell::Text)
    } ?: LocalCell.Null
  }

  private fun blobCell(bytes: ByteArray, table: String, column: String): LocalCell {
    val adapter = RECORD_ADAPTERS[table to column] ?: return bytesCell(bytes)
    val typeName = adapter.typeUrl?.substringAfterLast('/') ?: return bytesCell(bytes)
    return LocalCell.Proto(typeName = typeName, sizeBytes = bytes.size) { format(adapter, bytes) }
  }

  private fun bytesCell(bytes: ByteArray): LocalCell =
    LocalCell.Bytes(
      sizeBytes = bytes.size,
      hexPreview =
        bytes.take(HEX_PREVIEW_BYTES).joinToString(" ") {
          (it.toInt() and BYTE_MASK).toString(HEX_RADIX).padStart(2, '0')
        },
    )

  /** The stored [bytes] as the text of the message [adapter] decodes, or why they can't be read. */
  private fun <M : Any> format(adapter: ProtoAdapter<M>, bytes: ByteArray): String =
    try {
      ProtoDebugText.format(adapter, adapter.decode(bytes))
    } catch (e: IOException) {
      log.w(e) { "Couldn't decode a stored ${adapter.typeUrl}" }
      "# Couldn't decode this message: ${e.message}"
    } catch (e: IllegalArgumentException) {
      log.w(e) { "Couldn't format a stored ${adapter.typeUrl}" }
      "# Couldn't format this message: ${e.message}"
    }

  private companion object {
    /** The most rows read from a table. */
    const val MAX_ROWS = 200
    const val HEX_PREVIEW_BYTES = 24
    const val BYTE_MASK = 0xFF
    const val HEX_RADIX = 16

    val log = Logger.withTag("LocalDatabaseInspector")

    /** The message type of each column that holds an encoded message, by table and column. */
    val RECORD_ADAPTERS: Map<Pair<String, String>, ProtoAdapter<out Any>> =
      mapOf(
        ("outbox_mutation" to "record") to PendingMutationRecord.ADAPTER,
        ("survey_base" to "record") to SurveyBaseRecord.ADAPTER,
        ("entity_base" to "record") to EntityRecord.ADAPTER,
        ("submission_base" to "record") to SubmissionRecord.ADAPTER,
        ("organization_base" to "record") to Organization.ADAPTER,
        ("library_base" to "record") to OrganizationLibraryRecord.ADAPTER,
        ("sync_state" to "sync_tokens") to SyncTokensRecord.ADAPTER,
      )
  }
}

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
package org.openforis.collectone.v2.server.data

import com.google.cloud.Timestamp
import com.google.cloud.spanner.ResultSet
import com.google.cloud.spanner.Statement

// The statement helpers of the Spanner reader: record queries narrowed by survey scope or by change
// time, and their ID bindings.

/**
 * Rows of a survey's [table] filtered on the generated columns: [keyColumn] equal to [key] when it
 * isn't blank, and `IsDeleted` false unless [includeDeleted].
 */
internal fun <T> SpannerUserDataReader.narrowed(
  table: String,
  keyColumn: String,
  surveyId: String,
  key: String,
  includeDeleted: Boolean,
  decode: (ResultSet) -> T,
): List<T> {
  val sql = buildString {
    append("SELECT Record, CommitTs FROM $table WHERE SurveyId = @id")
    if (key.isNotBlank()) append(" AND $keyColumn = @key")
    if (!includeDeleted) append(" AND NOT IFNULL(IsDeleted, FALSE)")
  }
  val statement = bindIds(sql, arrayOf(surveyId)) { if (key.isNotBlank()) bind("key").to(key) }
  return statement?.let { query(it, decode) }.orEmpty()
}

/**
 * Up to [limit] rows of a survey's [table] after [after] in commit order, read through the [index]
 * on `(SurveyId, CommitTs, <idColumn>)`. A UUID's string form orders like the UUID, so the
 * position's ID compares as a string.
 */
internal fun <T> SpannerUserDataReader.changedAfter(
  table: String,
  idColumn: String,
  index: String,
  surveyId: String,
  after: SyncPosition,
  limit: Int,
  decode: (ResultSet) -> T,
): List<T> {
  val sql =
    "SELECT Record, CommitTs FROM $table@{FORCE_INDEX=$index} WHERE SurveyId = @id AND " +
      "(CommitTs > @ts OR (CommitTs = @ts AND CAST($idColumn AS STRING) > @afterId)) " +
      "ORDER BY CommitTs, $idColumn LIMIT @limit"
  val statement =
    bindIds(sql, arrayOf(surveyId)) {
      bind("ts").to(Timestamp.ofTimeSecondsAndNanos(after.epochSecond, after.nano))
      bind("afterId").to(after.recordId)
      bind("limit").to(limit.toLong())
    }
  return statement?.let { query(it, decode) }.orEmpty()
}

internal fun <T> SpannerUserDataReader.query(
  statement: Statement,
  decode: (ResultSet) -> T,
): List<T> =
  ctx.executeQuery(statement).use { rs -> buildList { while (rs.next()) add(decode(rs)) } }

/** The single row matching [sql] with `@id` / `@id2` bound to UUID [ids], decoded. */
internal fun <T> SpannerUserDataReader.one(
  sql: String,
  vararg ids: String,
  decode: (ResultSet) -> T,
): T? {
  val statement = bindIds(sql, ids) ?: return null
  return ctx.executeQuery(statement).use { if (it.next()) decode(it) else null }
}

internal fun <T> SpannerUserDataReader.all(
  sql: String,
  vararg ids: String,
  decode: (ResultSet) -> T,
): List<T> {
  val statement = bindIds(sql, ids) ?: return emptyList()
  return ctx.executeQuery(statement).use { rs ->
    buildList { while (rs.next()) add(decode(rs)) }
  }
}

/** [sql] with its ID parameters bound, or null when an ID isn't a UUID (so nothing matches). */
internal fun SpannerUserDataReader.bindIds(
  sql: String,
  ids: Array<out String>,
  bindOthers: Statement.Builder.() -> Unit = {},
): Statement? {
  val builder = Statement.newBuilder(sql)
  ids.forEachIndexed { index, id ->
    val uuid = uuidOrNull(id) ?: return null
    builder.bind(if (index == 0) "id" else "id${index + 1}").to(uuid)
  }
  builder.bindOthers()
  return builder.build()
}

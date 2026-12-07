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
package org.openforis.collectone.server.data

import com.squareup.wire.Instant
import java.util.Base64
import org.openforis.collectone.server.service.page
import org.openforis.collectone.server.web.failedPrecondition
import org.openforis.collectone.server.web.invalidArgument

/*
 * Query and delta modes of the `List*` sync RPCs (`docs/technical/sync-engine.md`, "List RPCs:
 * Query and Delta Modes" and "Sync Tokens").
 *
 * Tokens are private to this server: clients store them and send them back unchanged. Each one is
 * the base64url encoding of NUL-separated fields, starting with a format version, a kind, the data
 * epoch of the backend that issued it, and the scope it was issued for:
 * - Sync tokens (`S`) carry a position in commit order: a commit timestamp and the ID of the last
 *   record delivered at that timestamp, or `*` for "every record at that timestamp". In delta mode,
 *   `next_page_token` is a sync token too, so a client can store it after applying a page.
 * - Query page tokens (`Q`) carry the snapshot watermark pinned by the first page, a fingerprint of
 *   the query, and the sort key and ID of the last record returned (keyset paging).
 */

/**
 * Position in commit order. Records are delivered after it when `(commit_timestamp, id)` is later.
 */
data class SyncPosition(
  val epochSecond: Long,
  val nano: Int,
  /** ID of the last record delivered at this timestamp; `null` when all of them were. */
  val recordId: String?,
) {
  /** True when a record committed at [timestamp] with [id] comes after this position. */
  fun isBefore(timestamp: Instant?, id: String): Boolean {
    val second = timestamp?.epochSecond ?: 0L
    val nanos = timestamp?.nano ?: 0
    return when {
      second != epochSecond -> second > epochSecond
      nanos != nano -> nanos > nano
      else -> recordId != null && id > recordId
    }
  }

  companion object {
    /** Position after every record committed at or before [watermark]. */
    fun after(watermark: Instant) = SyncPosition(watermark.epochSecond, watermark.nano, null)

    /** Position of the record committed at [timestamp] with [id]. */
    fun of(timestamp: Instant?, id: String) =
      SyncPosition(timestamp?.epochSecond ?: 0L, timestamp?.nano ?: 0, id)
  }
}

/**
 * Up to [limit] of these records committed after [after], in commit order (`commit_timestamp`, then
 * ID).
 */
fun <T> Collection<T>.changedAfter(
  after: SyncPosition,
  limit: Int,
  commitTimestamp: (T) -> Instant?,
  id: (T) -> String,
): List<T> = filter {
  after.isBefore(commitTimestamp(it), id(it))
}
  .sortedWith(
    compareBy({ commitTimestamp(it)?.epochSecond ?: 0L }, { commitTimestamp(it)?.nano ?: 0 }, id)
  )
  .take(limit)

/** Paging and mode fields shared by every `List*` sync request. */
internal data class ListParams(
  val pageSize: Int,
  val pageToken: String,
  val syncToken: String,
  val offset: Int = 0,
)

/** Query-mode filtering and ordering of one `List*` request. */
internal class QuerySpec<T>(
  /** Whether a record in scope matches the query's filters. */
  val matches: (T) -> Boolean,
  /** Sort key compared as a string; records with equal keys are ordered by ID. */
  val sortKey: (T) -> String,
  val descending: Boolean = false,
  /** Canonical description of the filters and order, so a page token can't switch queries. */
  val fingerprint: String = "",
)

/** One page of a `List*` response. */
internal data class ListPage<T>(
  val items: List<T>,
  val nextPageToken: String,
  val nextSyncToken: String,
  val totalSize: Int = 0,
)

/**
 * Scope, record accessors, query filter, and visibility policy shared by query and delta modes of
 * [SyncLists.list].
 *
 * @param scopeKey resource name and scope field values the tokens are bound to.
 * @param queryFieldsSet names of query-only fields set on the request, rejected in delta mode.
 * @param watermark the current highest commit timestamp, pinned as the query snapshot.
 * @param accessEpoch caller's access epoch for caller-dependent lists; tokens from before an access
 *   change fail with `FAILED_PRECONDITION`.
 * @param visible records rejected by this predicate are omitted in both modes while delta positions
 *   still advance past them.
 */
internal class SyncListSpec<T>(
  val scopeKey: String,
  val commitTimestamp: (T) -> Instant?,
  val id: (T) -> String,
  val query: QuerySpec<T>,
  val watermark: Instant,
  val queryFieldsSet: List<String> = emptyList(),
  val accessEpoch: String = "",
  val visible: (T) -> Boolean = { true },
)

/** Implements query and delta modes over in-memory records for one backend data epoch. */
internal class SyncLists(private val epoch: () -> String) {

  /** Returns one page of [records] (every record in scope, including tombstones). */
  fun <T> list(params: ListParams, spec: SyncListSpec<T>, records: Collection<T>): ListPage<T> =
    list(
      params = params,
      spec = spec,
      changedAfter = { after, limit ->
        records.changedAfter(after, limit, spec.commitTimestamp, spec.id)
      },
      queryRecords = { records },
    )

  /**
   * Like the other [list], for records the store finds itself: [changedAfter] returns up to `limit`
   * records committed after a position, in commit order (delta mode), and [queryRecords] returns
   * the records the query may match, at least those [QuerySpec.matches] accepts (query mode).
   */
  fun <T> list(
    params: ListParams,
    spec: SyncListSpec<T>,
    changedAfter: (after: SyncPosition, limit: Int) -> List<T>,
    queryRecords: () -> Collection<T>,
  ): ListPage<T> {
    val epoch = epoch() + spec.accessEpoch.let { if (it.isEmpty()) "" else "/$it" }
    val pageSize = pageSizeOf(params.pageSize)
    if (params.syncToken.isNotBlank()) {
      return listDelta(
        params = params,
        scope = TokenScope(spec.scopeKey, epoch),
        spec = spec,
        changedAfter = changedAfter,
      )
    }

    validateQueryOffset(params)
    val cursor =
      params.pageToken.ifBlank { null }?.let { decodeQuery(it, spec.scopeKey, spec.query, epoch) }
    val snapshot = cursor?.snapshot ?: SyncPosition.after(spec.watermark)
    val order = queryOrder(spec.query.descending)
    val sorted =
      queryRecords()
        .filter { spec.query.matches(it) && spec.visible(it) }
        .map { spec.query.sortKey(it) to it }
        .sortedWith { a, b ->
          order.compare(a.first to spec.id(a.second), b.first to spec.id(b.second))
        }
    val totalSize = sorted.size
    val remaining = sliceQueryRecords(sorted, params.offset, cursor, order, spec.id)
    val page = remaining.take(pageSize)
    return if (remaining.size > page.size) {
      val (lastKey, lastRecord) = page.last()
      ListPage(
        page.map { it.second },
        nextPageToken =
          encodeQuery(spec.scopeKey, spec.query, snapshot, lastKey, spec.id(lastRecord), epoch),
        nextSyncToken = "",
        totalSize = totalSize,
      )
    } else {
      ListPage(
        page.map { it.second },
        nextPageToken = "",
        nextSyncToken = encodeSync(spec.scopeKey, snapshot, epoch),
        totalSize = totalSize,
      )
    }
  }

  private data class TokenScope(val scopeKey: String, val epoch: String)

  private fun <T> listDelta(
    params: ListParams,
    scope: TokenScope,
    spec: SyncListSpec<T>,
    changedAfter: (after: SyncPosition, limit: Int) -> List<T>,
  ): ListPage<T> {
    if (spec.queryFieldsSet.isNotEmpty()) {
      throw invalidArgument(
        "Query-only fields aren't allowed with sync_token: ${spec.queryFieldsSet}"
      )
    }
    val pageSize = pageSizeOf(params.pageSize)
    val start = decodeSync(params.syncToken, scope.scopeKey, scope.epoch)
    val from =
      if (params.pageToken.isBlank()) start
      else decodeSync(params.pageToken, scope.scopeKey, scope.epoch)
    val changed = changedAfter(from, pageSize + 1)
    val page = changed.take(pageSize)
    val last =
      page.lastOrNull()?.let { SyncPosition.of(spec.commitTimestamp(it), spec.id(it)) } ?: from
    val token = encodeSync(scope.scopeKey, last, scope.epoch)
    val items = page.filter(spec.visible)
    return if (changed.size > page.size) {
      ListPage(items, nextPageToken = token, nextSyncToken = "")
    } else {
      ListPage(items, nextPageToken = "", nextSyncToken = token)
    }
  }

  private fun validateQueryOffset(params: ListParams) {
    if (params.offset < 0) throw invalidArgument("offset must be non-negative")
    if (params.offset > 0 && params.pageToken.isNotBlank()) {
      throw invalidArgument("offset cannot be combined with page_token")
    }
  }

  private fun <T> sliceQueryRecords(
    sorted: List<Pair<String, T>>,
    offset: Int,
    cursor: QueryCursor?,
    order: Comparator<Pair<String, String>>,
    id: (T) -> String,
  ): List<Pair<String, T>> =
    when {
      offset > 0 -> sorted.drop(offset)
      cursor != null ->
        sorted.filter { (key, record) ->
          order.compare(key to id(record), cursor.sortKey to cursor.id) > 0
        }
      else -> sorted
    }

  private data class QueryCursor(val snapshot: SyncPosition, val sortKey: String, val id: String)

  private fun queryOrder(descending: Boolean) =
    compareBy<Pair<String, String>>({ it.first }, { it.second }).let {
      if (descending) it.reversed() else it
    }

  private fun encodeSync(scopeKey: String, position: SyncPosition, epoch: String): String =
    encode(
      SYNC,
      epoch,
      scopeKey,
      position.epochSecond.toString(),
      position.nano.toString(),
      position.recordId?.let { RECORD_PREFIX + it } ?: ALL_AT_TIMESTAMP,
    )

  private fun decodeSync(token: String, scopeKey: String, epoch: String): SyncPosition {
    val fields = decode(token, SYNC, epoch, scopeKey, fieldCount = 3)
    val (second, nano) = parseTimestampFields(fields[0], fields[1])
    val recordId =
      when {
        fields[2] == ALL_AT_TIMESTAMP -> null
        fields[2].startsWith(RECORD_PREFIX) -> fields[2].removePrefix(RECORD_PREFIX)
        else -> throw malformed()
      }
    return SyncPosition(second, nano, recordId)
  }

  private fun parseTimestampFields(secondField: String, nanoField: String): Pair<Long, Int> {
    val second = secondField.toLongOrNull() ?: throw malformed()
    val nano = nanoField.toIntOrNull() ?: throw malformed()
    return second to nano
  }

  private fun <T> encodeQuery(
    scopeKey: String,
    query: QuerySpec<T>,
    snapshot: SyncPosition,
    sortKey: String,
    id: String,
    epoch: String,
  ): String =
    encode(
      QUERY,
      epoch,
      scopeKey,
      query.fingerprint,
      snapshot.epochSecond.toString(),
      snapshot.nano.toString(),
      sortKey,
      id,
    )

  private fun <T> decodeQuery(
    token: String,
    scopeKey: String,
    query: QuerySpec<T>,
    epoch: String,
  ): QueryCursor {
    val fields = decode(token, QUERY, epoch, scopeKey, fieldCount = 5)
    if (fields[0] != query.fingerprint) {
      throw invalidArgument("page_token was issued for a different query")
    }
    val (second, nano) = parseTimestampFields(fields[1], fields[2])
    return QueryCursor(SyncPosition(second, nano, null), sortKey = fields[3], id = fields[4])
  }

  private fun encode(kind: String, epoch: String, scopeKey: String, vararg fields: String): String {
    val text = (listOf(VERSION, kind, epoch, scopeKey) + fields).joinToString(SEPARATOR)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(text.encodeToByteArray())
  }

  /** Validates [token]'s header and returns its [fieldCount] kind-specific fields. */
  private fun decode(
    token: String,
    kind: String,
    epoch: String,
    scopeKey: String,
    fieldCount: Int,
  ): List<String> {
    val fields = decodeBase64Url(token).split(SEPARATOR)
    if (fields.size != 4 + fieldCount || fields[0] != VERSION || fields[1] != kind) {
      throw malformed()
    }
    validateTokenBinding(fields[2], fields[3], epoch, scopeKey)
    return fields.drop(4)
  }

  private fun decodeBase64Url(token: String): String =
    try {
      Base64.getUrlDecoder().decode(token).decodeToString()
    } catch (e: IllegalArgumentException) {
      throw malformed(e)
    }

  private fun validateTokenBinding(
    tokenEpoch: String,
    tokenScope: String,
    expectedEpoch: String,
    expectedScope: String,
  ) {
    if (tokenEpoch != expectedEpoch) {
      throw failedPrecondition(
        "Token is no longer valid (the server's data was reset or your access changed); " +
          "run a full sync"
      )
    }
    if (tokenScope != expectedScope) {
      throw invalidArgument("Token was issued for a different scope")
    }
  }

  private fun malformed(cause: Throwable? = null) =
    invalidArgument("Malformed sync_token or page_token", cause)

  companion object {
    /** Page size when the request doesn't set one. */
    const val DEFAULT_PAGE_SIZE = 500

    /** Largest page size served; larger requests are capped. */
    const val MAX_PAGE_SIZE = 1000

    private const val VERSION = "v1"
    private const val SYNC = "S"
    private const val QUERY = "Q"
    private const val SEPARATOR = "\u0000"
    private const val ALL_AT_TIMESTAMP = "*"
    private const val RECORD_PREFIX = "r:"

    fun pageSizeOf(requested: Int): Int =
      if (requested <= 0) DEFAULT_PAGE_SIZE else minOf(requested, MAX_PAGE_SIZE)

    /** Sort key for a commit timestamp that orders like the timestamp. */
    fun timestampSortKey(timestamp: Instant?): String =
      "%019d.%09d".format((timestamp?.epochSecond ?: 0L).coerceAtLeast(0L), timestamp?.nano ?: 0)
  }
}

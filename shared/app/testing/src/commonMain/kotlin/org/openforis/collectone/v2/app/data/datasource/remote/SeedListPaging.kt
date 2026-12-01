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
package org.openforis.collectone.v2.app.data.datasource.remote

import com.squareup.wire.Instant
import org.openforis.collectone.v2.app.client.grpc.GrpcWebException
import org.openforis.collectone.v2.app.client.grpc.GrpcWebTransport

// How a SeedUserDataService pages its List responses, and the page and sync tokens it issues and
// validates.

/**
 * Serves one `List*` page over [records] (every record in scope, including tombstones). Query mode
 * returns the records matching [inQuery] in commit order with offset paging; delta mode returns the
 * records committed after the token, including tombstones.
 */
internal fun <T> SeedUserDataService.list(
  scope: String,
  records: List<T>,
  timestamp: (T) -> Instant?,
  id: (T) -> String,
  pageSize: Int,
  pageToken: String,
  syncToken: String,
  inQuery: (T) -> Boolean = { true },
): SeedUserDataService.Page<T> {
  val size = if (pageSize <= 0) maxPageSize else minOf(pageSize, maxPageSize)
  val ordered = records.sortedWith(compareBy({ secondsOf(timestamp(it)) }, { id(it) }))
  if (syncToken.isNotEmpty()) {
    val (second, afterId) =
      decode(pageToken.ifEmpty { syncToken }, scope, SeedUserDataService.DELTA)
    val changed = ordered.filter {
      val ts = secondsOf(timestamp(it))
      ts > second.toLong() ||
        (ts == second.toLong() && afterId != SeedUserDataService.ALL && id(it) > afterId)
    }
    val page = changed.take(size)
    val last = page.lastOrNull()
    val token =
      if (last == null) encode(scope, SeedUserDataService.DELTA, second, afterId)
      else encode(scope, SeedUserDataService.DELTA, secondsOf(timestamp(last)).toString(), id(last))
    return if (changed.size > size) SeedUserDataService.Page(page, token, "")
    else SeedUserDataService.Page(page, "", token)
  }
  val (snapshot, offsetText) =
    if (pageToken.isEmpty()) latestEpochSecond.toString() to "0"
    else decode(pageToken, scope, SeedUserDataService.QUERY)
  val matching = ordered.filter(inQuery)
  val offset = offsetText.toInt()
  val page = matching.drop(offset).take(size)
  return if (offset + page.size < matching.size) {
    SeedUserDataService.Page(
      page,
      encode(scope, SeedUserDataService.QUERY, snapshot, (offset + page.size).toString()),
      "",
    )
  } else {
    SeedUserDataService.Page(
      page,
      "",
      encode(scope, SeedUserDataService.DELTA, snapshot, SeedUserDataService.ALL),
    )
  }
}

internal fun SeedUserDataService.secondsOf(timestamp: Instant?): Long =
  timestamp?.getEpochSecond() ?: 0L

internal fun SeedUserDataService.encode(
  scope: String,
  kind: String,
  first: String,
  second: String,
) = listOf("seed", epoch.toString(), kind, scope, first, second).joinToString("|")

/** The two kind-specific fields of [token], after validating it like the real service does. */
internal fun SeedUserDataService.decode(
  token: String,
  scope: String,
  kind: String,
): Pair<String, String> {
  val fields = token.split("|")
  if (fields.size != 6 || fields[0] != "seed" || fields[2] != kind) {
    throw GrpcWebException(GrpcWebTransport.INVALID_ARGUMENT, scope, "Malformed token")
  }
  if (fields[1] != epoch.toString()) {
    throw GrpcWebException(GrpcWebTransport.FAILED_PRECONDITION, scope, "Token expired")
  }
  if (fields[3] != scope) {
    throw GrpcWebException(GrpcWebTransport.INVALID_ARGUMENT, scope, "Token scope mismatch")
  }
  return fields[4] to fields[5]
}

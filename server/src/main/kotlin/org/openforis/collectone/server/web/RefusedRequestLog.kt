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
package org.openforis.collectone.server.web

import io.grpc.Status
import io.grpc.StatusException
import kotlin.reflect.full.memberProperties
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * Writes one log line for each RPC the server refuses with a status of its own, so that a refusal a
 * client reports can be found in the server's log:
 * ```
 * Refused RPC [method=openforis.collectone.v1.data.DataService/MutateData, status=FAILED_PRECONDITION, survey=00000033-6b50-51cd-ac94-baea2ea06d65, caller=uid-field-lead] This survey is closed and doesn't accept data changes
 * ```
 *
 * A line has the RPC method, the status code, the survey, organization, and library IDs the request
 * names, the caller's user ID, and the status description. Nothing else of the caller or the
 * request is logged: no email address, display name, token, or record.
 *
 * Clients choose most of that text, so none of it is logged as received:
 * - An ID (in `dev` mode the user ID is a request header too) is logged only when it looks like one
 *   ([ID]), and as [UNLOGGED_ID] otherwise.
 * - The description comes last, on one line: control, format, and line separator characters become
 *   spaces, so a description can't start a line of its own. Email addresses and tokens in it are
 *   redacted as in client error reports ([ClientErrorWebService.redactSecrets]), and it is cut to
 *   [MAX_DESCRIPTION_CHARS].
 * - A [RequestQuotingStatusException] is logged with its description for the log, which leaves out
 *   the text it quotes from the request.
 *
 * `UNAUTHENTICATED` is logged at debug level, which the server doesn't write by default: anyone can
 * cause it without signing in, at any rate, and it says nothing about a user's data. Every other
 * status is logged as a warning. Unexpected failures aren't logged here: [StatusMapper] logs them
 * as errors, with their stack trace.
 */
class RefusedRequestLog(
  private val logger: Logger = LoggerFactory.getLogger(RefusedRequestLog::class.java)
) {
  /**
   * Logs that the call of [method] (a full gRPC method name, `<service>/<method>`) with [request]
   * by the user [callerUserId] was refused with [refusal].
   */
  fun record(method: String, refusal: StatusException, request: Any?, callerUserId: String?) {
    val code = refusal.status.code
    val isDebug = code == Status.Code.UNAUTHENTICATED
    if (if (isDebug) !logger.isDebugEnabled else !logger.isWarnEnabled) return
    val line = buildString {
      append("Refused RPC [method=").append(idOrUnlogged(method, MAX_METHOD_CHARS))
      append(", status=").append(code.name)
      for ((label, field) in SCOPE_FIELDS) {
        val id = stringField(request, field)
        if (!id.isNullOrEmpty()) append(", ").append(label).append('=').append(idOrUnlogged(id))
      }
      if (!callerUserId.isNullOrEmpty()) append(", caller=").append(idOrUnlogged(callerUserId))
      append("] ")
      append(singleLine(descriptionOf(refusal)).ifEmpty { NO_DESCRIPTION })
    }
    if (isDebug) logger.debug(line) else logger.warn(line)
  }

  private fun descriptionOf(refusal: StatusException): String =
    (refusal as? RequestQuotingStatusException)?.logDescription
      ?: refusal.status.description.orEmpty()

  internal companion object {
    /** The most characters of a status description a line has. */
    const val MAX_DESCRIPTION_CHARS = 300

    /** Logged in place of an ID that doesn't look like one. */
    const val UNLOGGED_ID = "<not-an-id>"

    private const val NO_DESCRIPTION = "(no description)"
    private const val MAX_ID_CHARS = 64
    private const val MAX_METHOD_CHARS = 160
    private const val TRUNCATED = "…"

    /** The request fields that say what a call is about, by their label in the line. */
    private val SCOPE_FIELDS =
      listOf(
        "survey" to "survey_id",
        "organization" to "organization_id",
        "library" to "library_id",
      )

    /** The characters of record, user, and method IDs: no spaces, quotes, brackets, or `@`. */
    private val ID = Regex("""[A-Za-z0-9_.:/~-]+""")

    /** Control and format characters, and the line and paragraph separators. */
    private val UNPRINTABLE = Regex("""[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]+""")

    private fun idOrUnlogged(id: String, maxChars: Int = MAX_ID_CHARS): String =
      if (
        id.length <= maxChars && ID.matches(id) && ClientErrorWebService.redactSecrets(id) == id
      ) {
        id
      } else {
        UNLOGGED_ID
      }

    /** [text] as the end of a log line: one line, secrets redacted, at most the maximum length. */
    internal fun singleLine(text: String): String {
      val line = ClientErrorWebService.redactSecrets(text.replace(UNPRINTABLE, " ").trim())
      return if (line.length <= MAX_DESCRIPTION_CHARS) {
        line
      } else {
        line.take(MAX_DESCRIPTION_CHARS) + TRUNCATED
      }
    }

    /** The string in [message]'s field [name], or null when it has no such string field. */
    private fun stringField(message: Any?, name: String): String? {
      if (message == null) return null
      return runCatching {
        message::class.memberProperties.firstOrNull { it.name == name }?.getter?.call(message)
      }
        .getOrNull() as? String
    }
  }
}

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

import com.linecorp.armeria.common.HttpRequest
import io.grpc.Metadata
import io.grpc.StatusException
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.auth.Caller

/**
 * Identifies the callers of plain HTTP routes from the request headers the gRPC services use
 * (`Authorization`, and the `x-dev-*` headers of `dev` mode), through the server's [Authenticator].
 *
 * A request that carries none of those headers has no caller, whatever the authenticator would make
 * of it: in `dev` mode the authenticator falls back to a development user, which must not turn
 * requests without credentials into that user's.
 */
internal object HttpCallers {
  private val CREDENTIAL_HEADERS =
    listOf(
      "authorization",
      Authenticator.DEV_USER_ID_HEADER,
      Authenticator.DEV_USER_EMAIL_HEADER,
      Authenticator.DEV_USER_NAME_HEADER,
      Authenticator.DEV_ROLE_HEADER,
    )

  /**
   * The caller [req]'s credentials identify, or `null` when it carries none. Fails with the
   * authenticator's [StatusException] (`UNAUTHENTICATED`, or `PERMISSION_DENIED` for an account
   * that may not sign in) when it carries credentials that aren't valid.
   */
  fun callerOrNull(req: HttpRequest, authenticator: Authenticator): Caller? {
    val metadata = Metadata()
    for (name in CREDENTIAL_HEADERS) {
      val value = req.headers().get(name)?.trim().orEmpty()
      if (value.isNotEmpty()) {
        metadata.put(key(name), value)
      }
    }
    val namesCaller =
      metadata.containsKey(key("authorization")) ||
        metadata.containsKey(key(Authenticator.DEV_USER_ID_HEADER)) ||
        metadata.containsKey(key(Authenticator.DEV_ROLE_HEADER))
    return if (namesCaller) authenticator.authenticate(metadata) else null
  }

  /**
   * The caller [req]'s credentials identify, for routes that also serve requests without a caller:
   * `null` when it carries no credentials, or credentials that aren't valid (an expired token reads
   * what a request without credentials reads).
   */
  fun readerOf(req: HttpRequest, authenticator: Authenticator): Caller? =
    try {
      callerOrNull(req, authenticator)
    } catch (_: StatusException) {
      null
    }

  /**
   * The caller [req]'s credentials identify, for routes that need one: fails with `UNAUTHENTICATED`
   * when it carries none, and as [callerOrNull] when they aren't valid.
   */
  fun require(req: HttpRequest, authenticator: Authenticator): Caller =
    callerOrNull(req, authenticator) ?: throw unauthenticated("Sign in: no authenticated caller")

  private fun key(name: String): Metadata.Key<String> =
    Metadata.Key.of(name, Metadata.ASCII_STRING_MARSHALLER)
}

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
package org.openforis.collectone.server.app

import org.openforis.collectone.server.web.KmlUrlPolicy

/**
 * Whether to serve `POST /debug/reset`, which anyone who can reach the service may call to replace
 * all data with the seed: `DEBUG_RESET_ENABLED` from [env] when it's `true` or `false`, otherwise
 * `true` only for a local `dev` run.
 *
 * Cloud Run sets `K_SERVICE` on every service, so a deployed service never gets the endpoint by
 * default, even in `dev` mode: a demo deployment has to opt in, and a forgotten setting fails safe.
 * Local servers, tests, and end-to-end scripts that reset between runs keep it without setup.
 */
internal fun debugResetEnabled(env: (String) -> String?, authMode: AuthMode): Boolean =
  env("DEBUG_RESET_ENABLED")?.trim()?.lowercase()?.toBooleanStrictOrNull()
    ?: (authMode == AuthMode.DEV && env("K_SERVICE").isNullOrBlank())

/**
 * How many RPC handlers may run at once in this instance: `RPC_PARALLELISM` from [env] when it's a
 * whole number from 1 to [MAX_RPC_PARALLELISM], otherwise [DEFAULT_RPC_PARALLELISM], so a bad value
 * falls back to the safe default rather than failing startup.
 */
internal fun rpcParallelism(env: (String) -> String?): Int =
  env("RPC_PARALLELISM")?.trim()?.toIntOrNull()?.takeIf { it in 1..MAX_RPC_PARALLELISM }
    ?: DEFAULT_RPC_PARALLELISM

/**
 * Whether the startup survey-area backfill runs: on unless `SEED_AREA_BACKFILL_ENABLED` is `false`.
 */
internal fun isSeedAreaBackfillEnabled(env: (String) -> String?): Boolean =
  env("SEED_AREA_BACKFILL_ENABLED")?.trim()?.lowercase()?.toBooleanStrictOrNull() ?: true

/**
 * `BALLOON_APP_ORIGINS` from [env]: the comma-separated origins, besides that of `PUBLIC_WEB_URL`,
 * whose balloon form app the KML endpoint may embed. An entry that isn't an `http(s)://host[:port]`
 * URL fails the read, so a mistyped origin is noticed at startup rather than as refused links.
 */
internal fun balloonAppOrigins(env: (String) -> String?): List<String> =
  env("BALLOON_APP_ORIGINS")
    .orEmpty()
    .split(',')
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .onEach {
      require(KmlUrlPolicy.isWebUrl(it)) {
        "BALLOON_APP_ORIGINS entries must be http(s)://host[:port] URLs"
      }
    }

/**
 * The setting that lets a Cloud Run service run in `AUTH_MODE=dev` when it's `true`. Unsafe with
 * real data: `dev` mode takes the caller's identity and administrator role from request headers.
 */
internal const val UNSAFE_ALLOW_DEV_AUTH_ON_CLOUD_RUN = "UNSAFE_ALLOW_DEV_AUTH_ON_CLOUD_RUN"

/**
 * How callers are authenticated: `AUTH_MODE` from [env], which must be set. There is no default, so
 * a deployment that forgot the setting fails to start instead of trusting its callers.
 *
 * `dev` is refused on Cloud Run (which sets `K_SERVICE` on every service) unless
 * [UNSAFE_ALLOW_DEV_AUTH_ON_CLOUD_RUN] is `true`, for demo services that hold sample data only.
 */
internal fun requiredAuthMode(env: (String) -> String?): AuthMode {
  val value = env("AUTH_MODE").orEmpty()
  require(value.isNotBlank()) {
    "AUTH_MODE is not set, and it has no default. Set AUTH_MODE=firebase (with " +
      "FIREBASE_PROJECT_ID) for any server that holds real data. AUTH_MODE=dev is for local " +
      "development and tests only: it takes each caller's identity from request headers."
  }
  val mode = AuthMode.parse(value)
  val allowedOnCloudRun =
    env(UNSAFE_ALLOW_DEV_AUTH_ON_CLOUD_RUN)?.trim()?.lowercase()?.toBooleanStrictOrNull() == true
  require(mode != AuthMode.DEV || env("K_SERVICE").isNullOrBlank() || allowedOnCloudRun) {
    "AUTH_MODE=dev is refused on Cloud Run: it takes each caller's identity from request " +
      "headers. Set AUTH_MODE=firebase (with FIREBASE_PROJECT_ID). For a demo service that " +
      "holds sample data only, $UNSAFE_ALLOW_DEV_AUTH_ON_CLOUD_RUN=true allows it."
  }
  return mode
}

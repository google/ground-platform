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

import org.openforis.collectone.server.data.SpannerSettings
import org.openforis.collectone.server.geo.EarthEngineSettings
import org.openforis.collectone.server.service.CollectOneBackend

/**
 * Starts the Collect One backend server.
 *
 * Environment variables ([ServerConfig.from]; the email, Whisp, AgStack, and mobile version
 * settings fall back to `local.properties`):
 * - `PORT`: port to listen on (default 8080; set by Cloud Run).
 * - `SPANNER_EMULATOR_HOST`, `SPANNER_PROJECT_ID`, `SPANNER_INSTANCE_ID`, `SPANNER_DATABASE_ID`
 *   (required: `SPANNER_EMULATOR_HOST` or `SPANNER_INSTANCE_ID`): the Cloud Spanner database that
 *   stores the data ([SpannerSettings.fromEnv]). The service applies the schema at startup and
 *   loads the seed into an empty database; on a loaded one, it sets the seed's survey areas on
 *   stored sample surveys that have none ([CollectOneBackend.backfillSeedSurveyAreas]). With the
 *   debug UI, the Spanner debug web UI at `/debug/spanner` browses it and records its operations.
 * - `SEED_AREA_BACKFILL_ENABLED`: `false` skips the startup survey-area backfill (default `true`).
 *   Staged revisions set it so they don't write to the shared live database before release.
 * - `USER_DATA_SEED`: path to a `UserDataSeed` in proto JSON to load into an empty database (and on
 *   `POST /debug/reset`) instead of the bundled sample seed.
 * - `AUTH_MODE` ([AuthMode], required: the server doesn't start without it, see
 *   [requiredAuthMode]): `firebase` requires a Firebase Authentication ID token for project
 *   `FIREBASE_PROJECT_ID` (required when `AUTH_MODE=firebase` or `FCM_ENABLED=true`); `dev`, for
 *   local development and tests, verifies the token when `FIREBASE_PROJECT_ID` is set and a call
 *   sends one (signed-in users are administrators there), and otherwise trusts `x-dev-user-*`
 *   headers or serves the call as the sample user.
 * - `UNSAFE_ALLOW_DEV_AUTH_ON_CLOUD_RUN`: `true` lets `AUTH_MODE=dev` start on Cloud Run (where
 *   `K_SERVICE` is set), which is otherwise refused. Unsafe with real data.
 * - `ADMIN_EMAILS`: comma-separated verified emails of administrators, added to those compiled into
 *   the server build (`ADMIN_EMAILS` in `local.properties`, a Gradle property, or the environment
 *   when building). Administrators can always sign in, whatever the passlist says.
 * - `DEBUG_UI_ENABLED`: when `true` (default in `dev` mode only), serves the debug web UIs (`/`,
 *   `/debug`, `/debug/rpcs`, `/debug/messages`, `/debug/spanner`) and records RPCs and Spanner
 *   operations for them. Only administrators reach them: those in `ADMIN_EMAILS`, active managers
 *   of the "All users" organization, and the sample user of a local server without a passlist.
 * - `FIREBASE_WEB_CONFIG`: the Firebase web app settings (JSON) the debug UIs' sign-in page at
 *   `/debug/login` uses when opened on the server's own domain, which must then be an authorized
 *   domain of the Firebase project. Not needed when the web console's Hosting site routes `/debug`
 *   and `/debug/` paths to this server: the page then shares the console's settings and sign-in.
 * - `DEBUG_RESET_ENABLED`: when `true`, serves the unauthenticated `POST /debug/reset`, which
 *   replaces all data with the seed ([debugResetEnabled]). Defaults to `true` only for local `dev`
 *   runs: `false` in `firebase` mode and on Cloud Run (where `K_SERVICE` is set).
 * - `PASSLIST` (or `--passlist=<list>` CLI argument): comma-separated passlist of emails and domain
 *   patterns (`*@domain`, `*.domain`, or exact email) allowed to sign in, besides administrators.
 * - `FCM_ENABLED`: when `true` (default in `firebase` mode), publishes `survey_<id>_def` and
 *   `survey_<id>_entities` topic tickles to FCM for project `FIREBASE_PROJECT_ID`. Publishing needs
 *   Application Default Credentials: without them the server starts and sends no tickles.
 * - `EMAIL_MODE` ([EmailMode]): `brevo` to send transactional invitation emails via the Brevo HTTP
 *   API, or `log` to record emails in-memory only (`/debug/messages`). Defaults to `brevo` when
 *   `BREVO_API_KEY` is configured, and `log` otherwise.
 * - `BREVO_API_KEY`: Brevo transactional email HTTP API key (`xkeysib-...`).
 * - `EMAIL_FROM`: sender email address (default `noreply@example.org`).
 * - `EMAIL_FROM_NAME`: sender display name (default `Collect One`).
 * - `PUBLIC_WEB_URL`: base URL of the Collect One web console used in invitation deep links
 *   (default `https://collectone.example.org`). The KML endpoint embeds only a balloon form app of
 *   this origin, of one in `BALLOON_APP_ORIGINS` (comma-separated origins, none by default), or, in
 *   `dev` mode, of `http://localhost` / `http://127.0.0.1`.
 * - `PUBLIC_SERVER_URL`: the URL clients reach this server at. The KML endpoint names it as the
 *   service in the documents it serves; unset, it names the host the request was addressed to.
 * - `WHISP_API_KEY`: Open Foris Whisp API key (`X-API-KEY`) for asynchronous geospatial entity
 *   enrichment (`WHISP_API_URL` and `WHISP_PREFIX` override the default endpoint and `whisp_`
 *   property prefix).
 * - `AGSTACK_REGISTRY_URL`: base URL of the AgStack Asset Registry; when set, map features with a
 *   new or changed geometry are registered there for a GeoID (`AGSTACK_API_KEY` and
 *   `AGSTACK_AUTH_TOKEN` authenticate the calls).
 * - `EE_SERVICE_ACCOUNT_JSON`, or `EE_SERVICE_ACCOUNT_FILE` (the path of the file): the Google
 *   Earth Engine service account key for imagery overlays, plot statistics, and time series
 *   ([EarthEngineSettings.fromEnv]). `EE_PROJECT_ID` overrides the key's Cloud project. The file
 *   and the project fall back to the system property of the same name, then to the value in
 *   `local.properties` when the server was built. Without a key, the Earth Engine RPCs fail with
 *   `UNAVAILABLE`.
 * - `MEDIA_BUCKET`, `MEDIA_PREFIX`: the Cloud Storage bucket that keeps the media of submissions,
 *   and the prefix of its objects in it (`collect-one/media` by default). Clients upload and
 *   download through signed URLs, which the server's service account must be allowed to sign.
 * - `MEDIA_LOCAL_DIR`, `PUBLIC_SERVER_URL`: without a bucket, a directory of the server's disk that
 *   keeps the media instead (local development and tests), and the URL clients reach this server at
 *   (`http://localhost:<port>` by default). With neither a bucket nor a directory, the media
 *   transfer RPCs answer `UNIMPLEMENTED`.
 * - `LATEST_MOBILE_VERSION`, `MIN_REQUIRED_MOBILE_VERSION`, `MOBILE_UPDATE_URL`: the mobile client
 *   version policy served until an administrator saves one: the newest version, the oldest one
 *   still accepted, and where to get an update.
 * - `RPC_PARALLELISM`: how many RPC handlers run at once in this instance ([rpcParallelism]).
 *
 * With `DEBUG_RESET_ENABLED`, `POST /debug/reset` restores the initial data (see
 * [CollectOneServer.create]).
 *
 * This function only strings the startup together: [ServerInputs.load] reads the settings,
 * [ServerDatabase.openSpanner] opens the database, and [ServerApplication] assembles, starts, and
 * stops the server.
 */
fun main(args: Array<String>) {
  val inputs = ServerInputs.load(args)
  val database = ServerDatabase.openSpanner(inputs.requireSpanner(), inputs.config, inputs.seed)
  val application = ServerApplication.create(inputs, database)
  Runtime.getRuntime().addShutdownHook(Thread(application::close))
  application.start()
  application.blockUntilShutdown()
}

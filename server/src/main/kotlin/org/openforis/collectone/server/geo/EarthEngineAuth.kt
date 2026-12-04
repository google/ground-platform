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
package org.openforis.collectone.server.geo

import com.google.auth.oauth2.ServiceAccountCredentials
import io.grpc.Status
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/**
 * Service account credentials and Cloud project for Earth Engine REST calls, shared by
 * [EarthEngineTileClient] (`maps.create`) and [EarthEngineValueClient] (`value:compute`).
 *
 * The account needs `earthengine.maps.create` for overlays and `earthengine.computations.create`
 * for plot statistics and time series, plus `serviceusage.services.use` on the project.
 */
internal class EarthEngineAuth(
  private val streamProvider: () -> InputStream,
  private val projectIdOverride: String?,
) {
  private val serviceAccountCredentials: ServiceAccountCredentials by lazy {
    streamProvider().use { stream -> ServiceAccountCredentials.fromStream(stream) }
  }

  private val scopedCredentials by lazy {
    serviceAccountCredentials.createScoped(listOf(EARTH_ENGINE_READONLY_SCOPE))
  }

  /** Cloud project that Earth Engine requests are billed and quota-checked against. */
  val projectId: String
    get() =
      projectIdOverride
        ?: serviceAccountCredentials.projectId?.takeIf { it.isNotBlank() }
        ?: error(
          "Earth Engine project ID is not configured (set EE_PROJECT_ID or include project_id in " +
            "the service account key)"
        )

  /** A valid OAuth2 access token, refreshed when expired. */
  fun accessToken(): String {
    scopedCredentials.refreshIfExpired()
    return scopedCredentials.accessToken?.tokenValue
      ?: throw Status.UNAVAILABLE.withDescription(
          "Failed to obtain OAuth2 access token for Earth Engine"
        )
        .asRuntimeException()
  }

  companion object {
    const val EARTH_ENGINE_READONLY_SCOPE = "https://www.googleapis.com/auth/earthengine.readonly"

    /** Description of the missing configuration, for `UNAVAILABLE` errors. */
    const val NOT_CONFIGURED =
      "Earth Engine credentials are not configured (set EE_SERVICE_ACCOUNT_FILE or EE_SERVICE_ACCOUNT_JSON)"

    /**
     * The credentials [settings] name: the key in [EarthEngineSettings.serviceAccountJson], or else
     * the file at [EarthEngineSettings.serviceAccountFile]. Returns `null` when no readable key is
     * configured.
     */
    fun from(settings: EarthEngineSettings): EarthEngineAuth? {
      val json = settings.serviceAccountJson
      val path = settings.serviceAccountFile
      val streamProvider: (() -> InputStream) =
        when {
          json != null -> {
            { ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)) }
          }
          path != null -> {
            val file = File(path)
            if (!file.isFile || !file.canRead()) return null
            { file.inputStream() }
          }
          else -> return null
        }
      return EarthEngineAuth(streamProvider, settings.projectId)
    }
  }
}

/**
 * Where the Earth Engine service account key and Cloud project come from: the key itself
 * (`EE_SERVICE_ACCOUNT_JSON`) or the path of its file (`EE_SERVICE_ACCOUNT_FILE`), and the project
 * that overrides the key's own (`EE_PROJECT_ID`). Unset or blank settings are `null`.
 */
data class EarthEngineSettings(
  val serviceAccountJson: String? = null,
  val serviceAccountFile: String? = null,
  val projectId: String? = null,
) {
  // Keeps the service account key out of logs and test failure messages.
  override fun toString(): String =
    "EarthEngineSettings(serviceAccountJson=${if (serviceAccountJson == null) "null" else "***"}, " +
      "serviceAccountFile=$serviceAccountFile, projectId=$projectId)"

  companion object {
    /**
     * The settings in [env]. The key file and the project fall back to the [systemProperty] of the
     * same name and then to the value the server was built with ([buildConfigFile],
     * [buildConfigProjectId]: `local.properties` at build time), so a local server needs no
     * environment.
     */
    fun fromEnv(
      env: (String) -> String?,
      systemProperty: (String) -> String? = System::getProperty,
      buildConfigFile: String? = ServerBuildConfig.eeServiceAccountFile,
      buildConfigProjectId: String? = ServerBuildConfig.eeProjectId,
    ): EarthEngineSettings {
      fun String?.orNullIfBlank(): String? = this?.takeIf { it.isNotBlank() }
      return EarthEngineSettings(
        serviceAccountJson = env("EE_SERVICE_ACCOUNT_JSON").orNullIfBlank(),
        serviceAccountFile =
          env("EE_SERVICE_ACCOUNT_FILE").orNullIfBlank()
            ?: systemProperty("EE_SERVICE_ACCOUNT_FILE").orNullIfBlank()
            ?: buildConfigFile.orNullIfBlank(),
        projectId =
          env("EE_PROJECT_ID").orNullIfBlank()
            ?: systemProperty("EE_PROJECT_ID").orNullIfBlank()
            ?: buildConfigProjectId.orNullIfBlank(),
      )
    }
  }
}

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
package org.openforis.collectone.app.client.device

import android.os.Build
import org.openforis.collectone.app.domain.model.AppBuildConfig
import org.openforis.collectone.app.domain.model.AppEnvironment
import org.openforis.collectone.app.domain.model.DeviceDiagnostics
import org.openforis.collectone.app.domain.model.FeedbackPlatform
import org.openforis.collectone.app.domain.model.resolveFeedbackBuildIdentifier
import org.openforis.collectone.app.domain.repository.DeviceInfoProvider

actual fun defaultDeviceInfoProvider(
  appVersion: String,
  platform: FeedbackPlatform?,
  buildNumber: String,
): DeviceInfoProvider = DeviceInfoProvider {
  val manufacturer = Build.MANUFACTURER.orEmpty().trim()
  val model = Build.MODEL.orEmpty().trim()
  val deviceName =
    when {
      model.isEmpty() -> manufacturer.ifEmpty { "Android" }
      manufacturer.isEmpty() || model.startsWith(manufacturer, ignoreCase = true) -> model
      else -> "$manufacturer $model"
    }
  val osRelease = Build.VERSION.RELEASE.orEmpty().ifBlank { "unknown" }
  val explicitEnv = System.getProperty("collectone.environment") ?: System.getenv("APP_ENV")
  val environment = AppEnvironment.parse(explicitEnv) ?: AppEnvironment.PROD
  DeviceDiagnostics(
    deviceName = deviceName,
    osVersion = "Android $osRelease (API ${Build.VERSION.SDK_INT})",
    appVersion = appVersion.trim().ifBlank { AppBuildConfig.APP_VERSION.ifBlank { "unknown" } },
    platform = platform ?: FeedbackPlatform.ANDROID,
    buildNumber = buildNumber.trim().ifBlank { resolveFeedbackBuildIdentifier(environment) },
  )
}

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
@file:OptIn(ExperimentalWasmJsInterop::class)

package org.openforis.collectone.app.client.device

import kotlinx.browser.window
import org.openforis.collectone.app.client.auth.platformDevSignIn
import org.openforis.collectone.app.domain.model.AppBuildConfig
import org.openforis.collectone.app.domain.model.DeviceDiagnostics
import org.openforis.collectone.app.domain.model.FeedbackPlatform
import org.openforis.collectone.app.domain.model.resolveFeedbackBuildIdentifier
import org.openforis.collectone.app.domain.model.resolveWebEnvironment
import org.openforis.collectone.app.domain.repository.DeviceInfoProvider

@JsFun(
  """() => {
    if (typeof window === 'undefined') return '';
    const env = window.COLLECT_ONE_ENV;
    return typeof env === 'string' ? env : '';
  }"""
)
private external fun jsConfiguredAppEnv(): String

actual fun defaultDeviceInfoProvider(
  appVersion: String,
  platform: FeedbackPlatform?,
  buildNumber: String,
): DeviceInfoProvider = DeviceInfoProvider {
  val userAgent = runCatching { window.navigator.userAgent }.getOrDefault("")
  val browserPlatform = runCatching { window.navigator.platform }.getOrDefault("").ifBlank { "Web" }
  val environment =
    resolveWebEnvironment(
      configuredEnv = runCatching { jsConfiguredAppEnv() }.getOrDefault(""),
      hostname = runCatching { window.location.hostname }.getOrDefault(""),
      port = runCatching { window.location.port }.getOrDefault(""),
      isDevSignIn = runCatching { platformDevSignIn() }.getOrDefault(false),
    )
  DeviceDiagnostics(
    deviceName = browserPlatform,
    osVersion = userAgent.take(80).ifBlank { "Web" },
    appVersion = appVersion.trim().ifBlank { AppBuildConfig.APP_VERSION.ifBlank { "web" } },
    platform = platform ?: FeedbackPlatform.WEB,
    buildNumber = buildNumber.trim().ifBlank { resolveFeedbackBuildIdentifier(environment) },
  )
}

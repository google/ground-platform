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
@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class)

package org.openforis.collectone.app.client.device

import kotlin.native.Platform
import org.openforis.collectone.app.domain.model.AppBuildConfig
import org.openforis.collectone.app.domain.model.AppEnvironment
import org.openforis.collectone.app.domain.model.DeviceDiagnostics
import org.openforis.collectone.app.domain.model.FeedbackPlatform
import org.openforis.collectone.app.domain.model.resolveFeedbackBuildIdentifier
import org.openforis.collectone.app.domain.repository.DeviceInfoProvider
import platform.Foundation.NSBundle
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIDevice

actual fun defaultDeviceInfoProvider(
  appVersion: String,
  platform: FeedbackPlatform?,
  buildNumber: String,
): DeviceInfoProvider = DeviceInfoProvider {
  val device = UIDevice.currentDevice
  val bundle = NSBundle.mainBundle
  val bundleEnv = bundle.objectForInfoDictionaryKey("APP_ENV") as? String
  val processEnv = NSProcessInfo.processInfo.environment["APP_ENV"] as? String
  val environment =
    AppEnvironment.parse(bundleEnv ?: processEnv)
      ?: if (Platform.isDebugBinary) AppEnvironment.DEV else AppEnvironment.PROD
  val bundleVersion =
    (bundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String)?.trim().orEmpty()
  val bundleBuild =
    (bundle.objectForInfoDictionaryKey("CFBundleVersion") as? String)?.trim().orEmpty()
  val resolvedVersion =
    appVersion.trim().ifBlank {
      bundleVersion.ifBlank { AppBuildConfig.APP_VERSION.ifBlank { "unknown" } }
    }
  val resolvedBuild =
    buildNumber.trim().ifBlank {
      resolveFeedbackBuildIdentifier(
        environment = environment,
        buildNumber = AppBuildConfig.APP_BUILD_NUMBER.ifBlank { bundleBuild },
        commitHash = AppBuildConfig.APP_COMMIT_HASH,
      )
    }
  DeviceDiagnostics(
    deviceName = device.model.ifBlank { "iOS" },
    osVersion = "${device.systemName} ${device.systemVersion}".trim(),
    appVersion = resolvedVersion,
    platform = platform ?: FeedbackPlatform.IOS,
    buildNumber = resolvedBuild,
  )
}

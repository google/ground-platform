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

import org.openforis.collectone.app.domain.model.AppBuildConfig
import org.openforis.collectone.app.domain.model.FeedbackPlatform
import org.openforis.collectone.app.domain.repository.DeviceInfoProvider

/**
 * Default platform [DeviceInfoProvider] reporting device model, OS version, [platform],
 * [appVersion], and [buildNumber] (build number in prod, or commit hash in dev/staging).
 */
expect fun defaultDeviceInfoProvider(
  appVersion: String = AppBuildConfig.APP_VERSION,
  platform: FeedbackPlatform? = null,
  buildNumber: String = "",
): DeviceInfoProvider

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
package org.openforis.collectone.mobile

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.window.ComposeUIViewController
import org.openforis.collectone.mobile.services.MonitorDeviceConnectivity
import org.openforis.collectone.ui.IosGeoLocationSource
import org.openforis.collectone.ui.LocalGeoLocationSource
import platform.UIKit.UIViewController

/** Entry point invoked by the iOS SwiftUI host app (`iosApp`) to mount `MobileApp`. */
@Suppress("FunctionNaming") // SwiftUI entry point called as MainViewController() from iosApp.
fun MainViewController(): UIViewController = ComposeUIViewController {
  val scope = rememberCoroutineScope()
  val geoLocationSource = remember { IosGeoLocationSource(scope) }
  CompositionLocalProvider(LocalGeoLocationSource provides geoLocationSource) {
    MobileAppSession(AppMobileSyncIos.getOrCreateDataHolder()) { state ->
      MonitorDeviceConnectivity(state, AlwaysOnlineConnectivityMonitor)
      MobileApp(state = state)
    }
  }
}

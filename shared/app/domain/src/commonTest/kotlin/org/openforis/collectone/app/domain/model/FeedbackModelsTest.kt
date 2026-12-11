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
package org.openforis.collectone.app.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FeedbackModelsTest {

  @Test
  fun resolveFeedbackBuildIdentifier_usesCommitHashForDevAndStaging() {
    assertEquals(
      "a1b2c3d4e",
      resolveFeedbackBuildIdentifier(
        environment = AppEnvironment.DEV,
        buildNumber = "142",
        commitHash = "a1b2c3d4e",
      ),
    )
    assertEquals(
      "a1b2c3d4e",
      resolveFeedbackBuildIdentifier(
        environment = AppEnvironment.STAGING,
        buildNumber = "142",
        commitHash = "a1b2c3d4e",
      ),
    )
  }

  @Test
  fun resolveFeedbackBuildIdentifier_usesBuildNumberForProd() {
    assertEquals(
      "142",
      resolveFeedbackBuildIdentifier(
        environment = AppEnvironment.PROD,
        buildNumber = "142",
        commitHash = "a1b2c3d4e",
      ),
    )
  }

  @Test
  fun resolveFeedbackBuildIdentifier_fallsBackWhenPrimaryBlank() {
    assertEquals(
      "142",
      resolveFeedbackBuildIdentifier(
        environment = AppEnvironment.DEV,
        buildNumber = "142",
        commitHash = "  ",
      ),
    )
    assertEquals(
      "a1b2c3d4e",
      resolveFeedbackBuildIdentifier(
        environment = AppEnvironment.PROD,
        buildNumber = "",
        commitHash = "a1b2c3d4e",
      ),
    )
  }

  @Test
  fun deviceDiagnostics_formattedAppVersion_combinesVersionAndBuild() {
    assertEquals(
      "2.1.0 (a1b2c3d)",
      DeviceDiagnostics("Pixel 8", "Android 15", "2.1.0", FeedbackPlatform.ANDROID, "a1b2c3d")
        .formattedAppVersion(),
    )
    assertEquals(
      "2.1.0",
      DeviceDiagnostics("Pixel 8", "Android 15", "2.1.0").formattedAppVersion(),
    )
    assertEquals(
      "a1b2c3d",
      DeviceDiagnostics("Pixel 8", "Android 15", "", buildNumber = "a1b2c3d").formattedAppVersion(),
    )
  }

  @Test
  fun appBuildConfig_embedsVersionBuildAndCommitHash() {
    assertTrue(AppBuildConfig.APP_VERSION.isNotBlank())
    assertTrue(AppBuildConfig.APP_BUILD_NUMBER.isNotBlank())
    assertTrue(AppBuildConfig.APP_COMMIT_HASH.isNotBlank())
  }
}

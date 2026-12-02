/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
// Named after the expect declarations' file (AppLocale.kt), like the other platforms' actuals.
@file:Suppress("MatchingDeclarationName")

package org.openforis.collectone.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
import platform.Foundation.preferredLanguages

actual object LocalAppLocale {
  /** The user default Compose resources read the preferred languages from on iOS. */
  private const val LANGUAGES_KEY = "AppleLanguages"

  // Read before the first override, so provides(null) can restore the device's own language.
  private val platformDefault: String = NSLocale.preferredLanguages.firstOrNull() as? String ?: "en"
  private val LocalLanguageTag = staticCompositionLocalOf { platformDefault }

  /** Makes [languageCode] the app's preferred language, or the device's own for `null`. */
  internal fun apply(languageCode: String?): String {
    val defaults = NSUserDefaults.standardUserDefaults
    if (languageCode == null) {
      defaults.removeObjectForKey(LANGUAGES_KEY)
    } else {
      defaults.setObject(listOf(languageCode), LANGUAGES_KEY)
    }
    return languageCode ?: platformDefault
  }

  actual val current: String
    @Composable get() = LocalLanguageTag.current

  @Composable
  actual infix fun provides(languageCode: String?): ProvidedValue<*> =
    LocalLanguageTag provides apply(languageCode)
}

actual fun applyAppLocale(languageCode: String?) {
  LocalAppLocale.apply(languageCode?.takeIf { it.isNotBlank() })
}

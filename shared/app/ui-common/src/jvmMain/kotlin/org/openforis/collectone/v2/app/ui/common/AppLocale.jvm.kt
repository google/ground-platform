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
package org.openforis.collectone.v2.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

actual object LocalAppLocale {
  // Captured before the first Locale.setDefault override so provides(null) can restore the JVM's
  // original locale rather than reading back the overridden default.
  private var platformDefault: Locale? = null
  private val LocalLocaleTag = staticCompositionLocalOf { Locale.getDefault().toLanguageTag() }

  /** The locale of [languageCode], or the JVM's original default for `null`. */
  internal fun localeOf(languageCode: String?): Locale {
    val default = platformDefault ?: Locale.getDefault().also { platformDefault = it }
    return languageCode?.let(Locale::forLanguageTag) ?: default
  }

  actual val current: String
    @Composable get() = LocalLocaleTag.current

  @Composable
  actual infix fun provides(languageCode: String?): ProvidedValue<*> {
    val locale = localeOf(languageCode)
    Locale.setDefault(locale)
    return LocalLocaleTag provides locale.toLanguageTag()
  }
}

actual fun applyAppLocale(languageCode: String?) {
  Locale.setDefault(LocalAppLocale.localeOf(languageCode?.takeIf { it.isNotBlank() }))
}

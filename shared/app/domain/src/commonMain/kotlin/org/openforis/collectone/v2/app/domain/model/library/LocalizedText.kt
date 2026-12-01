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
package org.openforis.collectone.v2.app.domain.model.library

/**
 * Text in one or more languages, keyed by BCP-47 language tag (`"en"`, `"fr"`, `"sw"`, …). Mirrors
 * `openforis.collectone.v1.library.LocalizedText`.
 */
data class LocalizedText(val values: Map<String, String> = emptyMap()) {
  /**
   * Text in [language], falling back to its base language (`"es"` for `"es-MX"`), then
   * [DEFAULT_LANGUAGE], then any language, then `""`.
   */
  fun get(language: String = DEFAULT_LANGUAGE): String =
    values[language]?.takeIf { it.isNotBlank() }
      ?: values[language.substringBefore('-')]?.takeIf { it.isNotBlank() }
      ?: values[DEFAULT_LANGUAGE]?.takeIf { it.isNotBlank() }
      ?: values.values.firstOrNull { it.isNotBlank() }
      ?: ""

  /** Text in [DEFAULT_LANGUAGE] (or the first available language). */
  val text: String
    get() = get(DEFAULT_LANGUAGE)

  val isBlank: Boolean
    get() = values.values.all { it.isBlank() }

  /** A copy with [language] set to [text]; a blank [text] removes the language. */
  fun with(language: String, text: String): LocalizedText =
    LocalizedText(if (text.isBlank()) values - language else values + (language to text))

  companion object {
    const val DEFAULT_LANGUAGE = "en"

    /** English-only text. */
    fun en(text: String): LocalizedText = LocalizedText(mapOf(DEFAULT_LANGUAGE to text))

    /** Text from `language to text` pairs, skipping blank ones. */
    fun of(vararg translations: Pair<String, String>): LocalizedText =
      LocalizedText(translations.filter { it.second.isNotBlank() }.toMap())
  }
}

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
package org.openforis.collectone.v2.app.domain.importer.idm

import org.openforis.collectone.v2.app.domain.importer.formdef.text
import org.openforis.collectone.v2.app.domain.importer.formdef.translations
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoice

/**
 * Parses the code lists of a Collect Earth / Open Foris IDM schema, and the labels of its elements.
 */
internal object IdmCodeLists {
  private val listRegex = Regex("""<list\s+[^>]*name="([^"]+)"[^>]*>([\s\S]*?)</list>""")

  private val itemRegex = Regex("""<item(?:\s[^>]*)?>([\s\S]*?)</item>""")

  private val codeRegex = Regex("""<code(?:\s[^>]*)?>([^<]+)</code>""")

  private val labelTagRegex = Regex("""<label(\s[^>]*)?>([^<]*)</label>""")

  private val xmlLangAttrRegex = Regex("""\bxml:lang="([^"]+)"""")

  private val labelTypeAttrRegex = Regex("""\btype="([^"]+)"""")

  internal fun parseLabels(xmlFragment: String): Pair<String, Map<String, String>> {
    var defaultLabel = ""
    var fallbackLabel = ""
    val translations = mutableMapOf<String, String>()
    labelTagRegex.findAll(xmlFragment).forEach { match ->
      val attrs = match.groupValues[1]
      val text = match.groupValues[2].trim()
      if (text.isEmpty()) return@forEach
      val lang = xmlLangAttrRegex.find(attrs)?.groupValues?.get(1)?.trim()?.lowercase()
      val labelType = labelTypeAttrRegex.find(attrs)?.groupValues?.get(1)?.trim()?.lowercase()
      if (lang == null || lang == "en") {
        if (labelType != "number" && defaultLabel.isEmpty()) {
          defaultLabel = text
        } else if (fallbackLabel.isEmpty()) {
          fallbackLabel = text
        }
      } else if (labelType != "number" && lang !in translations) {
        translations[lang] = text
      }
    }
    return (defaultLabel.ifEmpty { fallbackLabel }) to translations
  }

  internal fun parseCodeLists(xml: String): Map<String, List<EditorChoice>> = buildMap {
    listRegex.findAll(xml).forEach { match ->
      val listName = match.groupValues[1].trim()
      val listBody = match.groupValues[2]
      val choices =
        itemRegex
          .findAll(listBody)
          .mapNotNull { itemMatch ->
            val itemBody = itemMatch.groupValues[1]
            val code = codeRegex.find(itemBody)?.groupValues?.get(1)?.trim().orEmpty()
            val (label, translations) = parseLabels(itemBody)
            if (code.isBlank() && label.isBlank()) {
              null
            } else {
              EditorChoice(
                value = code.ifBlank { label },
                label = label.ifBlank { code },
                code = code,
                labelTranslations = translations,
              )
            }
          }
          .toList()
      if (choices.isNotEmpty()) {
        put(listName, choices)
      }
    }
  }
}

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
package org.openforis.collectone.web.ui.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IsoLanguagesTest {

  @Test
  fun all_containsExactIso639CatalogSortedByName() {
    assertEquals(7927, IsoLanguages.all.size)
    assertEquals(7927, IsoLanguages.all.map { it.id }.toSet().size)
    assertEquals(184, IsoLanguages.all.count { it.part1.isNotEmpty() })
    assertTrue(
      IsoLanguages.all.all { lang ->
        lang.id.length == 3 &&
          (lang.part1.isEmpty() || lang.part1.length == 2) &&
          lang.name.isNotBlank()
      }
    )
    val namesLower = IsoLanguages.all.map { it.name.lowercase() }
    assertEquals(namesLower.sorted(), namesLower)
  }

  @Test
  fun findByCode_resolvesPart1Part3BoundaryAndAccentedEntries() {
    val english = assertNotNull(IsoLanguages.findByCode("en"))
    assertEquals(IsoLanguage(id = "eng", part1 = "en", name = "English"), english)
    assertEquals(english, IsoLanguages.findByCode(" ENG "))

    val swahili = assertNotNull(IsoLanguages.findByCode("sw"))
    assertEquals("swa", swahili.id)
    assertEquals("Swahili (macrolanguage)", swahili.name)

    // Verify entries across former chunk boundaries are intact and distinct.
    assertEquals("Harsusi", IsoLanguages.findByCode("hss")?.name)
    assertEquals("Hoti", IsoLanguages.findByCode("hti")?.name)
    assertEquals("Old Korean (3rd-9th cent.)", IsoLanguages.findByCode("oko")?.name)
    assertEquals("Kirike", IsoLanguages.findByCode("okr")?.name)
    assertEquals("Kwerba Mamberamo", IsoLanguages.findByCode("xwr")?.name)
    assertEquals("Wotjobaluk", IsoLanguages.findByCode("xwt")?.name)

    // Verify Unicode/accented names survive TSV -> Kotlin code generation intact.
    assertEquals("Arbëreshë Albanian", IsoLanguages.findByCode("aae")?.name)
    assertEquals("Zuojiang Zhuang", IsoLanguages.findByCode("zzj")?.name)

    assertNull(IsoLanguages.findByCode("not_a_code"))
  }

  @Test
  fun search_ranksExactCodeFirstAndRespectsLimit() {
    assertEquals(20, IsoLanguages.search("", limit = 20).size)

    val spanish = IsoLanguages.search("es", limit = 10)
    assertTrue(spanish.isNotEmpty())
    assertEquals("spa", spanish.first().id)

    val byName = IsoLanguages.search("Swahili", limit = 10)
    assertTrue(byName.any { it.id == "swa" })
  }
}

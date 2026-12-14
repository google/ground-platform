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

class IsoLanguagesSearchTest {

  @Test
  fun isoLanguages_findByCodeAndSearchSupportPart1Part3AndNameQueries() {
    val english = assertNotNull(IsoLanguages.findByCode("en"))
    assertEquals("eng", english.id)
    assertEquals("en", english.part1)
    assertEquals("en", english.code)
    assertEquals("English (en / eng)", english.label)
    assertEquals(english, IsoLanguages.findByCode("ENG"))
    assertNull(IsoLanguages.findByCode("zzz_nonexistent"))

    val acholi = assertNotNull(IsoLanguages.findByCode("ach"))
    assertEquals("ach", acholi.code)
    assertEquals("Acoli (ach)", acholi.label)

    val defaultList = IsoLanguages.search("", limit = 10)
    assertEquals(10, defaultList.size)

    val swahiliMatches = IsoLanguages.search("sw", limit = 15)
    assertTrue(swahiliMatches.isNotEmpty())
    assertEquals("sw", swahiliMatches.first().part1)

    val nameMatches = IsoLanguages.search("kikuyu", limit = 10)
    assertTrue(nameMatches.any { it.id == "kik" })
  }
}

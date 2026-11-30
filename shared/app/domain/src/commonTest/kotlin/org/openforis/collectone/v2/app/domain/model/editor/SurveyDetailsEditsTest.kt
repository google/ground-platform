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
package org.openforis.collectone.v2.app.domain.model.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class SurveyDetailsEditsTest {
  private val details =
    SurveyDetails(
      surveyId = "survey",
      title = "Survey",
      description = "",
      supportedLanguages = listOf("en", "sw"),
    )

  @Test
  fun withSupportedLanguage_normalizesTheCode_andTheFirstLanguageBecomesTheDefault() {
    val none = details.copy(supportedLanguages = emptyList(), defaultLanguage = "")

    assertEquals(listOf("en", "sw", "fr"), details.withSupportedLanguage(" FR ").supportedLanguages)
    assertEquals(details.supportedLanguages, details.withSupportedLanguage("sw").supportedLanguages)
    assertEquals("fr", none.withSupportedLanguage("fr").defaultLanguage)
    assertEquals(
      "en",
      details.copy(defaultLanguage = "en").withSupportedLanguage("fr").defaultLanguage,
    )
    assertSame(details, details.withSupportedLanguage("  "))
  }

  @Test
  fun withoutSupportedLanguage_passesTheDefaultToTheFirstRemainingLanguage() {
    val withDefault = details.copy(defaultLanguage = "en")

    val removedDefault = withDefault.withoutSupportedLanguage("EN")
    val removedOther = withDefault.withoutSupportedLanguage("sw")
    val removedLast = removedDefault.withoutSupportedLanguage("sw")

    assertEquals(listOf("sw"), removedDefault.supportedLanguages)
    assertEquals("sw", removedDefault.defaultLanguage)
    assertEquals(listOf("en"), removedOther.supportedLanguages)
    assertEquals("en", removedOther.defaultLanguage)
    assertEquals(emptyList(), removedLast.supportedLanguages)
    assertEquals("", removedLast.defaultLanguage)
  }

  @Test
  fun withDefaultLanguage_addsTheLanguageWhenItIsNotSupportedYet() {
    val supported = details.withDefaultLanguage(" SW")
    val added = details.withDefaultLanguage("pt")

    assertEquals("sw", supported.defaultLanguage)
    assertEquals(details.supportedLanguages, supported.supportedLanguages)
    assertEquals("pt", added.defaultLanguage)
    assertEquals(listOf("en", "sw", "pt"), added.supportedLanguages)
    assertSame(details, details.withDefaultLanguage(""))
  }

  @Test
  fun purposesAndPrograms_toggleAndAreListedOnce() {
    val toggled = details.withPurposeToggled("pack").withProgramToggled("program")

    assertEquals(listOf("pack"), toggled.purposeIds)
    assertEquals(listOf("program"), toggled.programIds)
    assertEquals(details, toggled.withPurposeToggled("pack").withProgramToggled("program"))
    val added = toggled.withPurpose("pack", listOf("program", "other"))
    assertEquals(listOf("pack"), added.purposeIds)
    assertEquals(listOf("program", "other"), added.programIds)
  }

  @Test
  fun collaborators_changeRoleAndAreRemovedByEmail() {
    val sharing =
      SharingSettings(
        ownerEmail = "owner@example.org",
        collaborators =
          listOf(
            Collaborator("a@example.org", CollaboratorRole.DATA_COLLECTOR),
            Collaborator("b@example.org", CollaboratorRole.DATA_COLLECTOR),
          ),
      )

    val promoted = sharing.withCollaboratorRole("b@example.org", CollaboratorRole.SURVEY_ORGANIZER)
    val removed = sharing.withoutCollaborator("a@example.org")

    assertEquals(
      listOf(CollaboratorRole.DATA_COLLECTOR, CollaboratorRole.SURVEY_ORGANIZER),
      promoted.collaborators.map { it.role },
    )
    assertEquals(listOf("b@example.org"), removed.collaborators.map { it.email })
    assertEquals(sharing, sharing.withoutCollaborator("nobody@example.org"))
  }
}

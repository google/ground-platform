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
package org.openforis.collectone.v2.app.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.app.domain.model.library.ConceptDataType
import org.openforis.collectone.v2.app.domain.model.library.FormTemplate
import org.openforis.collectone.v2.app.domain.model.library.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.library.LibraryIds
import org.openforis.collectone.v2.app.domain.model.library.LibraryText
import org.openforis.collectone.v2.app.domain.model.library.LocalizedText
import org.openforis.collectone.v2.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.v2.app.domain.model.library.PurposePack
import org.openforis.collectone.v2.app.domain.model.library.StarterTemplate

class LibraryModelsTest {
  private val global = Organization.ALL_USERS_ID

  private fun concept(id: String, owner: String) =
    LibraryConcept(id, owner, LocalizedText.en(id), ConceptDataType.TEXT)

  @Test
  fun localizedText_fallsBackToBaseLanguageThenEnglishThenAny() {
    val text = LocalizedText.of("en" to "Coffee", "es" to "Café", "vi" to "")
    assertEquals("Café", text.get("es"))
    assertEquals("Café", text.get("es-MX"))
    assertEquals("Coffee", text.get("sw"))
    assertEquals("Coffee", text.get("vi")) // Blank translations are skipped.
    assertEquals("Kahawa", LocalizedText(mapOf("sw" to "Kahawa")).get("fr"))
    assertEquals("", LocalizedText().text)
    assertTrue(LocalizedText().isBlank)
    assertEquals(mapOf("en" to "Coffee", "es" to "Café"), text.values)
  }

  @Test
  fun localizedText_with_setsOrRemovesALanguage() {
    val text = LocalizedText.en("Coffee").with("fr", "Café")
    assertEquals(mapOf("en" to "Coffee", "fr" to "Café"), text.values)
    assertEquals(mapOf("en" to "Coffee"), text.with("fr", " ").values)
  }

  @Test
  fun ids_globalAndOrganizationFormats() {
    assertTrue(LibraryIds.isValidGlobalConceptId("eudr.commodity"))
    assertTrue(LibraryIds.isValidGlobalConceptId("core.area_ha"))
    assertFalse(LibraryIds.isValidGlobalConceptId("commodity"))
    assertFalse(LibraryIds.isValidGlobalConceptId("eudr.commodity.extra"))
    assertFalse(LibraryIds.isValidGlobalConceptId("org.commodity"))
    assertFalse(LibraryIds.isValidGlobalConceptId("EUDR.commodity"))
    assertFalse(LibraryIds.isValidGlobalConceptId("eudr.1commodity"))

    assertTrue(LibraryIds.isValidGlobalEntryId("eudr_due_diligence"))
    assertFalse(LibraryIds.isValidGlobalEntryId("eudr.due_diligence"))
    assertFalse(LibraryIds.isValidGlobalEntryId("org"))

    val id = LibraryIds.organizationEntryId("org-kenya", "cherry_kg")
    assertEquals("org.org-kenya.cherry_kg", id)
    assertTrue(LibraryIds.isValidOrganizationEntryId(id, "org-kenya"))
    assertFalse(LibraryIds.isValidOrganizationEntryId(id, "org-other"))
    assertFalse(LibraryIds.isValidOrganizationEntryId("org.org-kenya.Bad-Name", "org-kenya"))
    assertFalse(LibraryIds.isValidOrganizationEntryId("org.org-kenya.", "org-kenya"))

    assertEquals("org-kenya", LibraryIds.organizationIdOf(id))
    assertNull(LibraryIds.organizationIdOf("eudr.commodity"))
    assertEquals("cherry_kg", LibraryIds.nameOf(id))
    assertEquals("eudr", LibraryIds.vocabularyOf("eudr.commodity"))
    assertNull(LibraryIds.vocabularyOf(id))
    assertTrue(LibraryIds.isGlobalId("eudr.commodity"))
    assertFalse(LibraryIds.isGlobalId(id))
    assertTrue(LibraryIds.isGlobalLibrary(global))
    assertFalse(LibraryIds.isGlobalLibrary("org-kenya"))
  }

  @Test
  fun ids_errorsDependOnTheOwningLibrary() {
    assertNull(LibraryIds.conceptIdError("eudr.commodity", global))
    assertNotNull(LibraryIds.conceptIdError("org.org-kenya.x", global))
    assertNull(LibraryIds.conceptIdError("org.org-kenya.x", "org-kenya"))
    // No shadowing: an organization can't define a global-looking ID.
    assertNotNull(LibraryIds.conceptIdError("eudr.commodity", "org-kenya"))
    assertNull(LibraryIds.entryIdError("eudr_plots", global))
    assertNotNull(LibraryIds.entryIdError("eudr_plots", "org-kenya"))
    assertNull(LibraryIds.entryIdError("org.org-kenya.plots", "org-kenya"))
  }

  @Test
  fun nameFrom_slugifiesFoldedText() {
    assertEquals("cherry_delivered_kg", LibraryIds.nameFrom("Cherry delivered (kg)"))
    assertEquals("cay_trong", LibraryIds.nameFrom("Cây trồng"))
    assertEquals("n_4ha_plots", LibraryIds.nameFrom("4ha plots"))
    assertEquals("entry", LibraryIds.nameFrom("  ¿?  "))
    assertEquals("", LibraryIds.nameFrom("", fallback = ""))
  }

  @Test
  fun integrityError_enforcesOwnershipPrefixesAndUniqueness() {
    val org = "org-kenya"
    val ok = OrganizationLibrary(org, concepts = listOf(concept("org.org-kenya.a", org)))
    assertNull(ok.integrityError())
    assertNotNull(
      OrganizationLibrary(org, concepts = listOf(concept("org.org-kenya.a", "org-other")))
        .integrityError()
    )
    assertNotNull(
      OrganizationLibrary(org, concepts = listOf(concept("eudr.commodity", org))).integrityError()
    )
    assertNotNull(
      OrganizationLibrary(
          org,
          concepts = listOf(concept("org.org-kenya.a", org), concept("org.org-kenya.a", org)),
        )
        .integrityError()
    )
    // Templates and packs share the hidden-ID namespace, so their IDs can't collide.
    val template =
      FormTemplate("same", global, LocalizedText.en("T"), EditorForm("same", "T", emptyList()))
    val pack = PurposePack("same", global, LocalizedText.en("P"))
    assertNotNull(
      OrganizationLibrary(global, formTemplates = listOf(template), purposePacks = listOf(pack))
        .integrityError()
    )
    assertNull(OrganizationLibrary(global, formTemplates = listOf(template)).integrityError())
  }

  @Test
  fun conceptDataType_compatibility() {
    assertTrue(ConceptDataType.DECIMAL.isCompatibleWith(EditorQuestionType.NUMBER))
    assertTrue(ConceptDataType.INTEGER.isCompatibleWith(EditorQuestionType.NUMBER))
    assertTrue(
      ConceptDataType.INTEGER.isCompatibleWith(
        EditorQuestion("q1", "count", EditorQuestionType.NUMBER, "Count", decimalPlaces = 0)
      )
    )
    assertFalse(
      ConceptDataType.INTEGER.isCompatibleWith(
        EditorQuestion("q1", "area", EditorQuestionType.NUMBER, "Area", decimalPlaces = 2)
      )
    )
    assertTrue(ConceptDataType.TEXT.isCompatibleWith(EditorQuestionType.LONG_TEXT))
    assertTrue(ConceptDataType.MEDIA.isCompatibleWith(EditorQuestionType.PHOTO))
    assertFalse(ConceptDataType.SELECT_ONE.isCompatibleWith(EditorQuestionType.TEXT))
    assertTrue(ConceptDataType.SELECT_MULTIPLE.hasCodeList)
    assertFalse(ConceptDataType.TEXT.hasCodeList)
    // Notes never link to concepts.
    assertTrue(ConceptDataType.entries.none { it.isCompatibleWith(EditorQuestionType.NOTE) })
  }

  @Test
  fun libraryText_foldsAccentsAndTokenizes() {
    assertEquals("cay trong", LibraryText.fold("Cây trồng"))
    assertEquals("cafe", LibraryText.fold("CAFÉ"))
    assertEquals("dau tuong", LibraryText.fold("Đậu tương"))
    assertEquals("strasse oeuvre", LibraryText.fold("Straße Œuvre"))
    assertEquals("cafe", LibraryText.fold("cafe\u0301")) // Decomposed accent.
    assertEquals(listOf("area", "ha"), LibraryText.tokens("Area (ha)"))
    assertEquals(listOf("ng", "ombe"), LibraryText.tokens("Ng'ombe"))
    assertEquals(emptyList(), LibraryText.tokens("  -  "))
  }

  @Test
  fun libraryText_editDistance() {
    assertEquals(0, LibraryText.editDistance("coffee", "coffee"))
    assertEquals(1, LibraryText.editDistance("cofee", "coffee"))
    assertEquals(1, LibraryText.editDistance("ocffee", "coffee")) // Transposition.
    assertEquals(2, LibraryText.editDistance("comodty", "commodity"))
    assertEquals(3, LibraryText.editDistance("abc", "xyz"))
    assertEquals(3, LibraryText.editDistance("abcdef", "uvwxyz", max = 2)) // Capped at max + 1.
    assertEquals(3, LibraryText.editDistance("", "abc"))
  }

  @Test
  fun purposePack_starterTemplates_pickTemplatesAndProfiles_withADefault() {
    val pack =
      PurposePack(
        id = "eudr_due_diligence",
        organizationId = Organization.ALL_USERS_ID,
        title = LocalizedText.en("Deforestation compliance"),
        formTemplateIds = listOf("eudr_plot_registration"),
        exportProfileIds = listOf("eudr_geojson"),
        programIds = listOf("eudr", "uk_frc", "fairtrade"),
        starterTemplates =
          listOf(
            StarterTemplate(
              "eudr",
              LocalizedText.en("EUDR"),
              formTemplateIds = listOf("eudr_plot_registration"),
              exportProfileIds = listOf("eudr_geojson"),
              programIds = listOf("eudr"),
            ),
            StarterTemplate(
              "uk_frc",
              LocalizedText.en("UK FRC"),
              formTemplateIds = listOf("uk_frc_plot_registration"),
              programIds = listOf("uk_frc"),
            ),
          ),
      )
    assertEquals(listOf("uk_frc_plot_registration"), pack.formTemplateIdsFor("uk_frc"))
    // Export profiles follow the starter templates whose forms the survey uses: UK FRC's (none),
    // both, or the default's when it uses none.
    assertEquals(emptyList(), pack.exportProfileIdsFor(setOf("uk_frc_plot_registration")))
    assertEquals(
      listOf("eudr_geojson"),
      pack.exportProfileIdsFor(setOf("uk_frc_plot_registration", "eudr_plot_registration")),
    )
    assertEquals(listOf("eudr_geojson"), pack.exportProfileIdsFor(emptySet()))
    // Unknown or blank IDs use the first starter template.
    assertEquals("eudr", pack.defaultStarterTemplate.id)
    assertEquals(listOf("eudr_plot_registration"), pack.formTemplateIdsFor(""))

    // Without starter templates, the pack's own lists form a default one presetting a sole program.
    val single = pack.copy(starterTemplates = emptyList(), programIds = listOf("art_trees"))
    val default = single.effectiveStarterTemplates.single()
    assertEquals(PurposePack.DEFAULT_STARTER_TEMPLATE_ID, default.id)
    assertEquals(listOf("eudr_plot_registration"), default.formTemplateIds)
    assertEquals(listOf("art_trees"), default.programIds)
    assertEquals(
      emptyList(),
      pack.copy(starterTemplates = emptyList()).defaultStarterTemplate.programIds,
    )
  }
}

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
package org.openforis.collectone.web.ui.organization

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.library.ConceptDataType
import org.openforis.collectone.app.domain.model.library.ConceptLink
import org.openforis.collectone.app.domain.model.library.FormTemplate
import org.openforis.collectone.app.domain.model.library.ImpactPillar
import org.openforis.collectone.app.domain.model.library.LibraryConcept
import org.openforis.collectone.app.domain.model.library.LibraryIds
import org.openforis.collectone.app.domain.model.library.LibraryStatus
import org.openforis.collectone.app.domain.model.library.LocalizedText
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_error_enter_title
import org.openforis.collectone.web.ui.text.organizationMessage

/** The organization page's library tabs (Dictionary, Templates, and Purposes). */
class OrganizationLibraryViewModelTest {
  @Test
  fun library_ofAnOrganization_listsItsEntriesFirst_andGlobalOnesReadOnly() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(f.kfs.id)
    val library = f.library
    assertEquals(f.kfs.id, library.organizationId)
    assertFalse(library.isGlobalLibrary)
    assertTrue(library.canEdit)
    assertEquals(
      listOf(
        "org.00000013-31cc-5c95-90ea-379f624a5c72.cherry_delivery_kg",
        "org.00000013-31cc-5c95-90ea-379f624a5c72.shade_tree_count",
      ),
      library.organizationConcepts.map { it.entry.id },
    )
    assertTrue(library.organizationConcepts.all { it.canEdit && !it.isGlobal })
    assertTrue(library.globalConcepts.isNotEmpty())
    assertTrue(library.globalConcepts.all { it.isGlobal && !it.canEdit && !it.canHide })
    assertEquals(library.concepts.size, library.totalConceptCount)
    // Global templates and packs can be hidden (not edited) by this organization's Managers.
    val globalTemplate = library.formTemplates.first { it.isGlobal }
    assertTrue(globalTemplate.canHide && !globalTemplate.canEdit && !globalTemplate.isHidden)
    assertEquals(
      "org.00000013-31cc-5c95-90ea-379f624a5c72.coop_member_plot_audit",
      library.formTemplates.first().entry.id,
    )
    assertEquals(
      "Coop member plot audit",
      library.templateTitles[library.formTemplates.first().entry.id],
    )
  }

  @Test
  fun library_ofAllUsers_isTheEditableGlobalLibrary_forPlatformAdminsOnly() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(Organization.ALL_USERS_ID)
    val library = f.library
    assertTrue(library.isGlobalLibrary)
    assertTrue(library.canEdit) // The signed-in demo user is an "All users" Manager.
    assertTrue(library.globalConcepts.isEmpty())
    assertTrue(library.organizationConcepts.all { it.isGlobal && it.canEdit })
    assertTrue(library.formTemplates.all { it.canEdit && !it.canHide })
    assertEquals("eudr.commodity", library.newConceptId("commodity", "eudr"))
  }

  @Test
  fun library_isReadOnlyForNonManagers() {
    val f = OrganizationTestFixture()
    val mekong = SampleOrganizationsData.MEKONG_MANGROVE_ALLIANCE
    f.viewModel.openOrganization(mekong)
    val library = f.library
    assertFalse(library.canEdit)
    assertTrue(library.formTemplates.none { it.canEdit || it.canHide })
    assertNotNull(
      f.libraryViewModel.updateTemplateDetails(mekong, "eudr_plot_registration", "Mine", "")
    )
    f.libraryViewModel.setGlobalEntryHidden(mekong, "eudr_plot_registration", true)
    assertTrue(f.library.formTemplates.none { it.isHidden })
  }

  @Test
  fun dictionaryQuery_filtersConceptsAcrossLanguages() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(f.kfs.id)
    f.libraryViewModel.setDictionaryQuery("cultivo")
    assertEquals("eudr.commodity", f.library.concepts.first().entry.id)
    assertTrue(f.library.concepts.size < f.library.totalConceptCount)
    f.libraryViewModel.setDictionaryQuery("coffee cherry")
    assertEquals(
      "org.00000013-31cc-5c95-90ea-379f624a5c72.cherry_delivery_kg",
      f.library.concepts.first().entry.id,
    )
    f.libraryViewModel.setDictionaryQuery("")
    assertEquals(f.library.totalConceptCount, f.library.concepts.size)
  }

  @Test
  fun saveConcept_validatesThenStoresIt_andDeleteOnlyRemovesDrafts() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(f.kfs.id)
    val id = f.library.newConceptId(f.library.suggestedName("Drying days"))
    assertEquals("org.00000013-31cc-5c95-90ea-379f624a5c72.drying_days", id)
    val concept =
      LibraryConcept(id, f.kfs.id, LocalizedText.en("Drying days"), ConceptDataType.INTEGER)
    assertNotNull(
      f.libraryViewModel.saveConcept(concept.copy(label = LocalizedText()), isNew = true)
    )
    assertNotNull(
      f.libraryViewModel.saveConcept(concept.copy(id = "core.drying_days"), isNew = true)
    )
    assertNull(f.libraryViewModel.saveConcept(concept, isNew = true))
    assertTrue(f.library.organizationConcepts.any { it.entry.id == id })

    assertNotNull(
      f.libraryViewModel.deleteConcept(
        f.kfs.id,
        "org.00000013-31cc-5c95-90ea-379f624a5c72.cherry_delivery_kg",
      )
    )
    assertNull(f.libraryViewModel.deleteConcept(f.kfs.id, id))
    assertTrue(f.library.organizationConcepts.none { it.entry.id == id })
  }

  @Test
  fun hidingAGlobalTemplate_marksItHidden_andCanBeUndone() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(f.kfs.id)
    f.libraryViewModel.setGlobalEntryHidden(f.kfs.id, "ferm_monitoring_wave", true)
    assertTrue(f.library.formTemplates.first { it.entry.id == "ferm_monitoring_wave" }.isHidden)
    f.libraryViewModel.setGlobalEntryHidden(f.kfs.id, "ferm_monitoring_wave", false)
    assertFalse(f.library.formTemplates.first { it.entry.id == "ferm_monitoring_wave" }.isHidden)
  }

  @Test
  fun renameAndDelete_organizationTemplatesAndPacks() {
    val f = OrganizationTestFixture()
    val templateId = "org.00000013-31cc-5c95-90ea-379f624a5c72.coop_member_plot_audit"
    val packId = "org.00000013-31cc-5c95-90ea-379f624a5c72.coop_certification_audit"
    f.viewModel.openOrganization(f.kfs.id)
    assertEquals(
      organizationMessage(Res.string.org_error_enter_title),
      f.libraryViewModel.updateTemplateDetails(f.kfs.id, templateId, " ", ""),
    )
    assertNull(f.libraryViewModel.updateTemplateDetails(f.kfs.id, templateId, "Plot audit", ""))
    assertEquals("Plot audit", f.library.templateTitles[templateId])
    assertNull(f.libraryViewModel.updatePurposePack(f.kfs.id, packId, "Certification", "Yearly"))
    assertEquals(
      "Certification",
      f.library.purposePacks.first { it.entry.id == packId }.entry.title.text,
    )
    f.libraryViewModel.deleteTemplate(f.kfs.id, templateId)
    f.libraryViewModel.deletePurposePack(f.kfs.id, packId)
    assertTrue(f.library.formTemplates.none { it.entry.id == templateId })
    assertTrue(f.library.purposePacks.none { it.entry.id == packId })
  }

  @Test
  fun createTemplate_andSaveTemplateForm_storeTemplateAndConceptLinks() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(f.kfs.id)

    assertEquals(
      organizationMessage(Res.string.org_error_enter_title),
      f.libraryViewModel.createTemplate(f.kfs.id, "  ", ""),
    )
    assertNull(
      f.libraryViewModel.createTemplate(f.kfs.id, "Nursery Seedling Check", "Monthly count")
    )

    val createdId = "org.00000013-31cc-5c95-90ea-379f624a5c72.nursery_seedling_check"
    val createdRow = f.library.formTemplates.firstOrNull { it.entry.id == createdId }
    assertNotNull(createdRow)
    assertEquals("Nursery Seedling Check", createdRow.entry.title.text)
    assertEquals("Monthly count", createdRow.entry.description.text)

    val questions =
      listOf(
        EditorQuestion(
          key = "q_1",
          name = "q_1",
          label = "Shade tree count",
          type = EditorQuestionType.NUMBER,
          required = true,
          conceptLink =
            ConceptLink(
              conceptId = "org.00000013-31cc-5c95-90ea-379f624a5c72.shade_tree_count",
              version = 1,
            ),
        ),
        EditorQuestion(
          key = "q_2",
          name = "q_2",
          label = "Inspector notes",
          type = EditorQuestionType.TEXT,
          required = false,
        ),
      )

    val createdForm = createdRow.entry.form
    assertNotNull(
      f.libraryViewModel.saveTemplateForm(
        f.kfs.id,
        createdId,
        createdForm.copy(
          questions =
            listOf(
              EditorQuestion(
                key = "q_blank",
                name = "q_blank",
                type = EditorQuestionType.TEXT,
                label = "   ",
              )
            )
        ),
        description = "Monthly count",
        purposePackIds = emptyList(),
      )
    )
    assertNull(
      f.libraryViewModel.saveTemplateForm(
        f.kfs.id,
        createdId,
        createdForm.copy(questions = questions),
        description = "Monthly count",
        purposePackIds = emptyList(),
      )
    )

    val updatedTemplate = f.library.formTemplates.first { it.entry.id == createdId }.entry
    assertEquals(2, updatedTemplate.form.questions.size)
    assertEquals(1, updatedTemplate.linkedQuestionCount)
    assertEquals(
      "org.00000013-31cc-5c95-90ea-379f624a5c72.shade_tree_count",
      updatedTemplate.form.questions.first().conceptLink?.conceptId,
    )
  }

  @Test
  fun createPurposePack_andUpdatePurposePack_updatesImpactPillarAndTemplateIds() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(f.kfs.id)

    assertEquals(
      organizationMessage(Res.string.org_error_enter_title),
      f.libraryViewModel.createPurposePack(f.kfs.id, "  "),
    )
    assertNull(
      f.libraryViewModel.createPurposePack(
        organizationId = f.kfs.id,
        title = "Biodiversity Monitoring",
        description = "Species tracking",
        icon = "forest",
        pillar = ImpactPillar.MITIGATION,
        formTemplateIds = listOf("tpl-1", "tpl-2"),
      )
    )

    val packId = "org.${f.kfs.id}.biodiversity_monitoring"
    val created = f.library.purposePacks.firstOrNull { it.entry.id == packId }
    assertNotNull(created)
    assertEquals("Biodiversity Monitoring", created.entry.title.text)
    assertEquals("Species tracking", created.entry.description.text)
    assertEquals(ImpactPillar.MITIGATION, created.entry.pillar)
    assertEquals(listOf("tpl-1", "tpl-2"), created.entry.formTemplateIds)

    assertNull(
      f.libraryViewModel.updatePurposePack(
        organizationId = f.kfs.id,
        packId = packId,
        title = "Updated Biodiversity Monitoring",
        description = "Updated description",
        icon = "eco",
        pillar = ImpactPillar.ADAPTATION,
        status = LibraryStatus.STABLE,
        formTemplateIds = listOf("tpl-1", "tpl-3"),
      )
    )

    val updated = f.library.purposePacks.first { it.entry.id == packId }
    assertEquals("Updated Biodiversity Monitoring", updated.entry.title.text)
    assertEquals("Updated description", updated.entry.description.text)
    assertEquals(ImpactPillar.ADAPTATION, updated.entry.pillar)
    assertEquals(listOf("tpl-1", "tpl-3"), updated.entry.formTemplateIds)
  }

  @Test
  fun updateTemplateDetails_andSetTemplatePurposePacks_synchronizesPurposePacksBidirectionally() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(f.kfs.id)

    // Create a purpose pack
    assertNull(
      f.libraryViewModel.createPurposePack(
        organizationId = f.kfs.id,
        title = "Tree Health",
        description = "Health metrics",
        icon = "spa",
      )
    )
    val packId = "org.${f.kfs.id}.tree_health"

    // Create a template associated with this pack
    assertNull(
      f.libraryViewModel.createTemplate(
        organizationId = f.kfs.id,
        title = "Canopy Survey",
        description = "Canopy coverage",
        questions = emptyList(),
        purposePackIds = listOf(packId),
      )
    )
    val templateId = "org.${f.kfs.id}.canopy_survey"

    // Verify pack now contains the template
    val packWithTpl = f.library.purposePacks.first { it.entry.id == packId }
    assertTrue(templateId in packWithTpl.entry.formTemplateIds)

    // Update template details to disassociate from pack
    assertNull(
      f.libraryViewModel.updateTemplateDetails(
        organizationId = f.kfs.id,
        templateId = templateId,
        title = "Canopy Survey V2",
        description = "Updated canopy coverage",
        purposePackIds = emptyList(),
      )
    )

    val updatedTemplate = f.library.formTemplates.first { it.entry.id == templateId }.entry
    assertEquals("Canopy Survey V2", updatedTemplate.title.text)
    val packWithoutTpl = f.library.purposePacks.first { it.entry.id == packId }
    assertFalse(templateId in packWithoutTpl.entry.formTemplateIds)

    // Re-associate via setTemplatePurposePacks
    f.libraryViewModel.setTemplatePurposePacks(f.kfs.id, templateId, listOf(packId))
    val packReassociated = f.library.purposePacks.first { it.entry.id == packId }
    assertTrue(templateId in packReassociated.entry.formTemplateIds)
  }

  @Test
  fun saveTemplate_saveTemplateForm_andExcludeFromAggregates_validateAndPersist() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(f.kfs.id)

    f.viewModel.setExcludeFromPlatformAggregates(f.kfs.id, true)
    assertTrue(f.kfs.excludeFromPlatformAggregates)

    assertNull(
      f.libraryViewModel.createTemplate(
        organizationId = f.kfs.id,
        title = "Nursery Stock",
        description = "Seedling counts",
        questions = listOf(EditorQuestion("q1", "q1", EditorQuestionType.TEXT, "Species")),
      )
    )
    val templateId = "org.${f.kfs.id}.nursery_stock"
    val form = f.library.formTemplates.first { it.entry.id == templateId }.entry.form

    // Blank question label is rejected
    val blank = listOf(EditorQuestion("q1", "q1", EditorQuestionType.TEXT, "   "))
    assertNotNull(
      f.libraryViewModel.saveTemplateForm(
        f.kfs.id,
        templateId,
        form.copy(questions = blank),
        "Seedling counts",
        emptyList(),
      )
    )

    // Valid question list replaces existing questions
    val valid =
      listOf(
        EditorQuestion("q1", "q1", EditorQuestionType.TEXT, "Species"),
        EditorQuestion("q2", "q2", EditorQuestionType.NUMBER, "Count"),
      )
    assertNull(
      f.libraryViewModel.saveTemplateForm(
        f.kfs.id,
        templateId,
        form.copy(questions = valid),
        "Seedling counts",
        emptyList(),
      )
    )
    val updated = f.library.formTemplates.first { it.entry.id == templateId }.entry
    assertEquals(2, updated.form.questions.size)

    // Direct saveTemplate persists modified FormTemplate
    assertNull(
      f.libraryViewModel.saveTemplate(
        FormTemplate(
          id = "org.${f.kfs.id}.direct_saved",
          organizationId = f.kfs.id,
          title = LocalizedText.en("Direct Saved"),
          form =
            EditorForm(formId = "form-direct", title = "Direct Saved", questions = emptyList()),
        )
      )
    )
    assertTrue(f.library.formTemplates.any { it.entry.id == "org.${f.kfs.id}.direct_saved" })
  }

  @Test
  fun saveTemplateForm_createsAndEditsTemplates_fromTheFormEditor() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(f.kfs.id)
    assertNull(
      f.libraryViewModel.createPurposePack(
        organizationId = f.kfs.id,
        title = "Canopy",
        icon = "park",
      )
    )
    val packId = "org.${f.kfs.id}.canopy"
    val form =
      EditorForm(
        formId = "template",
        title = "",
        questions =
          listOf(
            EditorQuestion("q1", "crown", EditorQuestionType.POLYGON, "Crown"),
            EditorQuestion("q2", "tree_name", EditorQuestionType.TEXT, "Tree"),
          ),
      )

    // A title is needed.
    assertEquals(
      organizationMessage(Res.string.org_error_enter_title),
      f.libraryViewModel.saveTemplateForm(f.kfs.id, null, form, "", listOf(packId)),
    )
    assertNull(
      f.libraryViewModel.saveTemplateForm(
        f.kfs.id,
        null,
        form.copy(title = "Crown survey"),
        "Crowns",
        listOf(packId),
      )
    )
    val templateId = "org.${f.kfs.id}.crown_survey"
    val created = f.library.formTemplates.first { it.entry.id == templateId }.entry
    assertEquals("Crown survey", created.title.text)
    assertEquals("Crowns", created.description.text)
    assertEquals(listOf("crown", "tree_name"), created.form.questions.map { it.name })
    assertEquals(
      listOf(templateId),
      f.library.purposePacks.first { it.entry.id == packId }.entry.formTemplateIds,
    )

    // Edits replace its Form and can unlist it, keeping its ID.
    assertNull(
      f.libraryViewModel.saveTemplateForm(
        f.kfs.id,
        templateId,
        created.form.copy(title = "Crown audit", questions = created.form.questions.take(1)),
        "",
        emptyList(),
      )
    )
    val edited = f.library.formTemplates.first { it.entry.id == templateId }.entry
    assertEquals("Crown audit", edited.title.text)
    assertEquals(1, edited.form.questions.size)
    assertEquals(created.form.formId, edited.form.formId)
    assertTrue(
      f.library.purposePacks.first { it.entry.id == packId }.entry.formTemplateIds.isEmpty()
    )
  }

  @Test
  fun saveTemplateForm_isLimitedToManagers() {
    val f = OrganizationTestFixture()
    val mekong = SampleOrganizationsData.MEKONG_MANGROVE_ALLIANCE
    f.viewModel.openOrganization(mekong)
    assertNotNull(
      f.libraryViewModel.saveTemplateForm(
        mekong,
        null,
        EditorForm(formId = "t", title = "Mine", questions = emptyList()),
        "",
        emptyList(),
      )
    )
    assertTrue(f.library.formTemplates.none { it.entry.title.text == "Mine" })
  }

  @Test
  fun libraryUiState_exposesTheUnfilteredResolvedLibrary_andItsOwnPurposePacks() {
    val f = OrganizationTestFixture()
    f.viewModel.openOrganization(f.kfs.id)
    val total = f.library.resolvedLibrary.concepts.size
    f.libraryViewModel.setDictionaryQuery("zzzz-no-match")
    val library = f.library
    assertTrue(library.concepts.isEmpty())
    // The template editor still links to every concept of the library.
    assertEquals(total, library.resolvedLibrary.concepts.size)
    assertEquals(library.totalConceptCount, total)
    assertTrue(library.ownPurposePacks.none { LibraryIds.isGlobalId(it.id) })
  }
}

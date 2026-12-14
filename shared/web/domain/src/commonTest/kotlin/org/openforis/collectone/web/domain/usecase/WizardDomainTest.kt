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
package org.openforis.collectone.web.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.app.domain.model.QuotaCheckResult
import org.openforis.collectone.app.domain.model.QuotaLimitsConfig
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.EntityRow
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.PeerDataVisibility
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod

class WizardDomainTest {
  private val kfs = SampleOrganizationsData.KENYA_FOREST_SERVICE

  private fun fixedClock(iso: String = "2026-10-05T12:00:00Z") =
    object : Clock {
      override fun now(): Instant = Instant.parse(iso)
    }

  private fun simpleLayer(
    key: String = "d1",
    displayName: String = "",
    geometryType: GeometryType = GeometryType.POINT,
    rows: List<EntityRow> = emptyList(),
  ) =
    EntityDataset(
      key = key,
      kind = DatasetKind.MAP_LAYER,
      id = "sites",
      displayName = displayName,
      geometryType = geometryType,
      keyProperty = "id",
      labelProperty = "id",
      properties = listOf(EntityProperty("id", "ID")),
      rows = rows,
    )

  @Test
  fun wizardDraftEdits_handlesSharingAndInitialDraft() = runNow {
    val store = seededStore()
    val organizations = OrganizationRepositoryImpl(store).getOrganizations()
    val kenyaOrg = organizations.first { it.id == kfs }
    val defaultSharing = SharingSettings(ownerEmail = "maya@example.org")
    val orgSharing = WizardDraftEdits.organizationSharing(defaultSharing)
    assertEquals(SharingPolicy.ORGANIZATION, orgSharing.policy)
    assertEquals(PeerDataVisibility.ALL, orgSharing.peerDataVisibility)

    val baseDraft = SurveyEditorDraft.blank(surveyId = "s-1", title = "Placeholder")
    val initializedWithOrg = WizardDraftEdits.initialDraft(baseDraft, kenyaOrg)
    assertEquals("", initializedWithOrg.details.title)
    assertEquals("", initializedWithOrg.details.description)
    assertEquals(kenyaOrg.id, initializedWithOrg.details.organizationId)
    assertEquals(SharingPolicy.ORGANIZATION, initializedWithOrg.sharing.policy)

    val initializedNoOrg = WizardDraftEdits.initialDraft(baseDraft, null)
    assertNull(initializedNoOrg.details.organizationId)
    assertEquals(baseDraft.sharing.policy, initializedNoOrg.sharing.policy)
  }

  @Test
  fun wizardDraftEdits_transformsLayersAndForms() {
    val freeformLayer = simpleLayer(rows = listOf(EntityRow("r1", mapOf("id" to "1"))))

    val backToField =
      WizardDraftEdits.asFieldFreeformLayer(
        freeformLayer,
        surveyTitle = "  ",
        geometryType = GeometryType.LINE_STRING,
      )
    assertEquals("", backToField.displayName)
    assertEquals(GeometryType.LINE_STRING, backToField.geometryType)

    val titledBackToField =
      WizardDraftEdits.asFieldFreeformLayer(
        freeformLayer,
        surveyTitle = "Mau Forest Inventory",
        geometryType = GeometryType.POINT,
      )
    assertEquals("Mau Forest Inventory", titledBackToField.displayName)

    val formWithoutGeom =
      EditorForm("f1", "Form", listOf(EditorQuestion("q1", "notes", EditorQuestionType.TEXT, "N")))
    assertEquals(
      formWithoutGeom,
      WizardDraftEdits.withPrimaryGeometryType(formWithoutGeom, GeometryType.POLYGON),
    )

    val formWithGeom =
      EditorForm(
        "f1",
        "Form",
        listOf(
          EditorQuestion("q1", "loc", EditorQuestionType.LOCATION, "Loc"),
          EditorQuestion("q2", "notes", EditorQuestionType.TEXT, "Notes"),
        ),
      )
    assertEquals(
      EditorQuestionType.POLYGON,
      WizardDraftEdits.withPrimaryGeometryType(formWithGeom, GeometryType.POLYGON)
        .questions
        .first()
        .type,
    )
    assertEquals(
      EditorQuestionType.LINE,
      WizardDraftEdits.withPrimaryGeometryType(formWithGeom, GeometryType.LINE_STRING)
        .questions
        .first()
        .type,
    )
  }

  @Test
  fun wizardDraftEdits_buildsFinishedSurveyPreviewWithLocationFallbacks() = runNow {
    val store = seededStore()
    val kenyaOrg = OrganizationRepositoryImpl(store).getOrganizations().first { it.id == kfs }
    val freeformLayer = simpleLayer(rows = listOf(EntityRow("r1", mapOf("id" to "1"))))
    val baseDraft = SurveyEditorDraft.blank(surveyId = "s-1")
    val surveyPreview = SurveyRepositoryImpl(store).getSurveys().first()

    val finishedWithArea =
      WizardDraftEdits.finishedSurveyPreview(
        preview = surveyPreview,
        title = "Final title",
        description = "Final desc",
        organizationId = kfs,
        organization = kenyaOrg,
        savedDraft =
          baseDraft.copy(
            details =
              baseDraft.details.copy(
                surveyArea = SurveyArea("Mau Forest", listOf(listOf(LatLng(0.0, 35.0))))
              ),
            datasets = listOf(freeformLayer),
          ),
      )
    assertEquals("Mau Forest", finishedWithArea.location)
    assertEquals(1, finishedWithArea.entityCount)

    val finishedWithOrgCountry =
      WizardDraftEdits.finishedSurveyPreview(
        preview = surveyPreview,
        title = "Final title",
        description = "Final desc",
        organizationId = kfs,
        organization = kenyaOrg,
        savedDraft = baseDraft.copy(details = baseDraft.details.copy(surveyArea = null)),
      )
    assertEquals("Kenya", finishedWithOrgCountry.location)

    val finishedWithoutLocation =
      WizardDraftEdits.finishedSurveyPreview(
        preview = surveyPreview,
        title = "Final title",
        description = "Final desc",
        organizationId = null,
        organization = null,
        savedDraft = baseDraft.copy(details = baseDraft.details.copy(surveyArea = null)),
      )
    assertEquals(WizardDraftEdits.NO_SURVEY_AREA_LOCATION, finishedWithoutLocation.location)
  }

  @Test
  fun checkWizardSurveyQuota_enforcesOwnerAndDesignQuotas_andExemptsPlatformAdmins() = runNow {
    val store = seededStore()
    val organizations = OrganizationRepositoryImpl(store).getOrganizations()
    val surveys = SurveyRepositoryImpl(store).getSurveys()
    val useCase = CheckWizardSurveyQuotaUseCase()

    val constrainedOrg =
      organizations
        .first { it.id == kfs }
        .copy(quotaLimits = QuotaLimitsConfig(maxSurveysPerOwner = 1, maxFormsPerSurvey = 1))
    val orgList = organizations.map { if (it.id == kfs) constrainedOrg else it }

    val blank = SurveyEditorDraft.blank(surveyId = "working-survey")
    val draft = blank.copy(details = blank.details.copy(organizationId = kfs))
    val nonAdminOrgs = orgList.map { if (it.isSynthetic) it.copy(members = emptyList()) else it }
    val ownerExceeded =
      useCase(
        draft = draft,
        organizations = nonAdminOrgs,
        existingSurveys = surveys,
        signedInUserEmail = SampleOrganizationsData.SIGNED_IN_EMAIL,
        workingSurveyId = "working-survey",
      )
    assertIs<QuotaCheckResult.Exceeded>(ownerExceeded)

    val allowedForAdmin =
      useCase(
        draft = draft,
        organizations = orgList,
        existingSurveys = surveys,
        signedInUserEmail = SampleOrganizationsData.SIGNED_IN_EMAIL,
        workingSurveyId = "working-survey",
      )
    assertEquals(QuotaCheckResult.Allowed, allowedForAdmin)

    val twoFormsDraft =
      draft.copy(
        forms =
          listOf(
            SurveyEditorForm("f1", EditorForm("id1", "F1", emptyList())),
            SurveyEditorForm("f2", EditorForm("id2", "F2", emptyList())),
          )
      )
    val designExceeded =
      useCase(
        draft = twoFormsDraft,
        organizations = orgList,
        existingSurveys = surveys,
        signedInUserEmail = SampleOrganizationsData.SIGNED_IN_EMAIL,
        workingSurveyId = "working-survey",
      )
    assertIs<QuotaCheckResult.Exceeded>(designExceeded)
  }

  @Test
  fun findUnfinishedWizardSurvey_identifiesOrphanedDraftWithWorkingCopyAndNoForms() = runNow {
    val store = seededStore()
    val surveysRepo = SurveyRepositoryImpl(store)
    val editorRepo = SurveyEditorRepositoryImpl(store)
    val useCase = FindUnfinishedWizardSurveyUseCase(editorRepo)
    val owner = SampleOrganizationsData.SIGNED_IN_EMAIL

    assertNull(useCase(surveysRepo.getSurveys(), owner))

    val draftSurvey =
      surveysRepo.getSurveys().first { it.ownerEmail.equals(owner, ignoreCase = true) }
    surveysRepo.setSurveyState(draftSurvey.id, SurveyLifecycleState.DRAFT, null)
    val saved = editorRepo.getDraft(draftSurvey.id)
    val withoutForms = saved.copy(forms = emptyList())
    editorRepo.saveDraft(draftSurvey.id, withoutForms)
    editorRepo.autosaveDraft(
      draftSurvey.id,
      withoutForms.copy(details = withoutForms.details.copy(description = "In progress")),
    )

    // A titled draft with unsaved Survey editor edits wasn't made by the wizard.
    assertNull(useCase(surveysRepo.getSurveys(), owner))

    // The wizard's survey keeps the default title until the wizard finishes.
    surveysRepo.updateSurvey(draftSurvey.id) { it.copy(title = CreateSurveyUseCase.DEFAULT_TITLE) }
    val found = useCase(surveysRepo.getSurveys(), owner)
    assertNotNull(found)
    assertEquals(draftSurvey.id, found.survey.id)
    assertEquals("In progress", found.workingCopy.details.description)

    editorRepo.saveDraft(draftSurvey.id, saved)
    assertNull(useCase(surveysRepo.getSurveys(), owner))
  }

  @Test
  fun configureWizardSurveyDraft_copiesStructureAndSynchronizesModes() {
    val useCase = ConfigureWizardSurveyDraftUseCase()

    val baseSource = SurveyEditorDraft.blank(surveyId = "src", title = "Source")
    val sourceDraft =
      baseSource.copy(
        details =
          baseSource.details.copy(
            defaultLanguage = "fr",
            supportedLanguages = listOf("fr", "en"),
          ),
        forms = listOf(SurveyEditorForm("f1", EditorForm("fid-1", "Form 1", emptyList()))),
        datasets = listOf(simpleLayer(rows = listOf(EntityRow("r1", mapOf("id" to "1"))))),
        nextKeyId = 120,
      )
    val copied =
      useCase.copyStructureFromSource(SurveyEditorDraft.blank(surveyId = "target"), sourceDraft)
    assertEquals("fr", copied.details.defaultLanguage)
    assertTrue(copied.datasets.single().rows.isEmpty())
    assertEquals(130, copied.nextKeyId)

    val importSync =
      useCase.synchronizePrimaryLayerAndForms(
        current = SurveyEditorDraft.blank(surveyId = "s-vis"),
        startMethod = WizardStartMethod.FROM_SCRATCH,
        mapFeatureSource = WizardMapFeatureSource.IMPORT_FILE,
        isGeometryTypeOverridden = false,
      )
    val importLayer = importSync.datasets.single()
    assertEquals("Site assessment", importSync.forms.single().form.title)
    assertEquals(SaveToMode.UPDATE, importSync.forms.single().form.saveTo.mode)

    val freeformSync =
      useCase.synchronizePrimaryLayerAndForms(
        current =
          importSync.copy(
            forms = emptyList(),
            datasets = listOf(importLayer.copy(geometryType = GeometryType.LINE_STRING)),
          ),
        startMethod = WizardStartMethod.FROM_SCRATCH,
        mapFeatureSource = WizardMapFeatureSource.FIELD_FREEFORM,
        isGeometryTypeOverridden = true,
      )
    val lineForm = freeformSync.forms.single().form
    assertEquals(EditorQuestionType.LINE, lineForm.questions.first().type)
    assertEquals(GeometryCapture.GPS_OR_MAP, lineForm.questions.first().capture)
    assertEquals(SaveToMode.CREATE, lineForm.saveTo.mode)
  }

  @Test
  fun configureWizardSurveyDraft_preservesCustomizedGeometryCapture() {
    val useCase = ConfigureWizardSurveyDraftUseCase()

    val seeded =
      useCase.synchronizePrimaryLayerAndForms(
        current = SurveyEditorDraft.blank(surveyId = "s-custom"),
        startMethod = WizardStartMethod.FROM_SCRATCH,
        mapFeatureSource = WizardMapFeatureSource.FIELD_FREEFORM,
        isGeometryTypeOverridden = false,
      )
    val customizedForms =
      seeded.forms.map { entry ->
        entry.copy(
          form =
            entry.form.copy(
              questions =
                entry.form.questions.map { q ->
                  if (q.type.isGeometry) q.copy(capture = GeometryCapture.GPS_ONLY) else q
                }
            )
        )
      }
    val resynced =
      useCase.synchronizePrimaryLayerAndForms(
        current = seeded.copy(forms = customizedForms),
        startMethod = WizardStartMethod.FROM_SCRATCH,
        mapFeatureSource = WizardMapFeatureSource.FIELD_FREEFORM,
        isGeometryTypeOverridden = false,
      )
    val preservedForm = resynced.forms.single().form
    assertEquals(GeometryCapture.GPS_ONLY, preservedForm.questions.first().capture)
  }

  @Test
  fun surveyLifecycleUseCase_transitionsStates() = runNow {
    val store = seededStore()
    val surveysRepo = SurveyRepositoryImpl(store)
    val clock = fixedClock("2026-10-05T12:00:00Z")
    val lifecycle = SurveyLifecycleUseCase(surveysRepo, clock)

    val publishedId =
      surveysRepo.getSurveys().first { it.state == SurveyLifecycleState.PUBLISHED }.id
    lifecycle.setState("missing-id", SurveyLifecycleState.CLOSED)
    lifecycle.setState(publishedId, SurveyLifecycleState.PUBLISHED)

    lifecycle.setState(publishedId, SurveyLifecycleState.CLOSED)
    val closedSurvey = surveysRepo.getSurveys().first { it.id == publishedId }
    assertEquals(SurveyLifecycleState.CLOSED, closedSurvey.state)
    assertEquals("2026-10-05T12:00:00Z", closedSurvey.closedAt)

    lifecycle.setState(publishedId, SurveyLifecycleState.ARCHIVED)
    assertEquals(
      "2026-10-05T12:00:00Z",
      surveysRepo.getSurveys().first { it.id == publishedId }.closedAt,
    )

    lifecycle.setState(publishedId, SurveyLifecycleState.PUBLISHED)
    assertNull(surveysRepo.getSurveys().first { it.id == publishedId }.closedAt)
  }
}

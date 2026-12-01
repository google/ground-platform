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
package org.openforis.collectone.v2.web.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.openforis.collectone.v2.app.data.datasource.local.store.runNow
import org.openforis.collectone.v2.app.data.datasource.local.store.seededStore
import org.openforis.collectone.v2.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.LibraryRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.LocalStoreTransactionRunner
import org.openforis.collectone.v2.app.data.repository.OrganizationRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.SurveyEditorRepositoryImpl
import org.openforis.collectone.v2.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.v2.app.data.seed.SampleOrganizationsData
import org.openforis.collectone.v2.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.v2.app.domain.importer.ImportedForm
import org.openforis.collectone.v2.app.domain.importer.idm.CollectEarthProjectImport
import org.openforis.collectone.v2.app.domain.model.FormAvailability
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.app.domain.model.editor.PeerDataVisibility
import org.openforis.collectone.v2.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.v2.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.v2.app.domain.model.editor.SubPlotMode
import org.openforis.collectone.v2.app.domain.model.editor.TemplateOrigin
import org.openforis.collectone.v2.app.domain.model.editor.plotreview.PlotReviewWorkflow
import org.openforis.collectone.v2.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.v2.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.v2.web.domain.model.editor.SamplePlotLayers
import org.openforis.collectone.v2.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.v2.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.v2.web.domain.model.editor.WizardDraftEdits
import org.openforis.collectone.v2.web.domain.model.editor.WizardMapFeatureSource

/** The rules and use cases behind the steps of the Survey Creation Wizard. */
class WizardStepRulesTest {
  private val store = seededStore()
  private val surveys = SurveyRepositoryImpl(store)
  private val editor = SurveyEditorRepositoryImpl(store)
  private val organizations = OrganizationRepositoryImpl(store)
  private val libraries = LibraryRepositoryImpl(store)
  private val draft = SurveyEditorSamples.draft()
  private val kfs = SampleOrganizationsData.KENYA_FOREST_SERVICE
  private val email = SampleOrganizationsData.SIGNED_IN_EMAIL

  @Test
  fun starterTemplateIds_keyTheChosenTemplateByTheFirstPurpose() {
    assertEquals(mapOf("a" to "t"), SurveyWizardRules.starterTemplateIds(listOf("a", "b"), "t"))
    assertEquals(emptyMap(), SurveyWizardRules.starterTemplateIds(listOf("a"), " "))
    assertEquals(emptyMap(), SurveyWizardRules.starterTemplateIds(emptyList(), "t"))
  }

  @Test
  fun purposeSelection_picksOnePurposeWithItsDefaultStarterTemplate_andClearsItWhenPickedAgain() {
    val library =
      ResolveLibraryUseCase().forOrganization(runNow { libraries.observeLibraries().first() }, null)
    val packId = SurveyWizardRules.EUDR_PURPOSE_ID
    val starter = assertNotNull(library.purposePack(packId)).defaultStarterTemplate

    val picked = SurveyWizardRules.purposeSelection(packId, listOf("another"), library)
    val cleared = SurveyWizardRules.purposeSelection(packId, listOf(packId), library)
    val other =
      SurveyWizardRules.purposeSelection(SurveyWizardRules.OTHER_PURPOSE_ID, emptyList(), library)

    assertEquals(listOf(packId), picked.purposeIds)
    assertEquals(starter.programIds, picked.programIds)
    assertEquals(starter.id, picked.starterTemplateId)
    assertEquals(SurveyWizardRules.PurposeSelection(emptyList(), emptyList(), ""), cleared)
    assertEquals(
      SurveyWizardRules.PurposeSelection(
        listOf(SurveyWizardRules.OTHER_PURPOSE_ID),
        emptyList(),
        "",
      ),
      other,
    )
  }

  @Test
  fun sourceAndModeFor_followsThePurposes_unlessTheOrganizerChoseThem() {
    val purposes = listOf(SurveyWizardRules.EUDR_PURPOSE_ID)
    val source = SurveyWizardRules.defaultMapFeatureSource(purposes)

    assertEquals(
      source to SurveyWizardRules.defaultCollectionMode(purposes, source),
      SurveyWizardRules.sourceAndModeFor(
        purposes,
        isOverridden = false,
        source = WizardMapFeatureSource.IMPORT_FILE,
        mode = SurveyCollectionMode.BOTH,
      ),
    )
    assertEquals(
      WizardMapFeatureSource.IMPORT_FILE to SurveyCollectionMode.BOTH,
      SurveyWizardRules.sourceAndModeFor(
        purposes,
        isOverridden = true,
        source = WizardMapFeatureSource.IMPORT_FILE,
        mode = SurveyCollectionMode.BOTH,
      ),
    )
  }

  @Test
  fun previewTarget_isTheWebForWebOnlyForms_elseTheCollectionModes() {
    SurveyCollectionMode.entries.forEach { mode ->
      assertEquals(
        FormPreviewTarget.WEB,
        SurveyWizardRules.previewTarget(FormAvailability.WEB, mode),
      )
      assertEquals(
        mode.defaultPreviewTarget,
        SurveyWizardRules.previewTarget(FormAvailability.BOTH, mode),
      )
      assertEquals(
        mode.defaultPreviewTarget,
        SurveyWizardRules.previewTarget(FormAvailability.MOBILE, mode),
      )
    }
  }

  @Test
  fun defaultOrganization_isTheOneBrowsed_elseTheFirstTheUserIsAMemberOf() {
    val all = runNow { organizations.observeOrganizations().first() }
    val firstOwn = all.first { !it.isSynthetic && it.isMember(email) }
    val browsed = all.last { !it.isSynthetic }

    assertEquals(browsed, SurveyWizardRules.defaultOrganization(browsed.id, all, email))
    assertEquals(firstOwn, SurveyWizardRules.defaultOrganization(null, all, email))
    assertEquals(firstOwn, SurveyWizardRules.defaultOrganization("unknown", all, email))
    assertEquals(
      firstOwn,
      SurveyWizardRules.defaultOrganization(Organization.ALL_USERS_ID, all, email),
    )
    assertNull(SurveyWizardRules.defaultOrganization(null, all, "stranger@example.org"))
  }

  @Test
  fun collectorConsent_getsTheDefaultNoticeOnlyWhenRequiredWithoutOne() {
    assertEquals(
      SurveyWizardRules.DEFAULT_COLLECTOR_CONSENT_TEXT,
      SurveyWizardRules.collectorConsentNotice(required = true, current = " "),
    )
    assertEquals("Mine", SurveyWizardRules.collectorConsentNotice(required = true, "Mine"))
    assertEquals("", SurveyWizardRules.collectorConsentNotice(required = false, ""))

    val consent = WizardDraftEdits.withCollectorConsent(draft.sharing, true, "Mine")
    assertTrue(consent.collectorConsentRequired)
    assertEquals("Mine", consent.collectorConsentText)
    assertEquals(draft.sharing.policy, consent.policy)
    val care = WizardDraftEdits.careSovereigntySharing(draft.sharing, "FPIC")
    assertEquals(SharingPolicy.RESTRICTED, care.policy)
    assertEquals(PeerDataVisibility.OWN_ONLY, care.peerDataVisibility)
    assertTrue(care.collectorConsentRequired)
    assertEquals("FPIC", care.collectorConsentText)
    assertEquals(draft.sharing.collaborators, care.collaborators)
  }

  @Test
  fun haveSeededFormsBeenEdited_whenASeededFormWasModifiedOrRemoved() {
    val keys = draft.forms.map { it.key }.toSet()
    val modified =
      draft.copy(
        forms =
          draft.forms.mapIndexed { index, entry ->
            if (index > 0) entry
            else
              entry.copy(
                form = entry.form.copy(templateOrigin = TemplateOrigin("t", 1, modified = true))
              )
          }
      )

    assertFalse(WizardDraftEdits.haveSeededFormsBeenEdited(draft, keys))
    assertFalse(WizardDraftEdits.haveSeededFormsBeenEdited(modified, emptySet()))
    assertTrue(WizardDraftEdits.haveSeededFormsBeenEdited(modified, keys))
    assertTrue(
      WizardDraftEdits.haveSeededFormsBeenEdited(draft.copy(forms = draft.forms.drop(1)), keys)
    )
  }

  @Test
  fun followsOrganizationArea_whenThereIsNoneOrItIsStillTheOrganizationsDefault() {
    val organization = runNow {
      organizations.observeOrganizations().first()
    }
      .first { it.defaultSurveyArea() != null }
    val defaultArea = assertNotNull(organization.defaultSurveyArea())

    assertTrue(WizardDraftEdits.followsOrganizationArea(null, null))
    assertTrue(WizardDraftEdits.followsOrganizationArea(defaultArea, organization))
    assertFalse(WizardDraftEdits.followsOrganizationArea(defaultArea, null))
    assertFalse(
      WizardDraftEdits.followsOrganizationArea(defaultArea.copy(name = "Drawn"), organization)
    )
  }

  @Test
  fun withCepProject_takesWhatTheProjectDefines_andKeepsTheRest() {
    val form = ImportedForm(draft.forms.first().form)
    val full =
      CollectEarthProjectImport(
        fileName = "project.cep",
        projectTitle = "Land use",
        description = "From Collect Earth",
        languages = listOf("es", "en"),
        importedForm = form,
        surveyArea = draft.details.surveyArea?.copy(name = "Project area"),
      )
    val bare = full.copy(description = "", languages = emptyList(), surveyArea = null)

    val taken = WizardDraftEdits.withCepProject(draft.details, full)
    val kept = WizardDraftEdits.withCepProject(draft.details, bare)

    assertEquals("Land use", taken.title)
    assertEquals("From Collect Earth", taken.description)
    assertEquals("es", taken.defaultLanguage)
    assertEquals(listOf("es", "en"), taken.supportedLanguages)
    assertEquals("Project area", taken.surveyArea?.name)
    assertEquals(draft.details.copy(title = "Land use"), kept)
  }

  @Test
  fun layerEdits_setTheSubPlotMode_andClearALayerForImportedFeatures() {
    val (withPlots, key) = SamplePlotLayers.newLayer(draft)
    val plots = withPlots.datasets.first { it.key == key }
    val mode = SubPlotMode.entries.first { it != SampleDesignConfig().subPlot }
    val filled = draft.datasets.first { it.rows.isNotEmpty() }

    assertEquals(mode, WizardDraftEdits.withSubPlotMode(plots, mode).generator?.subPlot)
    assertEquals(filled, WizardDraftEdits.withSubPlotMode(filled, mode))
    val target = WizardDraftEdits.asImportTarget(plots.copy(rows = filled.rows))
    assertNull(target.generator)
    assertTrue(target.rows.isEmpty())
    assertEquals(plots.properties, target.properties)
  }

  @Test
  fun configureDraft_clearsForImport_andCarriesPlotReviewOver() {
    val configure = ConfigureWizardSurveyDraftUseCase()
    val (withPlots, key) = SamplePlotLayers.newLayer(draft.copy(datasets = emptyList()))
    val plots = withPlots.datasets.single()
    val options = PlotReviewWorkflow.setup(withPlots, key).options.copy(fieldValidation = true)
    val deskFormKey = withPlots.forms.first().key
    val reviewed = PlotReviewWorkflow.apply(withPlots, key, options, deskFormKey = deskFormKey)

    assertNull(configure.activePlotReview(withPlots))
    assertNull(configure.activePlotReview(draft.copy(datasets = emptyList())))
    val active = assertNotNull(configure.activePlotReview(reviewed))
    assertEquals(key, active.first)
    assertTrue(active.second.fieldValidation)
    val removed = configure.withoutPlotReview(reviewed, key, SurveyCollectionMode.BOTH)
    assertNull(configure.activePlotReview(removed))
    // The Form the review adopted stays, available as the collection mode has it.
    val deskKey = PlotReviewWorkflow.setup(reviewed, key).deskFormKey
    val mode = SurveyCollectionMode.BOTH
    assertEquals(
      PlotReviewWorkflow.remove(reviewed, key).let { plain ->
        plain.copy(
          forms =
            plain.forms.map {
              if (it.key != deskKey) it
              else it.copy(form = it.form.copy(availability = mode.formAvailability))
            }
        )
      },
      removed,
    )
    assertEquals(
      PlotReviewWorkflow.remove(withPlots, key),
      configure.withoutPlotReview(withPlots, key, SurveyCollectionMode.BOTH),
    )
    val cleared = configure.clearedForImport(draft)
    assertTrue(cleared.forms.isEmpty() && cleared.datasets.isEmpty())
    assertEquals(draft.details, cleared.details)
    assertEquals(listOf(plots), configure.withImportedPlots(draft, plots).datasets)
    assertEquals(draft.forms, configure.withImportedPlots(draft, plots).forms)
  }

  @Test
  fun importWizardForm_readsAnXForm_titlesItAfterTheFile_andRejectsOtherFiles() {
    val import = ImportWizardFormUseCase()
    val xform =
      """
      <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
        <h:head>
          <model>
            <instance><data id="tree_form"><species/></data></instance>
            <bind nodeset="/data/species" type="string"/>
          </model>
        </h:head>
        <h:body>
          <input ref="/data/species"><label>Species</label></input>
        </h:body>
      </h:html>
      """
        .trimIndent()

    val named = import("tree count.xml", xform, FormAvailability.WEB)
    val unnamed = import(".xml", xform, FormAvailability.MOBILE)

    val form = assertIs<ImportWizardFormUseCase.Result.Form>(named).imported.form
    assertEquals("tree count", form.title)
    assertEquals(FormAvailability.WEB, form.availability)
    assertEquals(1, form.questions.size)
    assertEquals(
      "Imported form",
      assertIs<ImportWizardFormUseCase.Result.Form>(unnamed).imported.form.title,
    )
    assertEquals(
      ImportWizardFormUseCase.Result.Unreadable,
      import("bad.xml", "<not-an-xform/>", FormAvailability.MOBILE),
    )
  }

  @Test
  fun startWizardSurvey_createsABlankDraftSurveyInTheDefaultOrganization() {
    val auth = AuthRepositoryImpl()
    runNow { auth.signInWithGoogle() }
    val create =
      CreateSurveyUseCase(
        surveys,
        editor,
        LocalStoreTransactionRunner(store),
        libraryRepository = libraries,
      )
    val start = StartWizardSurveyUseCase(surveys, organizations, auth, create)
    val before = runNow { surveys.getSurveys() }

    val blank = runNow { start.createBlankSurvey(kfs) }

    assertEquals(before, blank.existingSurveys)
    assertEquals(kfs, blank.organization?.id)
    assertEquals(kfs, blank.draft.details.organizationId)
    assertTrue(blank.draft.forms.isEmpty())
    val stored = runNow { surveys.getSurveys() }.first { it.id == blank.survey.id }
    assertEquals(CreateSurveyUseCase.DEFAULT_TITLE, stored.title)
    assertEquals(SurveyLifecycleState.DRAFT, stored.state)
    assertTrue(before.none { it.id == blank.survey.id })
    assertEquals(blank.organization?.defaultSurveyArea(), blank.draft.details.surveyArea)
    assertEquals(blank.draft.sharing, runNow { editor.getDraft(blank.survey.id) }.sharing)
  }

  @Test
  fun finishWizardSurvey_savesTheDraft_andBringsTheSurveyListInLine() {
    val finish = FinishWizardSurveyUseCase(surveys, outboxSyncRepository = null)
    val survey = runNow { surveys.getSurveys() }.first()
    val saved = runNow { editor.getDraft(survey.id) }
    val edited = saved.copy(details = saved.details.copy(title = "  ", description = " Described "))
    var saves = 0

    val title = finish.finalTitle(edited)
    val error = runNow {
      finish(survey.id, title, edited, organization = null) {
        saves++
        edited
      }
    }
    val failure = runNow {
      finish(survey.id, title, edited, organization = null) { error("offline") }
    }

    assertEquals(CreateSurveyUseCase.DEFAULT_TITLE, title)
    assertEquals(
      "Mau",
      finish.finalTitle(edited.copy(details = edited.details.copy(title = " Mau "))),
    )
    assertNull(error)
    assertEquals(1, saves)
    val listed = runNow { surveys.getSurveys() }.first { it.id == survey.id }
    assertEquals(title, listed.title)
    assertEquals("Described", listed.description)
    assertEquals(SurveyLifecycleState.DRAFT, listed.state)
    assertEquals(
      edited.datasets.filter { it.kind == DatasetKind.MAP_LAYER }.sumOf { it.rows.size },
      listed.entityCount,
    )
    assertNotNull(failure)
  }

  @Test
  fun deleteUnfinished_deletesTheSurveyAndItsWorkingCopy_leavingTheActiveSurveyAsItIs() {
    val delete = DeleteSurveyUseCase(surveys, editor)
    val survey = runNow { surveys.getSurveys() }.first()
    val saved = runNow { editor.getDraft(survey.id) }
    runNow {
      surveys.setActiveSurveyId(survey.id)
      editor.autosaveDraft(survey.id, saved.copy(details = saved.details.copy(title = "Edited")))
    }

    runNow { delete.deleteUnfinished(survey.id) }

    assertTrue(runNow { surveys.getSurveys() }.none { it.id == survey.id })
    assertNull(runNow { editor.getWorkingCopyDraft(survey.id) })
    assertEquals(survey.id, runNow { surveys.getActiveSurveyId() })
  }
}

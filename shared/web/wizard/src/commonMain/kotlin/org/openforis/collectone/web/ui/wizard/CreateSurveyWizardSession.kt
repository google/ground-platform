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
package org.openforis.collectone.web.ui.wizard

import org.openforis.collectone.app.domain.importer.ImportedForm
import org.openforis.collectone.app.domain.importer.idm.CollectEarthProjectImport
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.model.editor.plotreview.PlotReviewWorkflow
import org.openforis.collectone.app.domain.model.library.LibraryPrograms
import org.openforis.collectone.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.app.domain.model.library.PurposePack
import org.openforis.collectone.app.domain.usecase.CreateSurveyUseCase
import org.openforis.collectone.app.domain.usecase.ResolveLibraryUseCase
import org.openforis.collectone.app.domain.usecase.ResolvedLibrary
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.web.domain.model.editor.CareDefaultsReason
import org.openforis.collectone.web.domain.model.editor.CreateSurveyWizardStep
import org.openforis.collectone.web.domain.model.editor.SurveyCollectionMode
import org.openforis.collectone.web.domain.model.editor.SurveyWizardRules
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.domain.model.editor.WizardStartMethod
import org.openforis.collectone.web.domain.usecase.EvaluateWizardImpactReadinessUseCase

/**
 * What the Survey Creation Wizard keeps beside the working draft: the current step, which
 * validation errors to show, the chosen start method and imports, the collection mode and map
 * feature source (with whether the organizer overrode the purposes' defaults), and bookkeeping of
 * what has already been applied to the draft so stepping back and forth doesn't re-apply it.
 *
 * The draft itself (title aside, which is mirrored here so Step 1 can validate it while typing)
 * lives in the Survey editor; this holds only what the draft can't record.
 */
internal data class CreateSurveyWizardSession(
  val progress: WizardSessionProgress = WizardSessionProgress(),
  val validation: WizardValidationFlags = WizardValidationFlags(),
  val start: WizardStartChoice = WizardStartChoice(),
  val purpose: WizardPurposeChoice = WizardPurposeChoice(),
  val mapFeatures: WizardMapFeatureChoice = WizardMapFeatureChoice(),
  val sharing: WizardSharingChoice = WizardSharingChoice(),
) {
  /**
   * The collection mode the purposes and map feature source call for, unless the user chose one
   * (picking a mode or a map feature source by hand overrides the purposes' defaults).
   */
  fun effectiveCollectionMode(purposeIds: List<String>): SurveyCollectionMode =
    if (mapFeatures.isMapFeatureSourceOverridden) {
      purpose.collectionMode
    } else {
      SurveyWizardRules.defaultCollectionMode(purposeIds, mapFeatures.mapFeatureSource)
    }
}

/** Where the organizer is in the wizard, and what it is waiting for or asking them. */
internal data class WizardSessionProgress(
  val step: CreateSurveyWizardStep = CreateSurveyWizardStep.OVERVIEW,
  val workingSurveyId: String = "",
  val previousActiveSurveyId: String = "",
  val importErrorMessage: UiText? = null,
  /** Whether finishing is saving the survey and waiting for the server to accept it. */
  val isFinishing: Boolean = false,
  /** Whether to ask if the previous unfinished survey should be continued or discarded. */
  val isPromptingUnsavedDraft: Boolean = false,
  /** Organization to start a fresh survey in if the organizer discards the unfinished one. */
  val pendingOrganizationId: String? = null,
  /** Whether a fresh survey after discarding an unfinished one should be personal (no org). */
  val pendingPersonal: Boolean = false,
)

/**
 * Which steps show their validation errors: those the organizer tried to leave before completing.
 */
internal data class WizardValidationFlags(
  val showOverviewValidationErrors: Boolean = false,
  val showPurposeValidationErrors: Boolean = false,
  val showSurveyAreaValidationErrors: Boolean = false,
  val showFormQuestionsValidationErrors: Boolean = false,
  val validationAttemptCount: Int = 0,
)

/** Step 1's choices: the title, and what the survey starts from. */
internal data class WizardStartChoice(
  val title: String = "",
  /** Whether the organizer picked the organization (or none) themselves in Step 1. */
  val isOrganizationChosen: Boolean = false,
  val startMethod: WizardStartMethod = WizardStartMethod.FROM_SCRATCH,
  val copySourceSurveyId: String? = null,
  val importedXFormsFileName: String? = null,
  val importedXForms: ImportedForm? = null,
  val importedCepProjects: List<CollectEarthProjectImport> = emptyList(),
  val selectedCepProject: CollectEarthProjectImport? = null,
  /**
   * The start method (and its copy source or imported file) last applied to the draft on leaving
   * Step 1. Leaving it again re-applies only when the choice changed, so going back to Step 1 and
   * forward doesn't wipe edits made in later steps.
   */
  val appliedStartMethod: WizardStartMethod? = null,
  val appliedCopySourceId: String? = null,
  val appliedImportedXFormsFileName: String? = null,
)

/** Step 2's choices, and what was seeded into the draft from them. */
internal data class WizardPurposeChoice(
  val collectionMode: SurveyCollectionMode = SurveyCollectionMode.FIELD_SURVEY,
  val seededPurposeIds: Set<String> = emptySet(),
  /**
   * Starter template chosen for the selected purpose. Only used to seed Forms; the survey records
   * just its purposes, programs, and each Form's template origin.
   */
  val starterTemplateId: String = "",
  /** Starter template the seeded Forms came from. */
  val seededStarterTemplateId: String = "",
  /** Keys of the Forms seeded from [seededPurposeIds]' templates (the primary Form first). */
  val seededFormKeys: Set<String> = emptySet(),
  /** Starter template awaiting the user's answer on whether to replace edited Forms. */
  val pendingStarterTemplateId: String? = null,
)

/** Step 4's choices, and whether the organizer made them by hand. */
internal data class WizardMapFeatureChoice(
  val mapFeatureSource: WizardMapFeatureSource = WizardMapFeatureSource.FIELD_FREEFORM,
  val isMapFeatureSourceOverridden: Boolean = false,
  val isGeometryTypeOverridden: Boolean = false,
  val isEudrPlotsUnderFourHaConfirmed: Boolean = false,
)

/** Step 6's choices: collector consent and the CARE defaults. */
internal data class WizardSharingChoice(
  val isCollectorConsentRequired: Boolean = false,
  val collectorConsentText: String = "",
  /** Whether CARE data sovereignty defaults were applied, so they're applied at most once. */
  val isCareSovereigntyApplied: Boolean = false,
  /**
   * Why the wizard applied CARE defaults by itself on reaching Step 6, or `null` when it didn't (or
   * the organizer applied them with the button).
   */
  val careDefaultsAutoReason: CareDefaultsReason? = null,
  /**
   * Whether Step 6's CARE card shows its full analysis. Collapsed unless CARE was applied
   * automatically (so the organizer sees what changed on their behalf); then it's their choice.
   */
  val isCareCardExpanded: Boolean = false,
)

/**
 * The session of a wizard resumed on [workingCopy], the unsaved draft of a survey left unfinished
 * in an earlier session (for example before a page reload), back on Step 1.
 *
 * The draft can't record the session's choices, so they are read back from what they left in it: a
 * generated primary Map layer means sample plots (picked by hand if the purposes don't call for
 * them), a primary Form available on another device than the purposes' default mode means a
 * collection mode picked by hand, a primary layer geometry other than the default means it was
 * overridden, and Forms from templates were seeded from the purposes. Without this, moving on from
 * Step 1 would re-apply the purposes' defaults over the organizer's choices (wiping a sample
 * design, resetting the geometry type, or seeding duplicate Forms).
 */
internal fun resumedWizardSession(
  workingSurveyId: String,
  workingCopy: SurveyEditorDraft,
  previousActiveSurveyId: String,
  copySourceSurveyId: String?,
  pendingOrganizationId: String?,
  pendingPersonal: Boolean = false,
): CreateSurveyWizardSession {
  val purposeIds = workingCopy.details.purposeIds
  val primaryLayer = workingCopy.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER }
  val primaryForm = workingCopy.forms.firstOrNull()?.form
  val purposeSource = SurveyWizardRules.defaultMapFeatureSource(purposeIds)
  val mapFeatureSource =
    when {
      primaryLayer?.isGenerated == true -> WizardMapFeatureSource.SAMPLE_PLOTS
      primaryLayer != null && purposeSource == WizardMapFeatureSource.SAMPLE_PLOTS ->
        WizardMapFeatureSource.FIELD_FREEFORM
      else -> purposeSource
    }
  val defaultMode = SurveyWizardRules.defaultCollectionMode(purposeIds, mapFeatureSource)
  val collectionMode =
    primaryForm
      ?.takeIf { it.availability != defaultMode.formAvailability }
      ?.let { form ->
        SurveyCollectionMode.entries.firstOrNull { it.formAvailability == form.availability }
      } ?: defaultMode
  val starterTemplateId =
    primaryForm?.templateOrigin?.templateId?.takeIf { purposeIds.isNotEmpty() }.orEmpty()
  val isGeometryTypeOverridden =
    primaryLayer != null &&
      !primaryLayer.isGenerated &&
      primaryLayer.geometryType !=
        SurveyWizardRules.defaultGeometryType(
          purposeIds = purposeIds,
          mapFeatureSource = mapFeatureSource,
          starterTemplateIds =
            purposeIds
              .firstOrNull()
              ?.takeIf { starterTemplateId.isNotBlank() }
              ?.let { mapOf(it to starterTemplateId) }
              .orEmpty(),
        )
  return CreateSurveyWizardSession(
    progress =
      WizardSessionProgress(
        step = CreateSurveyWizardStep.OVERVIEW,
        workingSurveyId = workingSurveyId,
        previousActiveSurveyId = previousActiveSurveyId,
        isPromptingUnsavedDraft = true,
        pendingOrganizationId = pendingOrganizationId,
        pendingPersonal = pendingPersonal,
      ),
    start =
      WizardStartChoice(
        title =
          workingCopy.details.title.takeIf { it != CreateSurveyUseCase.DEFAULT_TITLE }.orEmpty(),
        copySourceSurveyId = copySourceSurveyId,
        // The draft already holds whatever the start method put in it.
        appliedStartMethod =
          WizardStartMethod.FROM_SCRATCH.takeIf { workingCopy.forms.isNotEmpty() },
        isOrganizationChosen = true,
      ),
    purpose =
      WizardPurposeChoice(
        collectionMode = collectionMode,
        seededPurposeIds = purposeIds.toSet(),
        starterTemplateId = starterTemplateId,
        seededStarterTemplateId = starterTemplateId,
        seededFormKeys =
          workingCopy.forms.filter { it.form.templateOrigin != null }.map { it.key }.toSet(),
      ),
    mapFeatures =
      WizardMapFeatureChoice(
        mapFeatureSource = mapFeatureSource,
        isMapFeatureSourceOverridden =
          mapFeatureSource != purposeSource || collectionMode != defaultMode,
        isGeometryTypeOverridden = isGeometryTypeOverridden,
      ),
    sharing =
      WizardSharingChoice(
        isCollectorConsentRequired = workingCopy.sharing.collectorConsentRequired,
        collectorConsentText = workingCopy.sharing.collectorConsentText,
      ),
  )
}

/**
 * The wizard's UI state from its [session][s], the Survey editor's state, and the stored surveys,
 * organizations, and libraries. A pure function of its inputs, so the ViewModel recomputes it on
 * every emission and tests can call it directly.
 *
 * The organizer chooses among the organizations they're a member of (never the synthetic "All
 * users" one), copies from surveys other than the one being created, and sees the purposes of the
 * selected organization's library (merged with the global one).
 */
internal fun buildCreateSurveyWizardUiState(
  s: CreateSurveyWizardSession,
  draft: SurveyEditorDraft,
  signedInUserEmail: String,
  surveys: List<SurveyPreviewItem>,
  organizations: List<Organization>,
  libraries: Map<String, OrganizationLibrary>,
  resolveLibraryUseCase: ResolveLibraryUseCase = ResolveLibraryUseCase(),
  evaluateImpactReadiness: EvaluateWizardImpactReadinessUseCase =
    EvaluateWizardImpactReadinessUseCase(),
): CreateSurveyWizardUiState {
  val details = draft.details
  val resolved =
    resolveWizardCatalogState(
      s = s,
      draft = draft,
      signedInUserEmail = signedInUserEmail,
      surveys = surveys,
      organizations = organizations,
      libraries = libraries,
      resolveLibraryUseCase = resolveLibraryUseCase,
      evaluateImpactReadiness = evaluateImpactReadiness,
    )
  val primaryLayer = draft.datasets.firstOrNull { it.kind == DatasetKind.MAP_LAYER }
  val primaryForm = draft.forms.firstOrNull()
  return CreateSurveyWizardUiState(
    progress = progressState(s),
    overview = overviewState(s, details, resolved),
    purpose = purposeState(s, details, resolved),
    area =
      WizardSurveyAreaState(
        surveyArea = details.surveyArea,
        showSurveyAreaValidationErrors = s.validation.showSurveyAreaValidationErrors,
      ),
    formQuestions =
      WizardFormQuestionsState(
        hasFormVariantIncompatibility =
          draft.forms.any { it.form.googleEarthIncompatibleQuestions().isNotEmpty() },
        showFormQuestionsValidationErrors = s.validation.showFormQuestionsValidationErrors,
        primaryForm = primaryForm,
      ),
    mapFeatures = mapFeaturesState(s, draft, primaryLayer, primaryForm),
    sharing = sharingState(s, draft, resolved.readiness),
  )
}

private fun progressState(s: CreateSurveyWizardSession) =
  WizardProgressState(
    currentStep = s.progress.step,
    workingSurveyId = s.progress.workingSurveyId,
    previousActiveSurveyId = s.progress.previousActiveSurveyId,
    importErrorMessage = s.progress.importErrorMessage,
    isFinishing = s.progress.isFinishing,
    validationAttemptCount = s.validation.validationAttemptCount,
    isPromptingUnsavedDraft = s.progress.isPromptingUnsavedDraft,
  )

private fun overviewState(
  s: CreateSurveyWizardSession,
  details: SurveyDetails,
  resolved: ResolvedWizardCatalogState,
) =
  WizardOverviewState(
    title = s.start.title,
    showOverviewValidationErrors = s.validation.showOverviewValidationErrors,
    description = details.description,
    organizationId = details.organizationId,
    startMethod = s.start.startMethod,
    copySourceSurveyId = s.start.copySourceSurveyId ?: resolved.existingSurveys.firstOrNull()?.id,
    importedXFormsFileName = s.start.importedXFormsFileName,
    importedXForms = s.start.importedXForms,
    importedCepProjects = s.start.importedCepProjects,
    selectedCepProject = s.start.selectedCepProject,
    existingSurveys = resolved.existingSurveys,
    memberOrganizations = resolved.memberOrgs,
    selectedOrganization = resolved.selectedOrg,
  )

private fun purposeState(
  s: CreateSurveyWizardSession,
  details: SurveyDetails,
  resolved: ResolvedWizardCatalogState,
) =
  WizardPurposeState(
    collectionMode = s.purpose.collectionMode,
    purposeIds = details.purposeIds,
    otherPurpose = details.otherPurpose,
    showPurposeValidationErrors = s.validation.showPurposeValidationErrors,
    library = resolved.library,
    sortedPurposePacks = resolved.sortedPacks,
    offeredProgramIds = resolved.offeredPrograms,
    selectedPurposePack = resolved.selectedPacks.singleOrNull(),
    starterTemplateId = s.purpose.starterTemplateId,
    pendingStarterTemplateId = s.purpose.pendingStarterTemplateId,
  )

private fun mapFeaturesState(
  s: CreateSurveyWizardSession,
  draft: SurveyEditorDraft,
  primaryLayer: EntityDataset?,
  primaryForm: SurveyEditorForm?,
): WizardMapFeaturesState {
  val details = draft.details
  return WizardMapFeaturesState(
    mapFeatureSource = s.mapFeatures.mapFeatureSource,
    mapFeatureSourcePreselected =
      s.mapFeatures.isMapFeatureSourceOverridden ||
        SurveyWizardRules.purposeMapFeatureSource(details.purposeIds) != null,
    eudrPlotsUnderFourHaConfirmed = s.mapFeatures.isEudrPlotsUnderFourHaConfirmed,
    primaryMapLayer = primaryLayer,
    offersPlotFieldValidation =
      primaryLayer?.isGenerated == true &&
        primaryForm != null &&
        SurveyWizardRules.offersPlotFieldValidation(
          s.mapFeatures.mapFeatureSource,
          s.effectiveCollectionMode(details.purposeIds),
        ),
    plotReview = primaryLayer?.let { PlotReviewWorkflow.setup(draft, it.key) },
  )
}

private fun sharingState(
  s: CreateSurveyWizardSession,
  draft: SurveyEditorDraft,
  readiness: WizardImpactReadiness,
) =
  WizardSharingState(
    collectorConsentRequired =
      draft.sharing.collectorConsentRequired || s.sharing.isCollectorConsentRequired,
    collectorConsentText =
      draft.sharing.collectorConsentText.ifBlank { s.sharing.collectorConsentText },
    impactReadiness = readiness,
    careDefaultsAutoReason =
      s.sharing.careDefaultsAutoReason.takeIf { readiness.careSovereigntyApplied },
    isCareCardExpanded = s.sharing.isCareCardExpanded,
  )

private class ResolvedWizardCatalogState(
  val memberOrgs: List<Organization>,
  val selectedOrg: Organization?,
  val library: ResolvedLibrary,
  val sortedPacks: List<PurposePack>,
  val selectedPacks: List<PurposePack>,
  val offeredPrograms: List<String>,
  val existingSurveys: List<SurveyPreviewItem>,
  val readiness: WizardImpactReadiness,
)

private fun resolveWizardCatalogState(
  s: CreateSurveyWizardSession,
  draft: SurveyEditorDraft,
  signedInUserEmail: String,
  surveys: List<SurveyPreviewItem>,
  organizations: List<Organization>,
  libraries: Map<String, OrganizationLibrary>,
  resolveLibraryUseCase: ResolveLibraryUseCase = ResolveLibraryUseCase(),
  evaluateImpactReadiness: EvaluateWizardImpactReadinessUseCase =
    EvaluateWizardImpactReadinessUseCase(),
): ResolvedWizardCatalogState {
  val details = draft.details
  val email = signedInUserEmail
  val memberOrgs = organizations.filter { !it.isSynthetic && it.isMember(email) }
  val selectedOrg = details.organizationId?.let { id -> organizations.firstOrNull { it.id == id } }
  val library = resolveLibraryUseCase.forOrganization(libraries, selectedOrg?.id)
  val sortedPacks = SurveyWizardRules.sortPurposePacks(library, s.purpose.collectionMode)
  val selectedPacks = sortedPacks.filter { it.id in details.purposeIds }
  return ResolvedWizardCatalogState(
    memberOrgs = memberOrgs,
    selectedOrg = selectedOrg,
    library = library,
    sortedPacks = sortedPacks,
    selectedPacks = selectedPacks,
    offeredPrograms = LibraryPrograms.offeredFor(selectedPacks, details.programIds),
    existingSurveys =
      surveys.filter { it.id != s.progress.workingSurveyId }.sortedBy { it.title.lowercase() },
    readiness =
      evaluateImpactReadiness(
        draft = draft,
        library = library,
        selectedOrganization = selectedOrg,
        language = details.defaultLanguage.ifBlank { "en" },
        isCareSovereigntyApplied = s.sharing.isCareSovereigntyApplied,
        isCollectorConsentRequired = s.sharing.isCollectorConsentRequired,
      ),
  )
}

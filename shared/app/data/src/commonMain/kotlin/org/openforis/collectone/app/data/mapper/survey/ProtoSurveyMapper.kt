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
package org.openforis.collectone.app.data.mapper.survey

import com.squareup.wire.Instant
import com.squareup.wire.ofEpochSecond
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.LabelDef
import openforis.collectone.v1.forms.ViewComponent
import openforis.collectone.v1.survey.EntityDatasetDef
import openforis.collectone.v1.survey.FormLaunchConfig
import openforis.collectone.v1.survey.MapConfig
import openforis.collectone.v1.survey.SurveyAcl
import openforis.collectone.v1.survey.SurveyDef
import org.openforis.collectone.app.data.mapper.ProtoOrganizationMapper
import org.openforis.collectone.app.data.mapper.parseIsoToInstant
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.SurveyConfig
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.FormConceptLinkSync
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.TemplateOrigin
import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.core.sampling.SamplingDesignProtos

/**
 * Bidirectional mapper between Wire-generated survey Protocol Buffer messages (`SurveyDef`,
 * `SurveyAcl`, `SurveyOverview`) and `shared/app` domain models stored in `LocalStore`.
 *
 * The domain splits one survey across several stored projections (list entry, forms, map layers,
 * config, editor draft); this object assembles a `SurveyDef` from them and derives each of them
 * back. Sharing, lifecycle, and dataset details are delegated to [SurveyAclMapper],
 * [SurveyLifecycleMapper], and [SurveyDatasetMapper]. Stateless and pure.
 */
object ProtoSurveyMapper {
  /**
   * `FormDef.form_id` under which the survey's primary form is stored in `SurveyDef.forms`; its
   * real ID travels in `SurveyDef.primary_form_id` (see [surveyConfigFromProto]).
   */
  private const val PRIMARY_FORM_PROTO_ID = "__primary_form__"

  private val LEGACY_SEED_SURVEY_IDS =
    setOf(
      "00000032-8d62-5717-8074-f4917e0cd76d",
      "00000033-6b50-51cd-ac94-baea2ea06d65",
    )

  /**
   * Builds the survey's definition and access list from its stored projections. When an
   * [editorDraft] is given, its details (area, languages, purposes, sharing, extra datasets) win
   * over the list entry's and [config]'s, since the draft is what the organizer last edited.
   * [commitTimestamp] defaults to a fixed instant so the output is deterministic (seeds, diffs);
   * [org.openforis.collectone.app.data.sync.diff.MutationDiffs] ignores it and the server stamps
   * its own on write.
   */
  fun surveyToProto(
    survey: SurveyPreviewItem,
    forms: List<FormPreviewItem>,
    mapLayers: List<MapLayerItem>,
    config: SurveyConfig?,
    editorDraft: SurveyEditorDraft?,
    commitTimestamp: Instant = ofEpochSecond(1_770_000_000L, 0L),
  ): Pair<SurveyDef, SurveyAcl> {
    val layerDefs = mapLayers.map(SurveyDatasetMapper::mapLayerToProto)
    // Without an editor draft, the survey list's copy of the area is the survey's area.
    val surveyArea = if (editorDraft != null) editorDraft.details.surveyArea else survey.surveyArea
    val surveyAreaProto = surveyArea?.let(SurveyDatasetMapper::surveyAreaToProto)
    val imagerySourceIds = editorDraft?.details?.imagerySourceIds ?: survey.imagerySourceIds

    val purposeIds = editorDraft?.details?.purposeIds ?: config?.purposeIds.orEmpty()
    val programIds = editorDraft?.details?.programIds ?: config?.programIds.orEmpty()
    val templateOrigins =
      editorDraft?.forms?.map { it.form }?.let(TemplateOrigin::toProto)
        ?: config?.formTemplateOrigins.orEmpty()
    val conceptLinks =
      editorDraft?.forms?.map { it.form }?.let(FormConceptLinkSync::toFormConceptLinks)
        ?: config?.formConceptLinks.orEmpty()

    val surveyDef =
      SurveyDef(
        survey_id = survey.id,
        title = survey.title,
        description = survey.description,
        organization_id = survey.organizationId.orEmpty(),
        owner_id = survey.ownerEmail,
        state = SurveyLifecycleMapper.surveyStateToProto(survey.state),
        version = forms.firstOrNull()?.version ?: "1",
        forms = surveyFormDefs(config),
        entity_datasets = extraDatasetsToProto(editorDraft),
        map_config =
          MapConfig(
            initial_center = surveyAreaProto?.center,
            initial_zoom = surveyAreaProto?.zoom ?: 0.0,
            layers = layerDefs,
            survey_area = surveyAreaProto,
            imagery_source_ids = imagerySourceIds,
          ),
        default_language = editorDraft?.details?.defaultLanguage ?: "en",
        supported_languages = editorDraft?.details?.supportedLanguages ?: listOf("en"),
        form_launch_configs = forms.map(::formLaunchConfigToProto),
        purpose_ids = purposeIds,
        program_ids = programIds,
        form_template_origins = templateOrigins,
        form_concept_links = conceptLinks,
        outcome = survey.outcome?.let(SurveyLifecycleMapper::surveyOutcomeToProto),
        commit_timestamp = commitTimestamp,
        closed_at = survey.closedAt?.let(::parseIsoToInstant),
        saved_revision_number = 1L,
        location_label = survey.location,
        is_downloaded = survey.isDownloaded,
        thumbnail_theme = survey.thumbnailTheme.name,
        entity_count = survey.entityCount,
        other_purpose = editorDraft?.details?.otherPurpose.orEmpty(),
        primary_form_id = config?.primaryForm?.proto?.form_id.orEmpty(),
        quota_limits =
          ProtoOrganizationMapper.quotaLimitsToProto(
            editorDraft?.details?.quotaLimits ?: survey.quotaLimits
          ),
      )

    return surveyDef to surveyAclToProto(survey, config, editorDraft, commitTimestamp)
  }

  /** The survey's forms: the primary form, then the others by ID. */
  private fun surveyFormDefs(config: SurveyConfig?): List<FormDef> =
    listOfNotNull(config?.primaryForm?.proto?.copy(form_id = PRIMARY_FORM_PROTO_ID)) +
      config?.formsById.orEmpty().map { (formId, formDef) -> formDef.proto.copy(form_id = formId) }

  private fun formLaunchConfigToProto(f: FormPreviewItem): FormLaunchConfig =
    FormLaunchConfig(
      form_id = f.id,
      cta_label = LabelDef(text = f.ctaLabel),
      target_entity_dataset_id = f.targetDatasetId,
      availability = SurveyLifecycleMapper.formAvailabilityToProto(f.availability),
      title = f.title,
      description = f.description,
      version = f.version,
      target_dataset_name = f.targetDatasetName,
      target_type_noun = f.targetTypeNoun,
      question_count = f.questionCount,
      requires_entity = f.requiresEntity,
      open_in_google_earth =
        f.openInGoogleEarth &&
          f.availability.includesWeb &&
          f.requiresEntity &&
          f.targetDatasetId.isNotBlank(),
    )

  /**
   * The editor draft's datasets the survey keeps besides its map layers: data tables, generated
   * datasets, and datasets with properties linked to standard fields.
   */
  private fun extraDatasetsToProto(editorDraft: SurveyEditorDraft?): List<EntityDatasetDef> =
    editorDraft
      ?.datasets
      ?.filter {
        it.kind == DatasetKind.DATA_TABLE ||
          it.isGenerated ||
          it.properties.any { p -> p.conceptLink != null }
      }
      ?.map(SurveyDatasetMapper::entityDatasetToProto)
      .orEmpty()

  /** The survey's access list: the editor draft's sharing, else the survey's and [config]'s. */
  private fun surveyAclToProto(
    survey: SurveyPreviewItem,
    config: SurveyConfig?,
    editorDraft: SurveyEditorDraft?,
    commitTimestamp: Instant,
  ): SurveyAcl {
    val sharing = editorDraft?.sharing
    return SurveyAcl(
      survey_id = survey.id,
      entries =
        (sharing?.collaborators ?: config?.collaborators)
          .orEmpty()
          .map(SurveyAclMapper::collaboratorToProto),
      sharing_policy =
        SurveyAclMapper.sharingPolicyToProto(sharing?.policy ?: survey.sharingPolicy),
      peer_data_visibility =
        SurveyAclMapper.peerDataVisibilityToProto(
          sharing?.peerDataVisibility ?: survey.peerDataVisibility
        ),
      owner_id = sharing?.ownerEmail ?: survey.ownerEmail,
      owner_profile =
        (sharing?.ownerProfile ?: config?.ownerProfile)?.let(
          ProtoOrganizationMapper::cachedProfileToProto
        ),
      collector_consent_required =
        sharing?.collectorConsentRequired ?: survey.collectorConsentRequired,
      collector_consent_text = sharing?.collectorConsentText ?: survey.collectorConsentText,
      default_role =
        SurveyAclMapper.collaboratorRoleToProto(sharing?.defaultRole ?: survey.defaultRole),
      commit_timestamp = commitTimestamp,
    )
  }

  /**
   * The survey's launchable forms, one per `FormLaunchConfig`, in launch-config order. A form
   * selects a map feature when its definition has an entity reference question (see
   * [hasEntitySelectQuestionInFormDef]) or its launch config requires a target dataset.
   */
  fun formsFromProto(surveyDef: SurveyDef): List<FormPreviewItem> {
    val formsById = surveyDef.forms.associateBy { it.form_id }
    val unmigratedSeed =
      surveyDef.record_version <= 5L &&
        surveyDef.survey_id in LEGACY_SEED_SURVEY_IDS &&
        surveyDef.form_launch_configs.none { it.open_in_google_earth }
    return surveyDef.form_launch_configs.map { lc ->
      val formDef = formsById[lc.form_id]
      val availability = SurveyLifecycleMapper.formAvailabilityFromProto(lc.availability)
      val hasEntitySelect =
        (formDef != null && hasEntitySelectQuestionInFormDef(formDef)) ||
          (lc.requires_entity && lc.target_entity_dataset_id.isNotBlank())
      val openInEarth =
        (lc.open_in_google_earth ||
          (unmigratedSeed && lc.requires_entity && lc.target_entity_dataset_id.isNotBlank())) &&
          availability.includesWeb &&
          lc.requires_entity &&
          lc.target_entity_dataset_id.isNotBlank()
      FormPreviewItem(
        id = lc.form_id,
        title = lc.title,
        description = lc.description,
        version = lc.version,
        targetDatasetId = lc.target_entity_dataset_id,
        targetDatasetName = lc.target_dataset_name,
        questionCount = lc.question_count,
        ctaLabel = lc.cta_label?.text.orEmpty(),
        requiresEntity = lc.requires_entity,
        availability = availability,
        hasEntitySelectQuestion = hasEntitySelect,
        targetTypeNoun = lc.target_type_noun,
        openInGoogleEarth = openInEarth,
      )
    }
  }

  /**
   * Whether [formDef] asks the collector to pick a map feature: it binds one of the known entity
   * reference field paths (`target_entity`, `sample_plot_entity`, ...), or has a control with the
   * ODK `map-select` appearance (searched through groups and repeats).
   */
  private fun hasEntitySelectQuestionInFormDef(formDef: FormDef): Boolean {
    val entityRefPaths =
      setOf(
        "/data/target_entity",
        "target_entity",
        "/data/sample_plot_entity",
        "sample_plot_entity",
        "/data/past_individual_id",
        "past_individual_id",
        "/data/primary_respondent_id",
        "primary_respondent_id",
      )
    if (formDef.model?.bindings.orEmpty().any { it.field_path in entityRefPaths }) return true
    fun checkComponents(components: List<ViewComponent>): Boolean = components.any { comp ->
      val ctrl = comp.control
      val grp = comp.group
      val rep = comp.repeat
      when {
        ctrl != null ->
          ctrl.field_ref in entityRefPaths ||
            ctrl.appearance.split(Regex("\\s+")).contains("map-select")
        grp != null -> checkComponents(grp.components)
        rep != null -> checkComponents(rep.components)
        else -> false
      }
    }
    return checkComponents(formDef.view?.components.orEmpty())
  }

  fun mapLayersFromProto(surveyDef: SurveyDef): List<MapLayerItem> {
    val designsByDatasetId =
      surveyDef.entity_datasets
        .mapNotNull { ds ->
          ds.sampling?.let(SamplingDesignProtos::fromProto)?.let { ds.id to it }
        }
        .toMap()
    return surveyDef.map_config
      ?.layers
      ?.map { proto ->
        val layer = SurveyDatasetMapper.mapLayerFromProto(proto)
        val design = layer.datasetId?.let { designsByDatasetId[it] }
        if (design != null) layer.copy(sampleDesign = design) else layer
      }
      .orEmpty()
  }

  /**
   * The survey's form definitions and settings. The primary form is the one stored under
   * [PRIMARY_FORM_PROTO_ID], renamed back to `primary_form_id` (or kept under the placeholder when
   * that's blank); without a placeholder form, the first form is the primary one. Other forms are
   * keyed by the launch config that names them; forms no launch config names are left out.
   */
  fun surveyConfigFromProto(surveyDef: SurveyDef, acl: SurveyAcl? = null): SurveyConfig {
    val primaryProto =
      surveyDef.forms
        .firstOrNull { it.form_id == PRIMARY_FORM_PROTO_ID }
        ?.copy(form_id = surveyDef.primary_form_id.ifBlank { PRIMARY_FORM_PROTO_ID })
        ?: surveyDef.forms.firstOrNull { it.form_id != PRIMARY_FORM_PROTO_ID }
    val primaryForm = primaryProto?.let(::FormDefinition)

    val formsById = mutableMapOf<String, FormDefinition>()
    surveyDef.form_launch_configs.forEach { lc ->
      surveyDef.forms
        .firstOrNull { it.form_id == lc.form_id }
        ?.let { formsById[lc.form_id] = FormDefinition(it) }
    }
    return SurveyConfig(
      primaryForm = primaryForm,
      formsById = formsById,
      formConceptLinks = surveyDef.form_concept_links,
      purposeIds = surveyDef.purpose_ids,
      programIds = surveyDef.program_ids,
      formTemplateOrigins = surveyDef.form_template_origins,
      collaborators = acl?.entries?.map(SurveyAclMapper::collaboratorFromProto).orEmpty(),
      ownerProfile = acl?.owner_profile?.let(ProtoOrganizationMapper::cachedProfileFromProto),
    )
  }

  /**
   * IDs of [surveyDef]'s datasets whose features are generated sample plots
   * (`EntityDatasetDef.sampling`), matching [EntityDataset.isGenerated].
   */
  fun generatedDatasetIds(surveyDef: SurveyDef?): Set<String> =
    surveyDef?.entity_datasets.orEmpty().filter { it.sampling != null }.map { it.id }.toSet()
}

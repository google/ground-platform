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

import org.openforis.collectone.app.data.mapper.ProtoOrganizationMapper
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.SurveyConfig
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.derivation.RuntimeEntityRows
import org.openforis.collectone.app.domain.model.editor.derivation.SurveyEditorDerivation
import org.openforis.collectone.proto.survey.EntityType
import org.openforis.collectone.proto.survey.SurveyAcl
import org.openforis.collectone.proto.survey.SurveyDef

/**
 * Derives the survey editor's draft from a `SurveyDef` (saved revision or working copy), keeping
 * what only the stored draft knows.
 */
object SurveyEditorDraftMapper {
  /**
   * The survey editor's draft of a stored survey: derived from its projections, then completed with
   * what only the definition holds (languages, area, purposes, data tables, concept links on map
   * layer properties) and [acl]'s sharing. A draft survey without a stored area keeps none rather
   * than the derived default.
   */
  fun surveyEditorDraftFromProto(
    surveyDef: SurveyDef,
    acl: SurveyAcl?,
    surveyPreview: SurveyPreviewItem,
    forms: List<FormPreviewItem>,
    config: SurveyConfig,
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
  ): SurveyEditorDraft {
    val base =
      SurveyEditorDerivation.derive(
        surveyId = surveyDef.survey_id,
        survey = surveyPreview,
        forms = forms,
        formDefinition = { form ->
          config.formsById[form.id] ?: config.primaryForm
        },
        mapLayers = mapLayers,
        entities = entities,
        conceptLinks = surveyDef.form_concept_links,
        purposeIds = surveyDef.purpose_ids,
        programIds = surveyDef.program_ids,
        templateOrigins = surveyDef.form_template_origins,
      )
    val surveyArea =
      surveyDef.map_config?.survey_area?.let(SurveyDatasetMapper::surveyAreaFromProto)
    val tabularDatasets =
      surveyDef.entity_datasets
        .filter { it.type == EntityType.ENTITY_TYPE_TABULAR }
        .map(SurveyDatasetMapper::entityDatasetFromProto)
    val geospatialDatasetsById =
      surveyDef.entity_datasets
        .filter { it.type == EntityType.ENTITY_TYPE_GEOSPATIAL }
        .associate { it.id to SurveyDatasetMapper.entityDatasetFromProto(it) }
    val mergedMapDatasets =
      base.datasets.map { ds ->
        val storedDs = geospatialDatasetsById[ds.id] ?: return@map ds
        mergeStoredGeospatialDataset(
          derived = ds,
          stored = storedDs,
          surveyId = surveyDef.survey_id,
          mapLayers = mapLayers,
          entities = entities,
        )
      }
    val baseDatasetIds = base.datasets.map { it.id }.toSet()
    val unprojectedGeneratedDatasets =
      geospatialDatasetsById.values.filter { it.id !in baseDatasetIds && it.isGenerated }
    val sharing =
      if (acl != null) {
        SharingSettings(
          ownerEmail = acl.owner_id.ifBlank { surveyPreview.ownerEmail },
          ownerProfile = acl.owner_profile?.let(ProtoOrganizationMapper::cachedProfileFromProto),
          policy = SurveyAclMapper.sharingPolicyFromProto(acl.sharing_policy),
          peerDataVisibility =
            SurveyAclMapper.peerDataVisibilityFromProto(acl.peer_data_visibility),
          collaborators = acl.entries.map(SurveyAclMapper::collaboratorFromProto),
          collectorConsentRequired = acl.collector_consent_required,
          collectorConsentText = acl.collector_consent_text,
          defaultRole = SurveyAclMapper.sharingRoleFromProto(acl.default_role),
        )
      } else {
        base.sharing
      }

    return base.copy(
      details =
        base.details.copy(
          defaultLanguage = surveyDef.default_language.ifBlank { "en" },
          supportedLanguages = surveyDef.supported_languages.ifEmpty { listOf("en") },
          surveyArea = surveyArea ?: base.details.surveyArea.takeIf { !surveyPreview.isDraft },
          imagerySourceIds = surveyDef.map_config?.imagery_source_ids.orEmpty(),
          organizationId = surveyDef.organization_id.takeIf { it.isNotBlank() },
          purposeIds = surveyDef.purpose_ids,
          otherPurpose = surveyDef.other_purpose,
          programIds = surveyDef.program_ids,
          quotaLimits = ProtoOrganizationMapper.quotaLimitsFromProto(surveyDef.quota_limits),
        ),
      datasets = mergedMapDatasets + unprojectedGeneratedDatasets + tabularDatasets,
      sharing = sharing,
    )
  }

  private fun mergeStoredGeospatialDataset(
    derived: EntityDataset,
    stored: EntityDataset,
    surveyId: String,
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
  ): EntityDataset {
    val propLinks =
      stored.properties
        .mapNotNull { p ->
          p.conceptLink?.let { p.name to it.copy(version = it.version.coerceAtLeast(1)) }
        }
        .toMap()
    if (
      !stored.isGenerated &&
        (stored.keyProperty.isBlank() || stored.keyProperty == SurveyEditorDerivation.ID_PROPERTY)
    ) {
      return if (propLinks.isEmpty()) {
        derived
      } else {
        derived.copy(
          properties =
            derived.properties.map { prop ->
              val link = propLinks[prop.name]
              if (link != null) prop.copy(conceptLink = link) else prop
            }
        )
      }
    }
    val storedNames = stored.properties.map { it.name }.toSet()
    val extraDerivedProps =
      derived.properties.filterNot {
        it.name in storedNames ||
          it.name == SurveyEditorDerivation.ID_PROPERTY ||
          it.name == SurveyEditorDerivation.LABEL_PROPERTY
      }
    val mergedProps =
      (stored.properties + extraDerivedProps).map { prop ->
        val link = propLinks[prop.name]
        if (link != null) prop.copy(conceptLink = link) else prop
      }
    val baseMerged =
      stored.copy(
        key = stored.key.ifBlank { derived.key },
        displayName = derived.displayName.ifBlank { stored.displayName },
        linkedFormKey = derived.linkedFormKey ?: stored.linkedFormKey,
        properties = mergedProps,
      )
    val layer = RuntimeEntityRows.runtimeLayerFor(baseMerged, mapLayers)
    val layerEntities =
      if (layer != null) entities.filter { it.layerId == layer.id } else emptyList()
    return if (layerEntities.isEmpty()) {
      baseMerged
    } else {
      SurveyEditorDerivation.refreshDataset(baseMerged, surveyId, layerEntities)
    }
  }

  /**
   * Whether [workingCopy] holds edits beyond the [saved] revision, ignoring the versioning fields
   * the service stamps on every write.
   */
  fun differsFromSaved(workingCopy: SurveyDef, saved: SurveyDef): Boolean =
    workingCopy.copy(record_version = 0L, commit_timestamp = null) !=
      saved.copy(record_version = 0L, commit_timestamp = null)

  /**
   * The editor draft of an organizer's unsaved [workingCopy], deriving every projection from the
   * working copy itself rather than from the stored (saved) ones.
   */
  fun surveyEditorDraftFromWorkingCopyProto(
    workingCopy: SurveyDef,
    acl: SurveyAcl?,
    entities: List<GeospatialEntityItem>,
  ): SurveyEditorDraft {
    val forms = ProtoSurveyMapper.formsFromProto(workingCopy)
    val mapLayers = ProtoSurveyMapper.mapLayersFromProto(workingCopy)
    val config = ProtoSurveyMapper.surveyConfigFromProto(workingCopy, acl)
    val preview = SurveyOverviewMapper.surveyPreviewFromProto(workingCopy, acl, mapLayers, entities)
    return surveyEditorDraftFromProto(
      surveyDef = workingCopy,
      acl = acl,
      surveyPreview = preview,
      forms = forms,
      config = config,
      mapLayers = mapLayers,
      entities = entities,
    )
  }
}

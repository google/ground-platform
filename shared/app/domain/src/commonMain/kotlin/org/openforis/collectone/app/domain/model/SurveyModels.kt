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
package org.openforis.collectone.app.domain.model

import org.openforis.collectone.app.domain.model.editor.Collaborator
import org.openforis.collectone.app.domain.model.editor.CollaboratorRole
import org.openforis.collectone.app.domain.model.editor.PeerDataVisibility
import org.openforis.collectone.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnail
import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.proto.survey.FormConceptLinks
import org.openforis.collectone.proto.survey.FormTemplateOrigin

/** Visual color/feature theme for a survey's fallback map thumbnail. */
enum class MapThumbnailTheme(
  val primaryTerrainHex: Long,
  val secondaryWaterHex: Long,
  val accentPolygonHex: Long,
) {
  RAINFOREST(
    primaryTerrainHex = 0xFF1B5E20,
    secondaryWaterHex = 0xFF0277BD,
    accentPolygonHex = 0xFFA5D6A7,
  ),
  SAVANNA(
    primaryTerrainHex = 0xFF6D4C41,
    secondaryWaterHex = 0xFF00838F,
    accentPolygonHex = 0xFFFFE082,
  ),
  HIGHLAND_AGRI(
    primaryTerrainHex = 0xFF2E7D32,
    secondaryWaterHex = 0xFF1565C0,
    accentPolygonHex = 0xFFC5E1A5,
  ),
  COASTAL_DELTA(
    primaryTerrainHex = 0xFF00695C,
    secondaryWaterHex = 0xFF0288D1,
    accentPolygonHex = 0xFF80CBC4,
  ),
  WATERSHED(
    primaryTerrainHex = 0xFF33691E,
    secondaryWaterHex = 0xFF039BE5,
    accentPolygonHex = 0xFFE6EE9C,
  ),
  PEATLAND(
    primaryTerrainHex = 0xFF3E2723,
    secondaryWaterHex = 0xFF006064,
    accentPolygonHex = 0xFF80DEEA,
  ),
}

/** Represents a survey shared with the current user on the "Download survey" screen. */
data class SurveyPreviewItem(
  val id: String,
  val title: String,
  val description: String,
  val location: String,
  val isDownloaded: Boolean,
  val thumbnailTheme: MapThumbnailTheme = MapThumbnailTheme.SAVANNA,
  val entityCount: Int,
  /** Client-side generated satellite map thumbnail of the area of interest and map features. */
  val thumbnail: SurveyThumbnail = SurveyThumbnail(),
  /**
   * The survey's area (`SurveyDef.map_config.survey_area`), or `null` if it has none. The survey's
   * coordinates are its [SurveyArea.centroid].
   */
  val surveyArea: SurveyArea? = null,
  /**
   * IDs of platform or organization imagery sources enabled for this survey
   * (`SurveyDef.map_config.imagery_source_ids`). Empty means only the default basemaps are offered.
   */
  val imagerySourceIds: List<String> = emptyList(),
  /** Email of the survey's owner (`SurveyDef.owner_id`), or empty if unknown. */
  val ownerEmail: String = "",
  /** Organization the survey belongs to (`SurveyDef.organization_id`), or `null` if personal. */
  val organizationId: String? = null,
  /** Lifecycle state (`SurveyDef.state`); closed and archived surveys are read-only. */
  val state: SurveyLifecycleState = SurveyLifecycleState.PUBLISHED,
  /** When the survey stopped collecting data (ISO 8601 UTC), or `null` while it's published. */
  val closedAt: String? = null,
  /** Answer to "What happened with this data?" (`SurveyDef.outcome`), or `null` if not answered. */
  val outcome: SurveyOutcome? = null,
  /** General access tier (`SurveyAcl.policy`). */
  val sharingPolicy: SharingPolicy = SharingPolicy.RESTRICTED,
  /** Peer data visibility (`SurveyAcl.peer_data_visibility`). */
  val peerDataVisibility: PeerDataVisibility = PeerDataVisibility.ALL,
  /** Whether organizers enabled a custom informed consent step before data collection. */
  val collectorConsentRequired: Boolean = false,
  /** Custom consent text displayed before collecting data when configured. */
  val collectorConsentText: String = "",
  /** Survey-level quota limits and budget overrides (`SurveyDef.quota_limits`). */
  val quotaLimits: QuotaLimitsConfig = QuotaLimitsConfig(),
  /**
   * Default role granted under public, link, and organization policies (`SurveyAcl.default_role`).
   */
  val defaultRole: CollaboratorRole = CollaboratorRole.DATA_COLLECTOR,
  /**
   * Whether this downloaded survey can no longer be synced: it was deleted, or the user lost
   * access. Its local copy and unsent changes stay on the device.
   */
  val isUnavailable: Boolean = false,
) {
  /** Whether the survey is in draft mode and not yet published for field collection. */
  val isDraft: Boolean
    get() = state == SurveyLifecycleState.DRAFT

  /** Whether the survey is closed or archived, so it can't be edited or collect data. */
  val isClosed: Boolean
    get() = state == SurveyLifecycleState.CLOSED || state == SurveyLifecycleState.ARCHIVED

  /** Whether anyone who opens this survey can collect data (`ANYONE_WITH_LINK` or `PUBLIC`). */
  val isOpenToAnyone: Boolean
    get() = sharingPolicy.isOpenToAnyone

  /** Whether anyone who opens this survey can view all collected submissions and map features. */
  val isPublicData: Boolean
    get() = sharingPolicy.isOpenToAnyone && peerDataVisibility == PeerDataVisibility.ALL

  /** Whether anyone can collect data, but participants only see their own submissions. */
  val isPrivateSubmissions: Boolean
    get() = sharingPolicy.isOpenToAnyone && peerDataVisibility == PeerDataVisibility.OWN_ONLY

  /** Whether participants must accept an informed consent notice before collecting data. */
  val requiresCollectorConsent: Boolean
    get() = isPublicData || collectorConsentRequired
}

/** Survey-level form definitions stored alongside a survey's data. */
data class SurveyConfig(
  /** Primary [FormDefinition] of the survey, used by the form runner and workbench. */
  val primaryForm: FormDefinition? = null,
  /** [FormDefinition] for each form in the survey, keyed by form ID. */
  val formsById: Map<String, FormDefinition> = emptyMap(),
  /**
   * Dictionary concepts linked to each form's questions (`SurveyDef.form_concept_links`).
   * Authoritative over the `collectone:concept` attributes in [formsById].
   */
  val formConceptLinks: List<FormConceptLinks> = emptyList(),
  /** Purpose Packs selected for the survey (`SurveyDef.purpose_ids`). */
  val purposeIds: List<String> = emptyList(),
  /** Programs the survey reports to (`SurveyDef.program_ids`). */
  val programIds: List<String> = emptyList(),
  /** Template each form was first populated from (`SurveyDef.form_template_origins`). */
  val formTemplateOrigins: List<FormTemplateOrigin> = emptyList(),
  /** People on the survey's access control list (`SurveyAcl.entries`). */
  val collaborators: List<Collaborator> = emptyList(),
  /** Cached profile of the survey owner (`SurveyAcl.owner_profile`). */
  val ownerProfile: CachedProfile? = null,
)

/** Number of map features and submissions stored for a survey. */
data class SurveyStats(val entityCount: Int, val submissionCount: Int)

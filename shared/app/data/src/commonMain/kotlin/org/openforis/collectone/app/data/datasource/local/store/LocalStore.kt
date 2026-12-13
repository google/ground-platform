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
package org.openforis.collectone.app.data.datasource.local.store

import kotlinx.coroutines.flow.Flow
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.ImpactEvent
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.MutationLogItem
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.SubmissionGeometryPolygon
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.SurveyConfig
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.SurveyStats
import org.openforis.collectone.app.domain.model.UserSettings
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.survey.Organization as OrganizationProto

/**
 * Local data store: the app's single source of truth for survey data.
 *
 * All reads and writes go through this interface. The working copy lives in memory
 * ([InMemoryLocalStore]); where the platform has a local database (mobile), `PersistentLocalStore`
 * also keeps the sync state (outbox, server bases, tokens) on the device. The sync engine pulls
 * remote state into the store and drains the outbox ([LocalStoreTransaction.outbox]) from it
 * (`docs/technical/client/local-data-store.md`).
 *
 * Survey-scoped collections are keyed by survey ID, so data for every survey (not just the active
 * one) lives in the store, and edits survive switching surveys.
 *
 * Reads are observable [Flow]s. Writes happen inside [transaction], which applies all changes
 * atomically and notifies observers once.
 */
interface LocalStore {
  /** All surveys shared with the user, in display order. */
  fun observeSurveys(): Flow<List<SurveyPreviewItem>>

  /**
   * All organizations known to the user (ones they belong to or can discover), in display order.
   */
  fun observeOrganizations(): Flow<List<Organization>>

  /** Organization libraries (concepts, templates, Purpose Packs), keyed by organization ID. */
  fun observeLibraries(): Flow<Map<String, OrganizationLibrary>>

  fun observeForms(surveyId: String): Flow<List<FormPreviewItem>>

  fun observeMapLayers(surveyId: String): Flow<List<MapLayerItem>>

  /** Map features in [surveyId], each joined with its linked submissions. */
  fun observeEntities(surveyId: String): Flow<List<GeospatialEntityItem>>

  /** Submissions in [surveyId] that aren't linked to a map feature. */
  fun observeStandaloneSubmissions(surveyId: String): Flow<List<SubmissionPreviewItem>>

  /** Geometries recorded in submissions in [surveyId]. */
  fun observeSubmissionGeometries(surveyId: String): Flow<List<SubmissionGeometryPolygon>>

  /** Survey-level settings for [surveyId] (for example its primary XForms definition). */
  fun observeSurveyConfig(surveyId: String): Flow<SurveyConfig?>

  /** Survey-level settings for every survey that has them, keyed by survey ID. */
  fun observeSurveyConfigs(): Flow<Map<String, SurveyConfig>>

  /** The Survey editor's draft of [surveyId], or `null` if it has never been edited. */
  fun observeSurveyEditorDraft(surveyId: String): Flow<SurveyEditorDraft?>

  /**
   * The Survey editor's unsaved working-copy draft of [surveyId], or `null` when there is no
   * unsaved working copy.
   */
  fun observeSurveyWorkingCopyDraft(surveyId: String): Flow<SurveyEditorDraft?>

  /** Map feature and submission counts for every survey, keyed by survey ID. */
  fun observeSurveyStats(): Flow<Map<String, SurveyStats>>

  /** Local mutation log (outbox and uploaded history) across all surveys. */
  fun observeMutations(): Flow<List<MutationLogItem>>

  /** Pending mutations waiting to be sent or confirmed, in [PendingMutation.clientSeq] order. */
  fun observeOutbox(): Flow<List<PendingMutation>>

  /** Impact events recorded on this device, oldest first. */
  fun observeImpactEvents(): Flow<List<ImpactEvent>>

  /** Searchable places and landmarks. */
  fun observePlaces(): Flow<List<SurveyPlaceItem>>

  /** Device-level preferences (active survey, user settings, media cache stats). */
  fun observePreferences(): Flow<StoredPreferences>

  /**
   * Runs [block] atomically. Reads inside the block see earlier writes from the same block.
   * Observers are notified once, after the block completes. If [block] throws, no changes are
   * applied. A transaction started inside another transaction on the same store joins it, so use
   * cases can group several repository calls into one atomic change.
   */
  suspend fun <R> transaction(block: suspend LocalStoreTransaction.() -> R): R

  suspend fun clear()
}

/** Read and write access to the store inside a [LocalStore.transaction]. */
interface LocalStoreTransaction {
  // Surveys -------------------------------------------------------------------------------------

  fun surveys(): List<SurveyPreviewItem>

  fun survey(surveyId: String): SurveyPreviewItem? = surveys().firstOrNull { it.id == surveyId }

  /** Inserts or replaces a survey. New surveys are appended. */
  fun upsertSurvey(survey: SurveyPreviewItem)

  /** Replaces the survey with [surveyId] with `transform(existing)`; returns the result. */
  fun updateSurvey(
    surveyId: String,
    transform: (SurveyPreviewItem) -> SurveyPreviewItem,
  ): SurveyPreviewItem? {
    val existing = survey(surveyId) ?: return null
    val updated = transform(existing)
    upsertSurvey(updated)
    return updated
  }

  /**
   * Deletes the survey with [surveyId] and all of its survey-scoped data, including its server
   * bases. Pending mutations are kept; the sync engine decides what happens to them.
   */
  fun deleteSurvey(surveyId: String)

  fun surveyConfig(surveyId: String): SurveyConfig?

  fun putSurveyConfig(surveyId: String, config: SurveyConfig)

  fun surveyEditorDraft(surveyId: String): SurveyEditorDraft?

  fun putSurveyEditorDraft(surveyId: String, draft: SurveyEditorDraft)

  fun surveyWorkingCopyDraft(surveyId: String): SurveyEditorDraft?

  fun putSurveyWorkingCopyDraft(surveyId: String, draft: SurveyEditorDraft?)

  /**
   * Updates the sharing/access settings of [surveyId] across its survey preview, config, and stored
   * drafts without publishing unrelated draft edits.
   */
  fun updateSurveySharing(surveyId: String, sharing: SharingSettings)

  // Organizations -------------------------------------------------------------------------------

  fun organizations(): List<Organization>

  fun organization(organizationId: String): Organization? =
    organizations().firstOrNull { it.id == organizationId }

  /** Inserts or replaces an organization. New organizations are appended. */
  fun upsertOrganization(organization: Organization)

  /** Replaces the organization with [organizationId] with `transform(existing)`; returns it. */
  fun updateOrganization(
    organizationId: String,
    transform: (Organization) -> Organization,
  ): Organization? {
    val existing = organization(organizationId) ?: return null
    val updated = transform(existing)
    upsertOrganization(updated)
    return updated
  }

  /**
   * Deletes an organization and its library. Surveys that belonged to it become personal surveys.
   */
  fun deleteOrganization(organizationId: String)

  // Organization libraries ----------------------------------------------------------------------

  /** Stored libraries, keyed by organization ID. */
  fun libraries(): Map<String, OrganizationLibrary>

  fun library(organizationId: String): OrganizationLibrary? = libraries()[organizationId]

  /** Inserts or replaces the library of [OrganizationLibrary.organizationId]. */
  fun putLibrary(library: OrganizationLibrary)

  /**
   * Deletes the library of [organizationId] (no-op when there is none). The organization and the
   * library's server base are kept; use [putLibraryBase] to forget the base.
   */
  fun deleteLibrary(organizationId: String)

  // Forms ---------------------------------------------------------------------------------------

  fun forms(surveyId: String): List<FormPreviewItem>

  /** Replaces all forms in [surveyId]. */
  fun putForms(surveyId: String, forms: List<FormPreviewItem>)

  // Map layers ----------------------------------------------------------------------------------

  fun mapLayers(surveyId: String): List<MapLayerItem>

  /** Replaces all map layers in [surveyId]. */
  fun putMapLayers(surveyId: String, layers: List<MapLayerItem>)

  // Map features (entities) ---------------------------------------------------------------------

  /** Map features in [surveyId], each joined with its linked submissions. */
  fun entities(surveyId: String): List<GeospatialEntityItem>

  fun entity(surveyId: String, entityId: String): GeospatialEntityItem?

  /** Number of map features in [surveyId]. */
  fun entityCount(surveyId: String): Int

  /**
   * Inserts or replaces [entities] in [surveyId] together with their linked submissions. The
   * entity's `submissions` list becomes the complete, ordered list of submissions linked to it. New
   * entities are appended.
   */
  fun upsertEntities(surveyId: String, entities: List<GeospatialEntityItem>)

  fun upsertEntity(surveyId: String, entity: GeospatialEntityItem) =
    upsertEntities(surveyId, listOf(entity))

  /** Replaces all map features (and their linked submissions) in [surveyId]. */
  fun putEntities(surveyId: String, entities: List<GeospatialEntityItem>)

  fun deleteEntity(surveyId: String, entityId: String)

  // Submissions ---------------------------------------------------------------------------------

  fun standaloneSubmissions(surveyId: String): List<SubmissionPreviewItem>

  /** Replaces all standalone submissions in [surveyId]. */
  fun putStandaloneSubmissions(surveyId: String, submissions: List<SubmissionPreviewItem>)

  /** Total number of submissions in [surveyId], linked and standalone. */
  fun submissionCount(surveyId: String): Int

  fun submissionGeometries(surveyId: String): List<SubmissionGeometryPolygon>

  /** Replaces all submission geometries in [surveyId]. */
  fun putSubmissionGeometries(surveyId: String, geometries: List<SubmissionGeometryPolygon>)

  // Mutations (outbox) --------------------------------------------------------------------------

  fun mutations(): List<MutationLogItem>

  /** Replaces the whole mutation log. */
  fun putMutations(mutations: List<MutationLogItem>)

  // Outbox and server bases --------------------------------------------------------------------

  /** Pending mutations in [PendingMutation.clientSeq] order. */
  fun outbox(): List<PendingMutation>

  /** Replaces the outbox. Entries are stored in [PendingMutation.clientSeq] order. */
  fun putOutbox(mutations: List<PendingMutation>)

  /** Last server copies of [surveyId]'s revisions and ACL, or `null` if never received. */
  fun surveyBase(surveyId: String): SurveyBase?

  /** Stores (or with `null`, forgets) the server copies of [surveyId]. */
  fun putSurveyBase(surveyId: String, base: SurveyBase?)

  /** Last server copies of the entities in [surveyId], keyed by entity ID. */
  fun entityBases(surveyId: String): Map<String, EntityRecord>

  fun entityBase(surveyId: String, entityId: String): EntityRecord? =
    entityBases(surveyId)[entityId]

  /** Stores (or with `null`, forgets) the server copy of one entity. */
  fun putEntityBase(surveyId: String, entityId: String, record: EntityRecord?)

  /** Last server copies of the submissions in [surveyId], keyed by submission ID. */
  fun submissionBases(surveyId: String): Map<String, SubmissionRecord>

  fun submissionBase(surveyId: String, submissionId: String): SubmissionRecord? =
    submissionBases(surveyId)[submissionId]

  /** Stores (or with `null`, forgets) the server copy of one submission. */
  fun putSubmissionBase(surveyId: String, submissionId: String, record: SubmissionRecord?)

  /** Last server copy of an organization, or `null` if never received. */
  fun organizationBase(organizationId: String): OrganizationProto?

  /** Stores (or with `null`, forgets) the server copy of an organization. */
  fun putOrganizationBase(organizationId: String, record: OrganizationProto?)

  /** Last server copy of an organization's library, or `null` if never received. */
  fun libraryBase(organizationId: String): OrganizationLibraryRecord?

  /** Stores (or with `null`, forgets) the server copy of an organization's library. */
  fun putLibraryBase(organizationId: String, record: OrganizationLibraryRecord?)

  // Sync state ----------------------------------------------------------------------------------

  fun syncState(): SyncState

  fun putSyncState(state: SyncState)

  fun updateSyncState(transform: (SyncState) -> SyncState): SyncState {
    val updated = transform(syncState())
    putSyncState(updated)
    return updated
  }

  // Impact events -------------------------------------------------------------------------------

  /** Impact events recorded on this device, oldest first (append-only). */
  fun impactEvents(): List<ImpactEvent>

  fun putImpactEvents(events: List<ImpactEvent>)

  // Places --------------------------------------------------------------------------------------

  fun places(): List<SurveyPlaceItem>

  fun putPlaces(places: List<SurveyPlaceItem>)

  // Preferences ---------------------------------------------------------------------------------

  fun preferences(): StoredPreferences

  fun putPreferences(preferences: StoredPreferences)

  fun updatePreferences(transform: (StoredPreferences) -> StoredPreferences): StoredPreferences {
    val updated = transform(preferences())
    putPreferences(updated)
    return updated
  }
}

/** Device-level preferences stored in the [LocalStore]. */
data class StoredPreferences(
  val activeSurveyId: String = "",
  val userSettings: UserSettings = UserSettings(),
  val uploadedMediaCacheSizeLabel: String = "0 MB",
  val uploadedMediaFileCount: Int = 0,
  /** Version of the initial sync snapshot stored locally, or 0 if never synced. */
  val initialSyncVersion: Int = 0,
)

<!--
  Copyright 2026 The Collect One Authors.

  Licensed under the Apache License, Version 2.0 (the "License");
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at

      https://www.apache.org/licenses/LICENSE-2.0

  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an "AS IS" BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.
-->

# Introduction

The Open Foris Collect One (`openforis.collectone.v1.survey` and `openforis.collectone.v1.data`) data
model specification defines the strongly typed Protocol Buffer (`proto3`)
schemas governing survey administration, geospatial entity registries, access
control lists (ACLs), tiered quotas, field data submissions, and append-only
audit trails. These protocol buffer definitions serve as the canonical schemas
for both **data storage** (persistent server database records and offline client
caches) and **RPCs** (client-server synchronization and service-to-service
communication).

While [ProtoForms](../forms/00-introduction.md)
(`openforis.collectone.v1.forms`) defines individual form definitions (`FormDef`) and
form submission records (`RecordInstance`) with full XForms round-trip
compatibility, the `openforis.collectone.v1.survey` and `openforis.collectone.v1.data`
packages provide the higher-level multi-form survey workspace, spatial indexing,
and operational records that power Open Foris Collect One web and mobile applications.

## Package and File Architecture

All Open Foris Collect One schemas reside under `shared/protos/` and are organized into
modular `.proto` files across nine packages: `openforis.collectone.v1.common` (shared
primitives), `openforis.collectone.v1.survey` (survey definitions, organizations, and
metadata), `openforis.collectone.v1.forms` (form definitions and records),
`openforis.collectone.v1.data` (operational user data records),
`openforis.collectone.v1.library` (concepts, templates, and Purpose Packs),
`openforis.collectone.v1.earthengine` (Earth Engine expression graphs),
`openforis.collectone.v1.feedback` (in-app feedback reports),
`openforis.collectone.v1.sync` (batched multi-scope delta sync), and
`openforis.collectone.v1.userdata` (mobile sync state, client version policy, and server
seeds). The files in `common`, `survey`, and `data` cover:

*   **`common/audit_info.proto`**, **`common/concept_ref.proto`**, and
    **`common/geometry.proto`** (`openforis.collectone.v1.common`): Shared primitives
    imported across packages — resource provenance (`AuditInfo`), dictionary links
    (`ConceptRef`), and canonical GeoJSON vector geometry (`Geometry`, `GeometryType`,
    `Position`, `BoundingBox`).
*   **`survey/survey_def.proto`** (`openforis.collectone.v1.survey`): Defines
    `SurveyDef` (the root survey container), `SurveyOverview`, `SurveyThumbnailFeature`,
    `SurveyOutcome`, and `SurveyState`. The messages it holds are in files of the same
    package: form launch, platform availability, template provenance, and concept links
    (`FormLaunchConfig`, `FormAvailability`, `FormTemplateOrigin`, `FormConceptLinks`)
    in `survey/form_launch_config.proto`; Entity Dataset schemas (`EntityDatasetDef`,
    `DataTableRow`, `ImportProvenance`, `EntityPropertyDefinition`, `GeometryStyle`) in
    `survey/entity_dataset_def.proto`; sampling designs (`SamplingDesign`,
    `SubPlotDesign`) in `survey/sampling_design.proto`; and map visualization
    (`MapConfig`, `SurveyArea`, `SurveyAreaSource`, `LayerDef`, `FormGeometrySource`) in
    `survey/map_config.proto`.
*   **`survey/acl.proto`** (`openforis.collectone.v1.survey`): Defines standalone
    access control and quota models (`SurveyAcl`, `AclEntry`, `CachedProfile`, `Role`,
    `SharingPolicy`, `PeerDataVisibility`, `QuotaTier`, `QuotaLimits`) using unique user
    identifiers (e.g., Firebase Auth UIDs).
*   **`survey/organization.proto`** (`openforis.collectone.v1.survey`): Defines
    `Organization`, the optional multi-tenant owner of surveys
    (`SurveyDef.organization_id`), its optional profile (`OrganizationType`
    and ISO 3166-1 alpha-2 `country_code`), its opt-out from platform-wide
    impact aggregates (`exclude_from_platform_aggregates`), per-organization
    `quota_limits`, platform-level `OrganizationCreationPolicy`, custom imagery
    sources (`ImagerySource` with `XyzTileSource` and admin-only
    `EarthEngineTileSource`), and its memberships (`OrganizationMember` with
    `OrganizationRole` Member / Manager and `MembershipStatus`).
*   **`survey/survey_service.proto`**, **`survey/organization_service.proto`**, and
    **`survey/geo_data_service.proto`** (`openforis.collectone.v1.survey`): Define the
    `SurveyService`, `OrganizationService`, and `GeoDataService` gRPC services (survey
    and organization CRUD/delta sync, invite acceptance, overlay tile resolution, and
    Earth Engine plot statistics, time series, and scene tiles).
*   **`data/entity_record.proto`** (`openforis.collectone.v1.data`): Defines
    `EntityRecord` (a persistent, versioned tabular or geospatial entity instance within
    an Entity Dataset), `PlotLock`, `QualityRollup`, and `EntityConflict`.
*   **`data/submission_record.proto`** (`openforis.collectone.v1.data`): Defines
    `SubmissionRecord` (a finalized, versioned form submission transaction linked to a
    survey, form, and optional entity, embedding either a reflection-free
    `openforis.collectone.v1.forms.RecordInstance` or raw protobuf bytes), along with
    `ReviewStatus`, `SubmissionFieldEntryDef`, `SubmissionMediaDef`, and
    `SubmissionGeometryPolygonDef`.
*   **`data/audit_record.proto`** and **`data/audit_queries.proto`**
    (`openforis.collectone.v1.data`): Define `AuditRecord`, `FieldDelta`, and
    `ListAuditRecords` request/response messages for platform-wide append-only mutation
    auditing. (Resource-level `AuditInfo` lives in `common/audit_info.proto`.)
*   **`data/impact_event.proto`**, **`data/impact_aggregate.proto`**, and
    **`data/impact_queries.proto`** (`openforis.collectone.v1.data`): Define
    `ImpactEvent`, `ImpactAggregate`, and the impact recording and query RPC messages.
*   **`data/place_record.proto`**, **`data/plot_lock.proto`**,
    **`data/media_transfer.proto`**, and **`data/mutation_log.proto`**
    (`openforis.collectone.v1.data`): Define `PlaceRecord` (place search),
    `AcquirePlotLock` / `ReleasePlotLock` (collaborative desk interpretation leases),
    `PrepareMediaUpload` / `GetMediaDownloadUrl` (signed media transfer URLs), and
    `MutationLogRecord` / `AppliedMutationWatermark` (upload logs and client watermarks).
*   **`data/data_mutation.proto`**, **`data/entity_queries.proto`**,
    **`data/submission_queries.proto`**, and **`data/data_service.proto`**
    (`openforis.collectone.v1.data`): Define `DataMutation` (`EntityMutation`,
    `SubmissionMutation`), entity and submission query/delta sync messages
    (`EntityCluster`, `QueueFilterMode`), and the `DataService` gRPC service.

## Design Principles

1.  **Separation of Form Definition and Survey Context**: Individual forms
    (`openforis.collectone.v1.forms.FormDef`) remain portable, XForms-compatible
    definitions that can be shared or exported independently, while `SurveyDef`
    groups multiple forms together with shared lookup tables, map layers, and
    organizational policies.
2.  **Unique User Identity**: All ownership, ACL, and audit fields reference
    immutable user identifiers (such as Firebase Auth UIDs) rather than mutable
    email addresses (`AclEntry` and `OrganizationMember` also record `email`
    for pending invitations until the invitee signs in and binds their
    `user_id`).
3.  **Reflection-Free Runtime Compatibility**: Operational submission records
    directly embed `openforis.collectone.v1.forms.RecordInstance` so mobile, web, and
    server runtimes can process data without dynamic schema compilation or
    protobuf reflection.
4.  **Built-in Spatial & Environmental Traceability**: First-class support for
    local GeoID generation and automated compliance reporting (e.g., EUDR
    deforestation regulations).

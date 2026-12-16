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

# Open Foris Collect One Data Model

The Open Foris Collect One data model is defined as Protocol Buffer (`proto3`) schemas under [`shared/protos/`](../../../shared/protos/) across **9 packages** (48 `.proto` files). Each `openforis.collectone.v1.<name>` proto package sets `option java_package = "org.openforis.collectone.proto.<name>";` so Wire generates Kotlin classes under `org.openforis.collectone.proto.*` while keeping wire, gRPC, and Spanner proto type names unchanged:

| Package | Responsibility |
| :--- | :--- |
| **`openforis.collectone.v1.common`** | Shared cross-package primitives: `AuditInfo`, canonical GeoJSON `Geometry` / `Position` / `BoundingBox`, and `ConceptRef`. |
| **`openforis.collectone.v1.survey`** | Surveys (`SurveyDef`, `SurveyOverview`), map configuration (`MapConfig`, `LayerDef`), entity datasets (`EntityDatasetDef`, `SamplingDesign`), access control and quotas (`SurveyAcl`, `QuotaLimits`), organizations and imagery sources (`Organization`, `ImagerySource`), and gRPC services (`SurveyService`, `OrganizationService`, `GeoDataService`). |
| **`openforis.collectone.v1.forms`** | XForms/XLSForm-compatible form definitions (`FormDef`, `ModelDef`, `ViewDef`) and reflection-free submission payloads (`RecordInstance`). |
| **`openforis.collectone.v1.data`** | Operational records (`EntityRecord`, `SubmissionRecord`, `AuditRecord`, `ImpactEvent`, `ImpactAggregate`, `PlaceRecord`, `PlotLock`, `MutationLogRecord`), mutations (`DataMutation`), media transfers, and `DataService`. |
| **`openforis.collectone.v1.library`** | Organization-owned concepts (`ConceptDef`), form templates (`FormTemplateDef`), Purpose Packs and starter templates (`PurposePackDef`, `StarterTemplateDef`), export profiles (`ExportProfileDef`), `OrganizationLibraryRecord`, and `LibraryService`. |
| **`openforis.collectone.v1.earthengine`** | Google Earth Engine REST API v1 `Expression` computation graphs stored in `EarthEngineTileSource`. |
| **`openforis.collectone.v1.feedback`** | In-app bug/improvement reporting (`FeedbackReport`, `FeedbackMutation`, `DeviceDiagnostics`, triage enums) and `FeedbackService`. |
| **`openforis.collectone.v1.sync`** | Batched multi-scope delta catch-up (`SyncScope`, `ScopeCursor`, `ScopeChanges`, `SyncService.SyncChanges`). |
| **`openforis.collectone.v1.userdata`** | Offline mobile sync persistence (`ClientSyncState`, `PendingMutationRecord`), mobile version policy (`ClientVersionService`, `ClientVersionPolicy`), and server startup fixtures (`UserDataSeed`). |

At its core, the model separates **Current State** (**Map layers** and **Data tables**, represented by `EntityDatasetDef` and `EntityRecord`) from **Immutable Transactions** (**Forms** and **Submissions**, represented by `FormDef` and `SubmissionRecord`).

## Entity Relationship Overview

```mermaid
flowchart TD
  SurveyDef["SurveyDef
  Collect One: Survey"]
  EntityDatasetDef["EntityDatasetDef
  Collect One: Map layer or Data table"]
  EntityRecord["EntityRecord
  Collect One: Map feature or Table row"]
  FormDef["FormDef
  Collect One: Form"]
  SubmissionRecord["SubmissionRecord
  Collect One: Submission"]

  SurveyDef -->|"1:N contains"| FormDef
  SurveyDef -->|"1:N defines"| EntityDatasetDef

  EntityDatasetDef -->|"1:N stores"| EntityRecord

  FormDef -.->|"looks up choices"| EntityDatasetDef
  FormDef ==>|"1:N produces"| SubmissionRecord
  SubmissionRecord ==>|"N:1 logs history & updates state"| EntityRecord

  classDef survey fill:#E8F0FE,stroke:#1A73E8,stroke-width:2px,color:#174EA6;
  classDef forms fill:#FEF7E0,stroke:#B06000,stroke-width:2px,color:#B06000;
  classDef entities fill:#E6F4EA,stroke:#137333,stroke-width:2px,color:#0D652D;
  classDef data fill:#F3E8FD,stroke:#7627BB,stroke-width:2px,color:#681DA8;

  class SurveyDef survey;
  class FormDef forms;
  class EntityDatasetDef,EntityRecord entities;
  class SubmissionRecord data;
```

## Collect One Concept Mapping

| Schema Message | Collect One Concept | Description |
| :--- | :--- | :--- |
| **`SurveyDef`** | **Survey** | Top-level project container managing survey configuration, forms, map layers, data tables, and access control. |
| **`FormDef`** | **Form** | Questionnaire and encounter definition specifying questions, sections, skip logic, and validation rules *(replaces Ground 1.0 "Job")*. |
| **`EntityDatasetDef`** | **Map layer** (spatial) / **Data table** (tabular) | Master dataset schema defining attributes and geometry types for persistent real-world entities *(replaces Ground 1.0 "Site table")*. |
| **`EntityRecord`** | **Map feature** / **Table row** | Persistent real-world spatial feature (point, line, polygon) on the map or row in a data table, maintaining current state and workflow status *(replaces Ground 1.0 "Site / Location of Interest")*. |
| **`SubmissionRecord`** | **Submission** | Immutable historical encounter record capturing submitted answers, GPS coordinates, device metadata, and timestamps. Linked `N:1` to an `EntityRecord` to form its chronological timeline. |

## Core Relationships

- **Forms and Datasets (`FormDef` → `EntityDatasetDef`)**: Forms declare dataset writes through `EntityDeclaration` (`create_condition` to create new entities, `update_condition` to update an existing entity's properties and workflow status, or both) and `FieldBinding.entity_saveto`, or perform read-only choice lookups (`select_one_from_file`).
- **Submissions and Entities (`SubmissionRecord` → `EntityRecord`)**: Each completed form creates an immutable `SubmissionRecord`. When linked to an entity via `entity_id`, multiple submissions accumulate into that entity's chronological history timeline while updating its current attributes. Standalone forms produce submissions with no target entity.

## Model Specification Index

### Survey Configuration (`openforis.collectone.v1.survey`)

- **[Introduction](survey/00-introduction.md)**: Architectural overview of `openforis.collectone.v1.common`, `openforis.collectone.v1.survey`, and `openforis.collectone.v1.data` (including `SurveyService`, `OrganizationService`, `GeoDataService`, and `DataService`).
- **[Survey Structure](survey/01-survey-structure.md)**: `SurveyDef`, `SurveyOverview`, `SurveyThumbnailFeature`, lifecycle states (`SurveyState`), `FormLaunchConfig`, `FormAvailability`, `FormTemplateOrigin`, and `FormConceptLinks`.
- **[Entity Datasets and Schemas](survey/02-entity-datasets.md)**: `EntityDatasetDef`, `EntityType` (`ENTITY_TYPE_TABULAR` vs. `ENTITY_TYPE_GEOSPATIAL`), `EntityPropertyDefinition`, `DataTableRow`, `SamplingDesign`, and `SubPlotDesign`.
- **[Maps, Layers, and Geometry Styling](survey/03-maps.md)**: `MapConfig`, `SurveyArea`, `LayerDef`, `GeometryStyle`, `simplestyle-spec` overrides, and `ImagerySource` references.
- **[Access Control Lists and Quotas](survey/04-access-control-and-quotas.md)**: `SurveyAcl`, `AclEntry`, `Role`, `SharingPolicy`, `PeerDataVisibility`, `Organization`, `OrganizationCreationPolicy`, `QuotaTier`, and `QuotaLimits`.

### Form Definitions & ProtoForms (`openforis.collectone.v1.forms`)

- **[Introduction](forms/00-introduction.md)**: ProtoForms overview and XForms/XLSForm round-trip compatibility.
- **[Structure](forms/01-structure.md)**: `FormDef`, `ModelDef`, `ViewDef`, and `RecordInstance` hierarchy.
- **[Namespaces](forms/02-namespaces.md)**: XML namespace preservation for XForms round-tripping.
- **[Instances](forms/03-instances.md)**: `PrimaryInstance`, `RecordSchema`, `FieldDefinition`, and `SecondaryInstance`.
- **[Bindings](forms/04-bindings.md)**: `FieldBinding` data types, skip logic, calculations, constraints, preloads, and `entity_saveto`.
- **[Body & Controls](forms/05-body.md)**: `ControlDef`, `ControlType`, `ChoiceItem`, `ItemsetDef`, and `GeoConfig`.
- **[Groups](forms/06-groups.md)** & **[Repeats](forms/07-repeats.md)**: `GroupDef` and `RepeatDef` containers.
- **[Events & Actions](forms/08-events.md)**: `ActionDef` and lifecycle `EventType` triggers.
- **[Translations](forms/09-translations.md)**, **[Media](forms/10-media.md)**, & **[URIs](forms/11-uri.md)**: `TranslationCatalog`, `LocalizedString`, `MediaRef`, and `jr://` URIs.
- **[Submission Configuration](forms/12-submission.md)**: `SubmissionConfig`.
- **[Experimental Features](forms/13-experimental.md)**: Extension ranges, `experimental_` field naming, and `google.protobuf.Struct` custom payloads.
- **[Compact Representation](forms/14-compact-representation.md)**: Compact SMS/text serialization.
- **[Future Roadmap](forms/15-future.md)**: Streaming submission protocol, CEL expressions, bidirectional converters, columnar ingestion, and WebAssembly runtime.
- **[Client Audit Logs](forms/17-client-audit-logs.md)**: Question-level interaction telemetry (`AuditConfig`, `AuditLog`).
- **[Entities](forms/18-entities.md)**: `EntityDeclaration`, `EntityPropertyMapping`, and `EntitySyncMetadata`.

### Operational Data, Provenance & Geometry (`openforis.collectone.v1.data` & `openforis.collectone.v1.common`)

- **[Entity Records](data/01-entity-records.md)**: `EntityRecord` stateful instances, geometries, properties, `PlotLock`, `QualityRollup`, `EntityConflict`, and `geo_id`.
- **[Submission Records](data/02-submission-records.md)**: `SubmissionRecord` transactions, `RecordMetadata`, `RecordInstance` payloads, `ReviewStatus`, `SubmissionGeometryPolygonDef`, and `SubmissionMediaDef`.
- **[Audit Records and Provenance](data/03-audit-records.md)**: `AuditRecord` and `FieldDelta` mutation history (`openforis.collectone.v1.data`), `common.AuditInfo` (`openforis.collectone.v1.common`), and `MutationLogRecord`.
- **[Impact Events and Survey Outcomes](data/04-impact-events.md)**: `ImpactEvent` and `ImpactAggregate` (`openforis.collectone.v1.data`), `survey.SurveyOutcome` (`openforis.collectone.v1.survey`), and export profile field mapping.
- **[Geometry](data/05-geometry.md)**: The canonical GeoJSON `common.Geometry`, `Position`, and `BoundingBox` (`openforis.collectone.v1.common`) of map features, layers, and survey areas, derived display text, and migration from older rows.

Additional `openforis.collectone.v1.data` schemas define `DataService`, `DataMutation` (`EntityMutation`, `SubmissionMutation`), `PlaceRecord`, `PlotLock` RPCs, `MediaTransfer` RPCs (`PrepareMediaUpload`, `GetMediaDownloadUrl`), `MutationLogRecord` / `AppliedMutationWatermark`, `EntityCluster`, and `QueueFilterMode`.

### Library & Dictionary (`openforis.collectone.v1.library`)

- **[Introduction](library/00-introduction.md)**: Organization libraries, the global "All users" library, resolution rules, permissions, `OrganizationLibraryRecord`, and `LibraryService`.
- **[Concepts and the Dictionary](library/01-concepts.md)**: `ConceptDef`, `CodeList`, IDs and versioning, `common.ConceptRef` (`openforis.collectone.v1.common`) field linking, and XForms/XLSForm serialization.
- **[Templates and Purpose Packs](library/02-templates-and-purpose-packs.md)**: `FormTemplateDef`, `PurposePackDef`, `StarterTemplateDef`, `ExportProfileDef`, survey purposes, and hiding global entries.

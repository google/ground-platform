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

The Open Foris Collect One **library** (`openforis.collectone.v1.library`) defines reusable,
organization-owned building blocks for survey design and impact measurement:

*   **Concepts** (the **dictionary**): standard field definitions with a
    meaning, data type, unit, code list, aggregation rule, privacy class, and
    goal mapping. Form questions link to concepts so answers can be aggregated
    across surveys regardless of question wording or language.
*   **Form templates**: reusable forms whose questions may already be linked to
    concepts.
*   **Purpose Packs**: the purposes offered at survey creation ("What will this
    data be used for?"). Each bundles one or more templates with validation
    presets, export profiles, and goal mapping.
*   **Export profiles**: named exports with a fixed schema (e.g., EUDR GeoJSON).

See [Impact Measurement](../../../product/impact-measurement.md) for the
product rationale.

## Organization Libraries

Every [`Organization`](../survey/00-introduction.md) owns a library. The
synthetic **"All users"** organization (reserved ID `00000000-0000-4000-8000-000000000001`) owns the **global
library**, which applies to every survey on the deployment. This mirrors how
platform-wide imagery sources are already held by "All users" and combined with
organization-specific sources.

```mermaid
flowchart TD
  Global["All users library (global)"]
  OrgA["Organization A library"]
  OrgB["Organization B library"]
  SurveyA["Survey in Organization A"]
  SurveyB["Survey in Organization B"]
  Personal["Personal survey (no organization)"]

  Global --> SurveyA
  OrgA --> SurveyA
  Global --> SurveyB
  OrgB --> SurveyB
  Global --> Personal
```

## Resolution

When a survey is opened in the Web Console, its **resolved library** is
computed client-side by `ResolveLibraryUseCase` as follows:

*   **Survey in an organization**: the organization's entries, followed by the
    global entries, minus any global templates or Purpose Packs the
    organization has hidden (see
    [Templates and Purpose Packs](02-templates-and-purpose-packs.md#hiding-global-entries)),
    also hiding global Purpose Packs whose templates are all hidden.
*   **Personal survey (no organization)**: global entries only.

> **Note on `LibraryService.GetResolvedLibrary`:** The server RPC merges the
> global `"All users"` bundle followed by the organization's bundle without
> filtering `hidden_global_entry_ids`; clients apply the full ordering and
> hiding rules locally via `ResolveLibraryUseCase`.

The following rules keep resolution simple and unambiguous:

*   **One-way references**: organization entries may reference global concepts,
    templates, and export profiles. Global entries never reference organization
    entries.
*   **No shadowing**: organization entry IDs always carry the prefix
    `org.<organization_id>.`, so an organization cannot redefine a global ID
    such as `eudr.commodity`. The prefix also makes every reference
    self-describing.
*   **Moving a survey between organizations**: references to the previous
    organization's concepts are preserved but reported by the form validator.
    Editors can copy the referenced concepts into the new organization's
    library to resolve them.

The library is loaded only by the Web Console (online-only) — in the Survey
Designer as well as in Dashboard exports (export profiles) and Impact
dashboards. Mobile clients never load the library; they only carry concept
references embedded in forms, which the form engine ignores at runtime.

## Permissions

| Library | Who can edit | Notes |
| :--- | :--- | :--- |
| Organization library | Active `ORGANIZATION_ROLE_MANAGER` members of the organization | Same role that manages members and imagery sources |
| Global library ("All users") | Active `ORGANIZATION_ROLE_MANAGER` members of "All users" | These Managers are the deployment's platform administrators |

"All users" membership has the following special rules:

*   **Implicit membership**: every user is implicitly a read-only member of "All
    users". Users cannot leave, request to join, or be invited with the `ORGANIZATION_ROLE_MEMBER`
    role, and the organization is not listed in the public directory.
*   **Platform administrator scope**: active `ORGANIZATION_ROLE_MANAGER` members of "All users"
    have `isAdmin = true` across the server and clients, granting full platform
    administrator privileges — including `ROLE_SURVEY_ORGANIZER` (`OWNER`) access on
    every survey (across all organizations and personal accounts), management of
    every organization, read access to every library, curation of global library
    entries and platform-wide imagery sources, and management of platform-wide
    `QuotaLimits`, `OrganizationCreationPolicy`, `ClientVersionPolicy`, and
    `FeedbackService` report triage.
*   **Bootstrap**: the first "All users" Manager is set by deployment
    configuration. After that, the standard invitation flow and the rule that
    the last Manager cannot be removed or demoted apply.
*   **Server-side enforcement**: writes to the global library are authorized by
    server-side rules, not only by the client UI.

## Lifecycle and Auditing

*   All four library entry types (`ConceptDef`, `FormTemplateDef`,
    `PurposePackDef`, and `ExportProfileDef`) carry a `LibraryStatus status`
    (`LIBRARY_STATUS_DRAFT`, `LIBRARY_STATUS_STABLE`, `LIBRARY_STATUS_DEPRECATED`). New global entries start as `LIBRARY_STATUS_DRAFT` and
    are published explicitly. Deprecated entries are hidden from pickers and
    autocomplete, while existing references keep working.
*   All library mutations are recorded in the audit log
    ([Audit Records and Provenance](../data/03-audit-records.md)).
*   On a new deployment, the global library is bootstrapped from the seed files
    `shared/assets/library/<vocabulary>.textproto` (vocabularies `core`,
    `eudr`, `ferm`, `pame`, `iplc`, `lulc`, and `timber`). Each file is one
    `LibraryBundle` and omits `organization_id`, which the loader sets to the
    "All users" organization. After bootstrap, the "All users" library is the
    source of truth.

## Package and File Architecture

Library schemas reside under `shared/protos/library/` in the
`openforis.collectone.v1.library` package:

*   **`library/concept.proto`**: `LocalizedText`, `ConceptDef`, `CodeList`,
    `CodeListItem`, `Aggregation`, `PrivacyClass`, `Pillar`, and
    `LibraryStatus`.
*   **`library/template.proto`**: `FormTemplateDef`.
*   **`library/purpose_pack.proto`**: `PurposePackDef`, `StarterTemplateDef`,
    and `ExportProfileDef`.
*   **`library/library_settings.proto`**: `OrganizationLibrarySettings`.
*   **`library/library_bundle.proto`**: `LibraryBundle`, a set of entries
    exchanged as one unit: the top-level message of each seed file, and of
    library imports and exports.
*   **`library/library_service.proto`**: `OrganizationLibraryRecord` (combining
    a `LibraryBundle`, `OrganizationLibrarySettings`, monotonic `version`,
    `is_deleted`, and `commit_timestamp`), `LibraryMutation`, and the
    `LibraryService` gRPC service (`GetLibrary`, `GetResolvedLibrary`,
    `ListLibraries`, `SearchConcepts`, and `MutateLibrary`).

```protobuf
message LibraryBundle {
  repeated ConceptDef concepts = 1;
  repeated FormTemplateDef form_templates = 2;
  repeated PurposePackDef purpose_packs = 3;
  repeated ExportProfileDef export_profiles = 4;
}
```

`LibraryTextProtoSerializer` (in `shared/core`) reads and writes bundles and
library settings as Protocol Buffer Text Format.

On the server (`server/src/main/resources/spanner/schema.sql`), each
organization's library is stored in Cloud Spanner rather than inline on
`Organization`:

*   **`OrganizationLibraries`** (`PRIMARY KEY (OrganizationId), INTERLEAVE IN
    PARENT Organizations ON DELETE CASCADE`): stores one
    `OrganizationLibraryRecord` proto column per organization alongside its
    commit timestamp (`CommitTs`).
*   **`LibraryConcepts`** (`PRIMARY KEY (OrganizationId, ConceptId), INTERLEAVE
    IN PARENT OrganizationLibraries ON DELETE CASCADE`): fans out each
    library's `ConceptDef` entries in the same transaction with a
    `LibraryConceptsSearch` substring search index to serve
    `LibraryService.SearchConcepts`.

## Specification Index

*   **[Concepts and the Dictionary](01-concepts.md)**: `ConceptDef`, code lists,
    IDs and versioning, linking form fields (`ConceptRef`), and XForms/XLSForm
    serialization.
*   **[Templates and Purpose Packs](02-templates-and-purpose-packs.md)**:
    `FormTemplateDef`, `PurposePackDef`, `ExportProfileDef`, survey purposes,
    and hiding global entries.

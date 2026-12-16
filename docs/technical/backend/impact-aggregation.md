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

# Impact Aggregation and Spatial Overlays

Authors: [Gino Miceli](https://github.com/gino-m) \
Status: Implemented (partial — shared aggregation and web dashboards shipped; backend job, Spanner tables, and overlays planned) \
Last modified: 2026-12-13

## Summary

This document specifies how Collect One turns field data into impact figures:
deterministic **aggregation logic** that rolls up dictionary-linked answers,
impact events, and survey outcomes into privacy-safe aggregates, a planned
scheduled **backend aggregation job** storing precomputed rows in Cloud Spanner,
and a planned optional **spatial overlay pipeline** that intersects deduplicated
map features with authoritative reference layers (protected areas, forest
baselines, Indigenous and community lands, administrative boundaries, ecosystem
integrity) using Google Earth Engine. Aggregates power the organization, survey,
and global impact dashboards described in
[Impact Measurement](../../product/impact-measurement.md).

**Current implementation status:**

*   **Shipped:** The shared Kotlin Multiplatform aggregation engine
    (`:shared:core`, `ImpactAggregator.run`), the `ImpactAggregate` /
    `GetImpactAggregates` protos, `Organization.exclude_from_platform_aggregates`,
    and the web console Impact views and PDF summaries (`:shared:web:domain`
    and `:shared:web:impact`, computing client-side over synced data).
*   **Temporary backend stub:** `DataService.GetImpactAggregates` currently runs
    a live `METRIC_FEATURES`-only sum (`run_id = "run-static-1"`) restricted to
    platform administrators, survey organizers, and organization managers.
*   **Planned (not yet implemented):** The scheduled backend aggregation job,
    Spanner `ImpactAggregateRuns` / `ImpactAggregates` tables, and the Earth
    Engine spatial overlay pipeline. (Collect One's existing Earth Engine
    integration in `GeoDataService` serves on-demand map imagery overlays,
    elevation, population, and Landsat/Sentinel time series for the **Time
    Series & Imagery** panel — separate from the planned batch impact overlays
    below.)

The design keeps raw geometries and answers inside each organization's scope,
publishes only thresholded aggregates beyond it, and leaves hosting, data
processing terms, and reference-layer licensing as explicit decisions.

## Goals and Non-Goals

### Goals

*   Compute per-concept aggregates at survey, organization, country, global,
    and grid-cell scope, honoring each concept's `aggregation`, `privacy_class`,
    and owning library.
*   Count each real-world plot once, using GeoID deduplication across
    monitoring waves, surveys, and organizations.
*   Roll up impact events (`ImpactEvent`) and survey outcomes (`SurveyOutcome`)
    and compute the 1–5 attribution score per survey.
*   Produce overlay statistics (e.g., hectares inside protected areas) without
    publishing any feature geometry.
*   Share aggregation logic with the clients so dashboards behave the same in
    the web console and the backend.

### Non-Goals

*   Real-time dashboards. Daily freshness is sufficient.
*   Carbon accounting or tCO₂e estimation. Those are separate, methodology-
    specific analyses that may consume these aggregates later.
*   Public raw-data APIs. Only aggregates leave an organization's scope.
*   Sponsor digests (deferred).

## Inputs

<!-- mdformat off -->

| Input | Source | Used for |
| :--- | :--- | :--- |
| Map features (current state) | `EntityRecord` (`openforis.collectone.v1.data`) | Geometry, GeoID, property values |
| Concept links | `SurveyDef.form_concept_links`, `EntityPropertyDefinition.concept_ref` | Which properties carry which concepts |
| Concept definitions | Organization libraries (`ConceptDef`) | Aggregation rule, privacy class, goals, code lists |
| Survey context | `SurveyDef` (`organization_id`, `purpose_ids`, `outcome`, closed/archived state) | Scope, purposes, outcomes (`SurveyDef.program_ids` is not currently consumed by `ImpactAggregator`) |
| Organization context | `Organization` (`country_code`, `exclude_from_platform_aggregates`) | Country fallback and platform opt-out (`Organization.organization_type` is displayed as a UI label in web views and is not consumed by `ImpactAggregator`) |
| Impact events | `ImpactEvent` | Outcome signals (exports, receipts, closes) |
| Reference layers (planned) | Earth Engine assets (see [Reference Layers](#reference-layers-and-licensing)) | Overlay statistics |

<!-- mdformat on -->

`Organization.exclude_from_platform_aggregates` (field 12, implemented)
records the organization-level opt-out described in the product doc. An
opted-out organization's surveys are kept out of global, country, and grid cell
aggregates and organization-suggested indicators; its own survey and
organization dashboards are unaffected. Personal surveys (no organization)
always count toward platform-wide aggregates. The opt-out doesn't affect an
organization's published numbers (see [Privacy and Security](#privacy-and-security)),
which every organization publishes.

## Architecture

```mermaid
flowchart LR
  subgraph Store["Collect One data store (per deployment)"]
    E["Entity records"]
    S["Surveys and libraries"]
    I["Impact events"]
  end
  subgraph Job["Aggregation job (scheduled)"]
    J1["Snapshot and scope"]
    J2["GeoID deduplication"]
    J3["Concept aggregation"]
    J4["Events, outcomes, attribution"]
    J5["Thresholding and suppression"]
  end
  subgraph EE["Overlay pipeline (optional)"]
    O1["Footprint table (transient)"]
    O2["Reduce against reference layers"]
    O3["Per-feature overlay flags"]
  end
  A["Impact aggregates"]
  D["Dashboards"]

  E --> J1
  S --> J1
  I --> J4
  J1 --> J2 --> J3 --> J4 --> J5 --> A --> D
  J2 --> O1 --> O2 --> O3 --> J3
```

**Planned backend execution:** The scheduled aggregation job is designed to run
once per day per deployment, plus on-demand recomputation for a single survey
(for example, when an organizer opens a dashboard after closing a survey). Each
run is identified by a `run_id` and a `pipeline_version`; outputs are written
atomically per scope (into the planned Spanner `ImpactAggregateRuns` and
`ImpactAggregates` tables) so dashboards never read a partial run.

**Current implementation:** The scheduled backend job and Spanner aggregate
tables are **not yet built**. Today:

*   The web console runs the full shared aggregation logic client-side via
    `ComputeImpactUseCase` (`:shared:web:domain`) and `ImpactViewModel`
    (`:shared:web:impact`) over the caller's locally synced data.
*   `DataService.GetImpactAggregates` (`server/.../service/DataReports.kt`) is a
    temporary live-computation stub that sums raw entity counts and
    `area_hectares` across matching surveys **without** GeoID deduplication,
    concept aggregation, events, outcomes, attribution, or thresholding,
    returning a single `ImpactAggregate(run_id = "run-static-1",
    pipeline_version = 1, metric = FEATURES, …)` row restricted to platform
    administrators, survey organizers, and organization managers.

## Aggregation Job

### Snapshot and Scope

1.  For each survey that is not deleted, read its current map features and its
    resolved concept links (survey-level links are authoritative).
2.  Resolve each linked concept against the survey's resolved library (global
    plus the owning organization's entries). Links to unknown or deprecated
    concepts, and to concepts owned by another organization (or by any
    organization, for personal surveys), are skipped and recorded once per
    survey and concept in run diagnostics (`UNKNOWN`, `LIBRARY_STATUS_DEPRECATED`,
    `NOT_IN_LIBRARY`). Values a feature carries for concepts its survey doesn't
    link are ignored.
3.  Classify each concept: **global** (owned by the reserved "All users" organization) or
    **organization**; note suggested goals on organization concepts.

### GeoID Deduplication

*   Each feature's GeoID is the deterministic AgStack-style identifier already
    computed by clients (`AgStackGeoId`). Features without a GeoID (e.g.,
    tabular rows) are counted individually.
*   Within a scope, features sharing a GeoID (compared after trimming) count
    once. The **winning record** is the most recently updated feature; its
    geometry provides area and its properties provide values. Ties break by
    the smallest entity ID, then the smallest survey ID, so the winner never
    depends on input order.
*   Only the winner's values count: values are never merged across
    duplicates. If the winner's survey doesn't link a concept (or the winner
    has no value for it), the plot has no value for that concept in that
    scope, even when a losing duplicate has one.
*   Deduplication is applied per scope: a plot mapped by two organizations
    counts once in global totals and once in each organization's own
    dashboard. Country and grid cell scopes group the global winners, so each
    plot counts in exactly one country and one cell.
*   Area is the geodesic area of the winning geometry (WGS84; a polygon's
    exterior ring minus its holes; points and lines have none). When the
    geometry is missing or has no area, the feature's precomputed area is
    used. If the survey links `core.area_ha`, it is aggregated as a standard
    `METRIC_CONCEPT` (`AGGREGATION_SUM`, unit `har`) row; neither `ImpactAggregator` nor the web UI
    special-cases a side-by-side comparison against computed geodesic
    `FEATURES.area_ha`.

### Concept Aggregation

Each concept's `aggregation` rule determines the computation:

<!-- mdformat off -->

| Rule | Computation | Output |
| :--- | :--- | :--- |
| `AGGREGATION_COUNT_DISTINCT_FEATURES` | Deduplicated features with a non-empty value | `feature_count`, `area_ha` |
| `AGGREGATION_COUNT_BY_CODE` | Deduplicated features per code-list value (`collectone_code`); a select-multiple value counts once for each of its space-separated codes | One row per code (`feature_count`, `area_ha`), ordered by code |
| `AGGREGATION_SHARE_BY_CODE` | As above, divided by features with any value | One row per code; `value` is the share (0–1) |
| `AGGREGATION_SUM` | Sum of numeric values over deduplicated features | `value`; `feature_count` and `area_ha` of contributing features |
| `AGGREGATION_MEAN` | Mean of numeric values over deduplicated features | `value` (0 without values); `feature_count` and `area_ha` of contributing features |
| `AGGREGATION_NONE` | Not aggregated (names, identifiers) | — |

<!-- mdformat on -->

Values are normalized to the concept's unit (UCUM) before aggregation; values
that cannot be normalized are skipped and counted in diagnostics
(`NOT_A_NUMBER` for text that isn't a decimal number, `UNSUPPORTED_UNIT` for
a unit that isn't supported or can't be converted). A value without a unit is
already in the concept's unit. Supported conversions use case-sensitive UCUM
codes: area `m2`, `har`, `km2`; mass `g`, `kg`, `t`; length `cm`, `m`, `km`;
volume `L` (or `l`), `m3`. Any code converts to itself.

Besides concept rows, every scope has a `METRIC_FEATURES` row (all deduplicated
features and their area), and one `METRIC_DISTINCT_VALUES` row counts the distinct
values (trimmed, case-insensitive) of the first configured identifying concept
the scope links, such as `core.producer_id` or `core.producer_name`, as
"producers registered", regardless of its aggregation rule. Privacy rules apply
to it like any other concept.

### Scope Rules

<!-- mdformat off -->

| Concept | Survey and organization scope | Global and country scope |
| :--- | :--- | :--- |
| Global | Included | Main goal totals |
| Organization, no suggested goal | Included | Excluded |
| Organization, suggested goal | Included | Global scope only: **organization-suggested indicators**, one set of rows per suggested goal and organization, computed over that organization's own deduplicated features; never added to main totals |
| Any `PRIVACY_CLASS_SENSITIVE` concept | Included (organization only) | Excluded |
| Any concept from an opted-out organization | Included | Excluded |

<!-- mdformat on -->

Each scope reads a defined set of surveys:

<!-- mdformat off -->

| Scope | `scope_id` | Surveys and features | Concepts |
| :--- | :--- | :--- | :--- |
| `SCOPE_TYPE_SURVEY` | Survey ID | The survey's features | Every resolved link, including `PRIVACY_CLASS_SENSITIVE` and organization concepts |
| `SCOPE_TYPE_ORGANIZATION` | Organization ID | All the organization's surveys, deduplicated together (personal surveys have no organization scope) | Union of the surveys' resolved links |
| `SCOPE_TYPE_GLOBAL` | Empty | Surveys of organizations that didn't opt out, plus personal surveys, deduplicated together | Global, non-`PRIVACY_CLASS_SENSITIVE` links (`PRIVACY_CLASS_AGGREGATE_PUBLIC` and `PRIVACY_CLASS_ORG_ONLY`), plus organization-suggested rows |
| `SCOPE_TYPE_COUNTRY` | ISO 3166-1 alpha-2 code | Global winners grouped by the feature's country, else its organization's; features with neither are left out | Global, non-`PRIVACY_CLASS_SENSITIVE` links of the surveys contributing winners; no organization-suggested rows |
| `SCOPE_TYPE_CELL` | S2 token | Global winners with a geometry | None (`METRIC_FEATURES` rows only) |

<!-- mdformat on -->

### Events, Outcomes, and Attribution

*   Impact events are counted per type at survey, organization, and global
    scope (`value` is the event count), with feature coverage and area summed
    from the events (already GeoID-deduplicated at recording time, so not
    deduplicated again). Types without events have no row.
*   Survey outcomes are counted per outcome kind at the same scopes (`value` is
    the number of surveys). A closed survey with no answer counts as
    `UNANSWERED`; an empty answer or one with only `OUTCOME_NOT_YET` counts as
    `OUTCOME_NOT_YET`; otherwise each answered kind counts once (`OUTCOME_NOT_YET` mixed with
    other kinds is ignored). Open surveys count an answer only if they already
    have one.
*   The **attribution score** (1–5) is a deterministic function of the survey's
    purposes, events, outcome, and data:

<!-- mdformat off -->

| Score | Basis | Condition (first that applies) |
| :--- | :--- | :--- |
| 5 | `OFFICIAL_SUBMISSION` | Outcome includes `OUTCOME_SUBMITTED_EUDR_DDS`, `OUTCOME_REPORTED_FERM`, or `OUTCOME_PROTECTED_AREA_MANAGEMENT` |
| 4 | `PARTNER_USE` | A `IMPACT_EVENT_TYPE_PARTNER_PUSH` event, or outcome includes `OUTCOME_SHARED_WITH_BUYERS`, `OUTCOME_LAND_TITLING`, or `OUTCOME_TRAINED_OR_VALIDATED_MODEL` |
| 3 | `PURPOSE_EXPORT` | An `IMPACT_EVENT_TYPE_EXPORT` event whose export profile one of the survey's purposes enables |
| 1 | `EXPLORATORY` | No purposes and fewer than a minimum number of features (default 5) |
| 2 | `DATA_COLLECTED` | At least one feature or submission |
| 1 | `EXPLORATORY` | Otherwise (no data yet) |

<!-- mdformat on -->

`METRIC_ATTRIBUTION` rows report one row per survey at survey scope and the
distribution of scores (surveys per score) at organization and global scope.
Only surveys with at least one global purpose, from organizations that didn't
opt out, count toward the platform-wide distribution.

### Grid Cells and Thresholding

*   Cell aggregates (`SCOPE_TYPE_CELL` scope) use S2 cells (reusing the shared S2
    implementation in `shared/core`) and are computed **only at global scope**
    from global winners (there are no per-organization cell rows). Two levels
    are used: **level 10** (`fineCellLevel = 10`, roughly 80 km²) and **level
    7** (`coarseCellLevel = 7`, roughly 5,000 km²).
*   Each global winner with a geometry falls in the cell containing its
    representative point: a point's position, the mean of a line's vertices, or
    the mean of a polygon's exterior ring vertices (without the closing
    vertex).
*   A fine (level 10) cell is published in public/global views whenever it covers
    at least **k = 10 features from at least 2 organizations**, counting
    each winner's organization (personal surveys share one organization key).
    Features of unpublished level-10 cells merge upward into their level-7
    ancestor, which is published under the same thresholds or else emitted as
    one suppressed row. Published cell feature counts plus suppressed cell
    features always equal the features with a geometry.
*   Country aggregates require at least 10 features. A country below the
    threshold has only a suppressed `METRIC_FEATURES` row.
*   Suppressed rows have `suppressed` set and zeroed counts; dashboards show
    them as "fewer than 10" rather than omitting them, so totals remain honest.
    Run diagnostics record the number of suppressed cells, their features, and
    the number of suppressed countries.

### Output Schema

Rows are `ImpactAggregate` messages (`shared/protos/data/impact_aggregate.proto`):

```protobuf
message ImpactAggregate {
  enum ScopeType {
    SCOPE_TYPE_UNSPECIFIED = 0;
    SURVEY = 1;
    ORGANIZATION = 2;
    COUNTRY = 3;
    GLOBAL = 4;
    CELL = 5;
  }

  enum Metric {
    METRIC_UNSPECIFIED = 0;
    FEATURES = 1;         // all deduplicated features of the scope
    CONCEPT = 2;          // a linked concept, per its aggregation rule
    DISTINCT_VALUES = 3;  // distinct values of an identifying concept
    EVENT = 4;            // impact events of one type
    OUTCOME = 5;          // surveys per outcome kind
    ATTRIBUTION = 6;      // surveys per attribution score
  }

  string run_id = 1;
  int32 pipeline_version = 2;
  google.protobuf.Timestamp computed_at = 3;

  ScopeType scope_type = 4;
  string scope_id = 5;        // survey ID, organization ID, ISO code, S2 token, or empty
  string concept_id = 6;      // CONCEPT and DISTINCT_VALUES rows
  string code = 7;            // code-list value for *_BY_CODE rules
  ImpactEventType event_type = 8;
  string outcome_kind = 9;    // SurveyOutcome.Outcome name or UNANSWERED

  int64 feature_count = 10;
  double area_ha = 11;
  double value = 12;          // sum, mean, share, distinct values, events, or surveys
  bool suppressed = 13;
  bool organization_suggested = 14;
  int32 attribution_score = 15;
  string organization_id = 16; // concept owner for organization-suggested rows
  string goal = 17;            // suggested goal for organization-suggested rows
  Metric metric = 18;
}
```

Rows are ordered by scope (surveys by ID, organizations by ID, countries by
code, global, cells by token), then by metric: `METRIC_FEATURES`, concept rows (by
concept ID and code), organization-suggested rows, `METRIC_DISTINCT_VALUES`, events
(by type), outcomes, and attribution scores (ascending).

## Spatial Overlay Pipeline

> **Status: Planned (not yet implemented).** None of the batch spatial overlay
> pipeline below (transient footprint assets, `reduceRegions` batching, or
> reference-layer metrics) is implemented yet.
>
> **Note on existing Earth Engine integration:** Collect One already uses Google
> Earth Engine in `server/.../geo/` (`EarthEngineTileClient`,
> `EarthEngineValueClient`, `ImageryAnalytics`) and `GeoDataService`
> (`shared/protos/earthengine/expression.proto`) for **on-demand map imagery
> overlays, Copernicus DEM elevation, WorldPop population, and
> Landsat/Sentinel time series** in the **Time Series & Imagery** panel. That
> live per-plot service is separate from the planned batch impact overlay
> pipeline specified below.

### Flow

1.  **Footprint table**: after deduplication, the job writes a transient table
    of winning geometries keyed by an opaque hash of the GeoID, with **no
    attributes**, to a private Earth Engine asset (or Cloud Storage table) in
    the processing project.
2.  **Incremental processing**: only footprints whose geometry hash changed
    since the previous run are reprocessed; previous per-feature results are
    reused.
3.  **Reduction**: for each reference layer, `reduceRegions` computes
    per-footprint statistics (overlap area, overlap fraction, or the mean of a
    continuous layer such as EII), in batches sized to stay within Earth
    Engine quotas.
4.  **Per-feature flags**: results return to the job keyed by the opaque hash
    and are joined back to features in memory.
5.  **Cleanup**: the transient footprint asset is deleted at the end of the
    run. No footprint is retained outside the Collect One data store.

### Overlay Metrics

<!-- mdformat off -->

| Layer | Metric per feature | Aggregate |
| :--- | :--- | :--- |
| Protected and conserved areas (WDPA / WDOECM) | Overlap area | ha of monitored features inside protected or conserved areas; count of areas with active Collect One monitoring |
| Natural forest baseline (2020) | Overlap fraction | Plots overlapping natural forest at the EUDR cutoff |
| Tropical moist forest change (JRC TMF) / tree cover loss | Post-2020 disturbance area | Plots with post-cutoff disturbance; share verified deforestation-free |
| Indigenous and community lands | Overlap area | ha of IPLC land mapped (only when the mapping organization is an IPLC organization or has consent) |
| Administrative boundaries | Containing unit | Country and subnational breakdowns |
| Ecosystem Integrity Index | Mean value, yearly | Trend inside monitored areas vs matched controls |

<!-- mdformat on -->

### Reference Layers and Licensing

Every layer's license must be confirmed before production use. Derived
statistics are aggregates, but some licenses restrict commercial use or
redistribution of derived products.

<!-- mdformat off -->

| Layer | License status | Constraint to confirm |
| :--- | :--- | :--- |
| WDPA / WDOECM | Non-commercial terms | Whether published aggregates count as derived products; attribution wording |
| Natural forest baseline (2020) | To verify | Attribution and permitted uses |
| JRC TMF | To verify | Attribution |
| Global tree cover loss | CC BY 4.0 (to confirm version) | Attribution |
| Indigenous and community lands | Varies by contributing dataset | Some datasets restrict use; community consent requirements |
| Administrative boundaries | Varies by dataset and version | Choose a dataset whose license permits publishing breakdowns |
| Ecosystem Integrity Index | To verify | Availability in Earth Engine and permitted uses |

<!-- mdformat on -->

## Privacy and Security

*   **Aggregate-only egress**: nothing beyond thresholded aggregates leaves an
    organization's scope. Footprints sent to the overlay pipeline carry no
    attributes and are deleted after each run.
*   **Sensitive data**: `PRIVACY_CLASS_SENSITIVE` concepts never appear outside the owning
    organization (`PRIVACY_CLASS_ORG_ONLY` concept rows are also omitted from published
    views). **Planned (not yet implemented in `CellAggregation.kt`):**
    excluding patrol routes, threat reports, or other sensitive feature types
    from public S2 `SCOPE_TYPE_CELL` rows regardless of thresholds. Today,
    `cellAggregation` counts every located feature from non-opted-out surveys
    in `SCOPE_TYPE_CELL` feature totals.
*   **IPLC data**: IPLC land overlays (planned) follow CARE principles; results
    are shown only to the mapping organization unless it opts in to wider
    reporting.
*   **Opt-out**: honored at every run; opting out
    (`exclude_from_platform_aggregates`) removes the organization from all
    subsequent platform-wide aggregates: global, country, and grid cell rows,
    and organization-suggested indicators.
*   **Auditability**: `ImpactDiagnostics` records `skippedLinks`,
    `unnormalizableValues`, `suppressedCellCount`,
    `suppressedCellFeatureCount`, and `suppressedCountryCount`, while
    `pipeline_version` (along with `run_id` and `computed_at`) is recorded on
    `ImpactConfig` and each emitted `ImpactAggregate` row. (Raw input counts are
    not currently fields of `ImpactDiagnostics`.)
*   **Published organization numbers**: every organization's `SCOPE_TYPE_ORGANIZATION`
    scope rows are published to everyone signed in (the web **Impact** page),
    with no opt-out, under these rules: only `METRIC_CONCEPT` rows of
    `PRIVACY_CLASS_AGGREGATE_PUBLIC` concepts, a `METRIC_DISTINCT_VALUES` row only when its concept
    is `PRIVACY_CLASS_AGGREGATE_PUBLIC`, `METRIC_FEATURES`, `METRIC_EVENT`, `METRIC_OUTCOME`, and `METRIC_ATTRIBUTION`
    rows as computed, no diagnostics, and nothing but the organization's
    identity below `ImpactConfig.organizationPublicMinFeatures` (10) unique
    features, applied again to any country slice. Platform-wide views published to
    everyone likewise keep only `PRIVACY_CLASS_AGGREGATE_PUBLIC` concept rows. Unlisted
    organizations' numbers are visible only to their members. Overlay results
    for IPLC lands are not part of published numbers (see above).
*   **Access**:
    *   **Target design:** Precomputed aggregates inherit the read permissions
        of their scope (survey ACL, organization membership, or public):
        organization members read all of their organization's rows, and everyone
        else reads its published rows.
    *   **Current implementation:** The temporary
        `DataService.GetImpactAggregates` stub restricts access via
        `ReportAccess` to **platform administrators, survey organizers, and
        organization managers only** (regular members and signed-in non-members
        cannot read organization or published aggregates from the backend RPC
        yet). In the web console (`#impact`), member and published views are
        currently computed client-side in `ImpactViewModel` over the data
        already synced to the caller's session.

## Hosting Options

<!-- mdformat off -->

| Option | Description | Pros | Cons |
| :--- | :--- | :--- | :--- |
| **Per-deployment (default)** | Aggregation runs inside each Collect One deployment; overlays use the deployment's own Earth Engine project | Data never leaves the deployment; works for self-hosters | Each deployment needs Earth Engine access and configuration; no cross-deployment totals |
| **Steward-hosted reference deployment** | The reference deployment's processing project is owned under Open Foris governance (for example, by FAO) | Neutral stewardship; aligns with FAO's custodian role for GBF Target 2 | Requires data processing terms between the steward and organizations; staffing and cost |
| **Partner-provided processing** | A technology partner hosts the processing project under agreed terms | Fast to start; Earth Engine expertise | Perceived neutrality; terms and exit plan needed |

<!-- mdformat on -->

The aggregation job itself has no Earth Engine dependency and should ship with
every deployment. The overlay pipeline is an optional module enabled per
deployment once hosting, terms, and licenses are settled.

## Shared Logic and Testing

*   Aggregation rules, deduplication, scope rules, thresholding, and the
    attribution score are implemented as pure Kotlin Multiplatform functions in
    `:shared:core` (`ImpactAggregator.run` in
    `org.openforis.collectone.core.impact`), shared between the web console and
    the planned backend job (JVM), so dashboards match across environments. A
    run is deterministic (same input, same rows in the same order) and runs in
    O(n log n) in the number of features, so clients can recompute on every
    change. In the web console:
    *   **`:shared:web:domain`** provides `ComputeImpactUseCase`,
        `ImpactInputBuilder`, `ImpactIndicators`, and `ImpactDiagnosticNotes`.
        Note that `ImpactInputBuilder` currently filters to geospatial map
        features (`geometryType != null`, excluding tabular rows) and passes
        each feature's representative point (`ImpactGeometry.Point`) plus its
        precomputed `areaHectares` rather than full polygon outlines.
    *   **`:shared:web:impact`** provides `ImpactViewModel` (recomputing with a
        300 ms debounce and supporting a member/published preview toggle), the
        `#impact` dashboard views (`ImpactDashboardPage`, `ImpactOverviewPane`,
        `ImpactPublishingNotices`), and PDF summaries (`ImpactPdfReports`).
*   Golden and sample-store tests:
    *   `ImpactGoldenTest` in `:shared:core` verifies expected rows across all
        scopes (`SCOPE_TYPE_SURVEY`, `SCOPE_TYPE_ORGANIZATION`, `SCOPE_TYPE_COUNTRY`, `SCOPE_TYPE_GLOBAL`, `SCOPE_TYPE_CELL`) using a
        synthetic 3-survey fixture (`kenya-eudr`, `buyer-audit`, and an
        opted-out `private-monitoring` survey).
    *   `ComputeImpactUseCaseTest` in `:shared:web:domain` tests end-to-end
        computation against the seeded sample store.
*   Property tests (seeded random inputs): deduplication is idempotent (copying
    every GeoID feature into another survey of the same organization leaves
    organization and platform-wide feature rows unchanged); totals never
    decrease when suppression merges cells upward (published plus suppressed
    cell features equal the located features); opted-out organizations never
    appear in global outputs (removing their surveys leaves global, country,
    and cell rows unchanged).
*   Overlay pipeline (planned, not yet implemented): integration tests against
    small synthetic layers, plus a dry-run mode that reports quotas and batch
    sizes without writing results.

## Rollout

1.  **Done:** Implement shared aggregation logic, `ImpactAggregate` /
    `GetImpactAggregates` protos, `Organization.exclude_from_platform_aggregates`,
    and golden/property tests in `:shared:core`.
2.  **Partial:** Survey, organization, and global Impact dashboards plus PDF
    summaries are shipped in `:shared:web:domain` and `:shared:web:impact`
    (computed client-side). The scheduled backend aggregation job, Spanner
    `ImpactAggregateRuns` / `ImpactAggregates` tables, and full
    `DataService.GetImpactAggregates` RPC remain **planned**.
3.  **Planned:** Settle hosting, data processing terms, and licenses; build and
    enable the Earth Engine spatial overlay pipeline in the reference
    deployment.
4.  **Partial:** Thresholded global/public views and published organization
    numbers (with member/published preview toggle) are shipped client-side in
    `:shared:web:impact`; cross-organization public views for non-members
    depend on the planned backend precomputed aggregates (Step 2).

## Open Questions

*   **Hosting and terms**: which option for the reference deployment, and who
    signs data processing terms with organizations?
*   **Thresholds**: are k = 10 features from 2 organizations and S2 levels
    10 and 7 the right defaults for public views?
*   **Opt-out vs opt-in**: should platform-wide aggregation default to on (with
    opt-out) or require opt-in for some organization types (e.g., IPLC
    organizations)? Published organization numbers currently have no opt-out.
*   **Licenses**: confirm terms for each reference layer, especially WDPA and
    IPLC datasets, and whether published aggregates are permitted.
*   **Attribution score**: should the minimum feature count for "test survey"
    and the weighting of outcomes be configurable per deployment?
*   **Cross-deployment totals**: do self-hosted deployments contribute to
    global figures, and if so, through what voluntary reporting channel?

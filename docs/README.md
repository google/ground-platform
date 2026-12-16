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

# Open Foris Collect One Documentation

Architectural design specifications, product strategy, and Protocol Buffer data
model documentation for **Open Foris Collect One** (referred to as **Collect
One** for short).

Open Foris Collect One is the natural evolution and convergence of **Open Foris
Ground** and **Collect Earth Online (CEO)** (and the cloud-native successor to
legacy desktop **Collect Earth**). Co-maintained by the **Food and Agriculture
Organization of the United Nations (FAO)** and **Spatial Informatics Group
(SIG)** with cross-platform engineering, cloud infrastructure, and geospatial AI
support from **Google**, Collect One merges browser-based satellite visual
interpretation and offline-first mobile field data collection into a single
open-source platform.

## Start Here

-   **[`technical/onboarding.md`](technical/onboarding.md)**: **Engineering
    Onboarding Guide** — End-to-end walkthrough of Collect One's goals,
    user-facing functionality, Entity-first XForms mental model, Kotlin
    Multiplatform & Cloud Spanner architecture, local Dev Launchpad
    quickstart, and Firebase / Google Cloud staging setup.
-   **[`technical/testing.md`](technical/testing.md)**: **Testing Guide** — How
    to run and write tests, golden screenshots, guardrail tests, test coverage,
    and continuous integration.

## Sections

-   **[`product/`](product/)**:
    -   [`prd.md`](product/prd.md): Open Foris Collect One Product Requirements,
        system architecture, and end-to-end technical design.
    -   [`xforms-integration.md`](product/xforms-integration.md): XForms & ODK
        Entities integration architecture, Entity-only map model, default
        1-Form-to-1-Entity provisioning, and automatic `save_to` schema
        synchronization.
    -   [`concept-brief.md`](product/concept-brief.md): Condensed summary of the
        Open Foris Collect One objective, why FAO and SIG are uniting Ground and
        CEO with Google's support, key improvements over Ground 1.0 and legacy
        CEO, scope, and roles.
    -   [`ceo-integration.md`](product/ceo-integration.md): Collect Earth Online
        (CEO) functional inventory, desk-to-field plot flagging integration
        architecture, and specification delta analysis.
    -   [`terminology.md`](product/terminology.md): Open Foris Collect One
        terminology and cross-platform parity with CEO, ODK, KoboToolbox,
        XLSForm, Survey123, and Open Foris Arena.
    -   [`personas-and-cujs.md`](product/personas-and-cujs.md): User personas,
        the roles they act through, and the Critical User Journeys with their
        implementation status.
    -   [`impacts.md`](product/impacts.md): Platform impact analysis.
    -   [`impact-measurement.md`](product/impact-measurement.md): Proposed MAP
        impact measurement approach (Purpose Packs, indicator tags, spatial
        overlays, outcome events, and attribution rubric).
    -   [`website-outline.md`](product/website-outline.md): Public documentation
        and portal outline.
    -   [`future-work.md`](product/future-work.md): Future roadmap and
        extensibility plans.
-   **[`technical/`](technical/)**:
    -   [`onboarding.md`](technical/onboarding.md): End-to-end software engineer
        onboarding guide covering platform goals, user workflows, KMP & Cloud
        Spanner architecture, local Dev Launchpad setup, and CI guardrails.
    -   [`testing.md`](technical/testing.md): Testing guide covering how to run
        and write tests, golden screenshots, guardrail tests, test coverage,
        and continuous integration.
    -   [`sync-engine.md`](technical/sync-engine.md): Offline-first
        synchronization architecture covering sparse mutations, outbox
        coalescing, batched `SyncChanges`, rebasing, media uploads, and
        stateless FCM topic tickles.
    -   [`backend/impact-aggregation.md`](technical/backend/impact-aggregation.md):
        Design for the impact aggregation job and the optional Earth Engine
        spatial overlay pipeline (deduplication, thresholds, attribution score,
        hosting options, and reference-layer licensing).
    -   [`backend/spanner-schema.md`](technical/backend/spanner-schema.md):
        Cloud Spanner schema for the server (PROTO columns,
        client-generated UUID keys, gap-free sync tokens, permanent tombstones,
        survey trash, policy-based sharing, and per-survey sync scope).
    -   [`client/architecture.md`](technical/client/architecture.md): Open Foris
        Collect One Kotlin Clean Architecture, MVVM pattern with Compose
        Multiplatform, dependency rules, and hardware/service client
        communication guidelines.
    -   [`client/content-security-policy.md`](technical/client/content-security-policy.md):
        Content-Security-Policy of the web console, the mobile web app, and the
        Google Earth balloon form: what is enforced, what is report-only and
        why, and how to add a host.
    -   [`client/local-data-store.md`](technical/client/local-data-store.md):
        Local data store design (`LocalStore`, `InMemoryLocalStore`,
        `PersistentLocalStore`, and SQLDelight sync-state schema).
    -   [`client/modules.md`](technical/client/modules.md): Gradle module graph
        and Clean Architecture boundaries across `shared/app` and `shared/web`.
    -   [`client/web-console.md`](technical/client/web-console.md): Web Console
        routes, page features, and shared module mapping.
    -   [`model/`](technical/model/README.md): Protocol Buffer data model
        overview.
        -   [`forms/`](technical/model/forms/00-introduction.md): ProtoForms
            (`FormDef`, `RecordInstance`) specification and XForms mapping.
        -   [`survey/`](technical/model/survey/00-introduction.md): Survey
            definitions (`SurveyDef`), entity datasets, map configurations, and
            ACL/quotas.
        -   [`data/`](technical/model/data/01-entity-records.md): Operational
            entity, submission, and audit record specifications, plus
            [impact events and survey outcomes](technical/model/data/04-impact-events.md)
            and [vector geometry](technical/model/data/05-geometry.md).
        -   [`library/`](technical/model/library/00-introduction.md):
            Organization libraries—concepts (the dictionary), form templates,
            Purpose Packs, and export profiles.
-   **[`ux/`](ux/)**:
    -   [`content-guidelines.md`](ux/content-guidelines.md): Open Foris Collect
        One UX writing standards, voice and tone, domain terminology, and
        content guidelines for user-facing copy.

## Summary: Mental Model & Terminology Mapping to XForms

See [`product/xforms-integration.md`](product/xforms-integration.md) for full
details.

### The Core Mental Model

-   **Data tables / Map layers = Current State (Persistent Master Data)**: Flat,
    stateful master datasets (`EntityDatasetDef` / `EntityRecord`) where each
    row represents a real-world object (plot, parcel, asset, or participant).
-   **Forms = Transactions / Events (Encounter Logs)**: Questionnaires
    (`FormDef`) filled out in the field. Completed submissions
    (`SubmissionRecord` / `RecordInstance`) are immutable event records
    preserving GPS, timestamps, and raw inputs.

### Default Survey Designer Behavior (`1 Form → 1 Entity Dataset`)

-   **Automatic Provisioning**: Creating a new spatial form in the Survey
    Designer automatically provisions a backing `EntityDatasetDef` and
    configures `EntityDeclaration` (`create_condition = "true()"`) with
    `save_to` bindings so every submission appends a new Entity on the map.
-   **Live Schema Sync**: Adding, renaming, or removing top-level questions in
    the Form Designer automatically synchronizes `FieldBinding.entity_saveto`
    and `EntityDatasetDef.properties`.
-   **Multi-Form Follow-Ups**: Subsequent forms in the same survey can target an
    existing `EntityDatasetDef` (`update_condition = "true()"`, or both
    `create_condition` and `update_condition`) via
    `select_one_from_file <table_name>.csv`.

### Map UI & Field Workflow (Entity-Only Map)

-   **Entities Only on the Map**: The map exclusively renders **Map features**
    (`ENTITY_TYPE_GEOSPATIAL` Map layers), never separate raw submission geometry layers.
-   **Submissions in the Feature Timeline**: Tapping a map feature opens its
    current status card, chronological `SubmissionRecord` history, and available
    follow-up actions (e.g., `[ + Inspect Plot ]`, `[ + Update Info ]`).

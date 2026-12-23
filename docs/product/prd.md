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

# Product Requirements

Authors: [Gino Miceli](https://github.com/gino-m) \
Last modified: 2026-12-13

## Overview

> **Implementation status**: This document specifies the target product requirements for Open Foris Collect One. For a journey-by-journey breakdown of what is built today versus still planned—including capabilities added beyond this baseline such as **Google Earth KML balloon collection** (`balloonFormApp`), **in-app user feedback with admin triage**, **organization creation policies**, and **mobile client version enforcement**—see [Personas and Critical User Journeys](personas-and-cujs.md).

### Mission & Strategic Context

The mission of **Open Foris Collect One** (referred to as **Collect One** for short) is to democratize geospatial data collection and satellite-to-field verification for social and environmental impact. By removing technical barriers, centering workflows on the map, and interoperating natively with industry standards, Collect One empowers local communities, smallholder cooperatives, researchers, and public institutions to advance sustainable land management, ecosystem restoration, and deforestation-free supply chains.

**Open Foris Collect One is the natural evolution and convergence of Open Foris Ground and Collect Earth Online (CEO)**—as well as the cloud- and mobile-native successor to legacy desktop **Collect Earth**. Co-maintained by the **Food and Agriculture Organization of the United Nations (FAO)** and **Spatial Informatics Group (SIG)** with cross-platform engineering, cloud infrastructure, and geospatial AI support from **Google**, Collect One merges browser-based satellite visual interpretation and offline-first mobile field data collection into a comprehensive, enterprise-ready survey and monitoring platform capable of supporting national inventories and strict regulatory compliance regimes such as the European Union Deforestation Regulation (EUDR), FSC certification, and carbon verification standards:

*   **True Cross-Platform Reach (Web, Android, & iOS)**: Open Foris Collect One introduces full feature parity across Android and iOS alongside an expanded Web Console—unlocking regions like Viet Nam, where over 70% of forest rangers and cooperative partners rely on iOS devices.
*   **End-to-End Desk-to-Field Workflow**: By uniting **Collect Earth Online (CEO)** visual satellite interpretation and **Open Foris Ground** mobile field verification inside a single platform, Collect One connects remote sensing assessment and offline-first ground verification within one continuous survey lifecycle.
*   **Industry-Standard Forms & Longitudinal Monitoring**: Collect One adopts the industry-standard **XLSForm / XForms** model, adding support for hierarchical questionnaires, skip logic, repeating loops, and persistent **Map features** that can be revisited and updated across multiple monitoring waves.
*   **Institutional Trust & Traceability**: End-to-end versioning across surveys, forms, and records—backed by immutable audit trails and offline farmer receipt PDFs—ensures every observation and boundary adjustment is verifiable.

### Why FAO, SIG, and Google Are Uniting Ground and Collect Earth Online

1.  **One Continuous Loop from Orbit to Ground**:
    *   Satellite observation from above and field verification on the ground are two halves of the same environmental monitoring workflow. **Collect Earth Online (CEO)** established the global standard for browser-based statistical sample design, multi-temporal satellite visual interpretation, and blind multi-interpreter QA/QC, while **Open Foris Ground** pioneered low-ceremony, map-first, offline-capable mobile field data collection and longitudinal site revisits.
2.  **Why FAO and SIG Are Joining Forces**:
    *   **Eliminating Disconnected Workflows**: Previously, **FAO** (steward of the Open Foris suite—Collect, Collect Earth, Arena, and Whisp—and UN custodian agency for FERM and Kunming-Montreal Global Biodiversity Framework Target 2 across 130+ country offices and 60+ UNFCCC REDD+ reporting nations) and **SIG** (lead developer and operator of Collect Earth Online in partnership with NASA/USGS SERVIR) maintained separate platforms for satellite interpretation and mobile fieldwork. Institutions had to manually export, convert, and reconcile separate project schemas, plot registries, and user permissions whenever desk analysts needed field teams to verify ambiguous or cloud- and canopy-occluded plots.
    *   **Shared Standards, Co-Maintenance, and Legacy Migration**: Both platforms needed to modernize around the **XForms / XLSForm** and **ODK Entities** standard, institutional **Organization** governance, and longitudinal monitoring. Rather than duplicating engineering across parallel form engines, web consoles, and sample designers, FAO and SIG are merging Ground and Collect Earth Online into one unified platform co-maintained by both organizations under the Open Foris charter—while providing a seamless cloud-native home for over 60 countries transitioning off legacy desktop **Collect Earth**.
3.  **Why Google Is Well-Positioned to Help**:
    *   **Incubation Heritage, Cross-Platform Engineering, and Low-Ceremony UX**: Having originally incubated Ground and transitioned it to Open Foris governance, Google contributes deep software engineering expertise in a unified **Kotlin Multiplatform (KMP)** and **Compose Multiplatform** architecture spanning Android, iOS, and Web, paired with Material 3 **"Proportional Complexity"** UX (accessible to first-time smartphone users and GIS specialists alike), offline-first vector/raster caching, and cryptographically verifiable audit and compliance receipts.
    *   **Bridging Planetary Cloud Infrastructure & Geospatial AI with Ground Truth**: Google operates **Google Earth Engine**, **BigQuery**, and **AlphaEarth Foundations** (multi-modal geospatial embeddings and land-cover classification models). Because offline mobile field collection and multi-interpreter campaign orchestration lie outside the scope of standalone Google Earth and Earth Engine, Google is uniquely positioned to connect orbital cloud AI with Open Foris Collect One—routing scarce human desk and field attention to high-uncertainty plots (such as sub-canopy degradation or shade-grown agroforestry) and feeding verified ground truth back into global climate, biodiversity, and deforestation-free supply-chain models.

### Foundational References

*   **[XForms Integration & Entity-First Map Architecture](xforms-integration.md)**: Architectural specification for Open Foris Collect One's Entity-only map model, automatic 1-Form-to-1-Entity provisioning, `save_to` schema synchronization, and XLSForm/ODK Entities mappings.
*   **[Global Impact & Deployments](impacts.md)**: Case studies, field metrics, and partner pipelines across Ghana, Burundi, Kenya, and Viet Nam.
*   **[Impact Measurement](impact-measurement.md)**: Proposed approach for measuring MAP impact with minimal field burden—Purpose Packs, semantic indicator tags, spatial overlays, outcome events, partner ledgers, and an attribution rubric.
*   **Open Foris Ground Community Charter**: Governance model, steering committee bylaws, and institutional partnership charter.

### Guiding Product Principles

1.  **Proportional Complexity (Simple by Default, Powerful on Demand)**:
    *   *Zero Ceremony for Simple Tasks*: Launching a basic survey to drop points or walk plot boundaries takes only a few clicks with sensible defaults. Users never pay a configuration tax for advanced features they do not use.
    *   *Progressive Disclosure*: Advanced capabilities—such as nested repeat loops, cascading choice filters, custom validation rules, or multi-wave feature updates—are tucked behind progressive controls until needed.
    *   *Task-Proportional Field UX*: Minimal surveys open directly into map capture in a single tap, while complex socio-economic interviews offer structured, non-linear navigation.
2.  **Built for Challenging Environments (Offline-First Resilience)**:
    *   *100% Autonomous Field Execution*: Network connectivity is only required for initial survey download and final data synchronization. Once synced, all map rendering, GPS boundary tracking, form logic, table lookups, and PDF receipt generation run completely offline.
    *   *Field Hardiness*: Designed for harsh environments, intermittent connectivity, and sudden battery loss—featuring instant local auto-save, fault-tolerant background sync, storage exhaustion safeguards, and high-contrast sunlight legibility.
3.  **Built for Our Actual Users (Real-World Digital Literacy)**:
    *   *No GIS Jargon for Organizers*: Project managers and conservation leads can design sophisticated forms visually, manage map features in spreadsheet-like tables, and review map data without writing code or mastering desktop GIS software.
    *   *Zero-Assumption Mobile Design*: Built for frontline collectors and community rangers who may be first-time smartphone users—prioritizing large touch targets, clear visual cues, haptic feedback, and forgiving on-device error correction.


## Platform Experience: Web Console vs. Mobile App

Open Foris Collect One pairs a browser-based **Web Console** for survey design, visual satellite interpretation, and data management with a rugged, offline-first **Mobile App** (Android & iOS) for field execution:

<!-- mdformat off -->

| Capability | Web Console (Browser) | Mobile App (Android & iOS) |
| :--- | :--- | :--- |
| **Primary Personas** | Survey organizers, project supervisors, remote-sensing interpreters, desktop data clerks | Field data collectors, community rangers, agricultural extension agents, field supervisors |
| **Connectivity** | Online / hybrid desktop workspace (Chrome, Firefox, Safari, Edge) | 100% offline-first execution on phones and tablets with background auto-sync |
| **Survey & Form Design** | Visual WYSIWYG Form Designer, live Mobile & Web dual previews, starter/org templates, form copy/paste, XLSForm import/export, and `Draft` / `Published` / `Closed` / `Archived` lifecycle controls | Executes published forms offline; automatically adapts UI complexity to the survey |
| **Visual Classification (CEO)** | Integrated satellite photo-interpretation: probabilistic sample design, multi-temporal imagery comparison (Planet NICFI, Sentinel-2, Earth Engine), spectral time series, and multi-interpreter QA/QC | Not supported; satellite visual interpretation is a desktop workflow (flagged plots can be verified in the field) |
| **Data Collection & Spatial Capture** | In-browser form entry and interactive point, line, and polygon digitizing over satellite imagery | Walk-or-draw perimeter tracking, unified GPS/reticle pin drop, QR code geometry scanning, and organizer-enforced hardware GPS/accuracy rules |
| **Wayfinding & Real-Time Feedback** | Coordinate display, automated area/perimeter calculation, and vertex snapping | Wayfinding compass (live distance & bearing to target plot), real-time HUD (area in ha/acres, perimeter, GPS accuracy, GeoID), and haptic feedback |
| **Data Review, QA/QC, & Curation** | Synchronized table and map views (up to 1M features), vertex-level boundary editing, photo EXIF lightbox, conflict resolution queue, revision history diffs, and 30-day recovery trash | On-device submission history and field curation (edit/delete field-created map features and submissions) rendered in the collection-time form version |
| **Exports, Receipts, & Sharing** | Harmonized CSV, GeoJSON, and Shapefile exports; bulk media ZIPs; summary PDF reports; webhooks & partner APIs (FERM, Arena); stepped general access sharing (view and collect sliders; email, link, and QR code invites) | 100% offline on-device summary PDF receipt generation (for WhatsApp, Bluetooth, or portable printing) and on-screen QR code geometry sharing |
| **Impact Dashboards (MAP)** | Live organization, survey, and public anonymized **MAP (Mitigation, Adaptation, Protection)** dashboards plus automated monthly sponsor digests | Automated local area, perimeter, and GeoID calculations that feed MAP impact aggregations upon sync |

<!-- mdformat on -->


## Core Concepts & User Mental Model

### Map Features on the Map, Submissions in the Timeline

To support both single-visit surveys and multi-year monitoring campaigns (such as tracking tree survival in Kenya or annual coffee audits in Burundi) without cluttering the user experience, Open Foris Collect One renders **only Map features (Entities) on the map**, while preserving **Submissions as an immutable chronological timeline** attached to each map feature:

1.  **Map features (Entities on the Map)**:
    *   Every spatial feature rendered on the map represents a real-world subject—such as a farm plot, forest monitoring plot, or water point—with a permanent identity and current attributes.
    *   Map features may be preloaded by the organizer before fieldwork or created on the fly by field collectors.
    *   **Automatic Provisioning by Default**: In the Survey Designer, creating a new form automatically creates a backing **Map layer** (`EntityDatasetDef`) and configures the form to append a new Map feature on each submission while keeping the layer schema synchronized as questions are added. Organizers never have to configure Map layers manually for simple surveys.
2.  **Forms & Submissions (Encounter Logs in the Feature Timeline)**:
    *   Forms represent questionnaires filled out at a specific point in time. Every completed submission is preserved as a time-stamped historical record (`SubmissionRecord`) linked to its target map feature.
    *   Additional forms in a survey can be linked to an existing map layer so tapping a map feature opens its current status card, its full chronological submission timeline, and one-tap follow-up actions (`[ + Inspect Plot ]`, `[ + Update Info ]`).
3.  **User-Defined Workflow Progression via `save_to`**:
    *   As forms are submitted against a map feature over time (`1:N` longitudinal history), the feature's marker and boundary styling update dynamically via standard `simplestyle-spec` properties (`marker-symbol`, `marker-color`, `stroke`, `fill`) and custom status fields managed by form `save_to` actions.
    *   *Configurable Template Defaults*: While Collect One does not hardcode an internal enum of workflow states, starter templates provide intuitive defaults:
        *   *Field Surveys*: `○` (Pending) → `◐` (In Progress) → `✓` (Completed).
        *   *Desk-to-Field Verification*: `○` (Unanalyzed) → `✓` (Consensus Reached) → `!` (Flagged for Field Validation) → `?` (Disputed / Needs SME Review).

> **Cross-Platform Terminology & Parity**: See **[Terminology & Cross-Platform Parity](terminology.md)** for the complete master lexicon and parity matrix mapping Open Foris Collect One across Collect Earth Online (CEO), ODK Central/Collect, KoboToolbox, XLSForm, ArcGIS Survey123, and Open Foris Arena.


## Product Requirements

### Survey Design & Authoring (Web Console)

*   **Visual WYSIWYG Form Designer**:
    *   Build and reorder questions, nested groups, and repeating loops visually with contextual guidance cards—no coding or spreadsheet editing required.
    *   **Automatic Entity Sync**: Creating or editing a form automatically provisions and updates its backing Map feature schema (`save_to` bindings) behind the scenes, while allowing multi-form surveys to target shared map layers.
    *   **Quick-Start & Organizational Templates**: Launch simple point-drop or boundary-walk surveys in seconds using global starter templates, or save custom organizational templates (with their dictionary links) to standardize surveys across teams. Templates live in organization libraries alongside purposes and dictionary concepts.
    *   **Cross-Survey Form Copy/Paste**: Duplicate entire forms (preserving logic, choices, and styling) within a survey or across different surveys.
    *   **Custom Map Layer Styling**: Configure layer order, default visibility, fill/stroke colors, and marker symbols for map layers.
*   **Live Interactive Dual Previews (Mobile & Web)**:
    *   Test forms side by side in simulated **Mobile** and **Web** viewports before publishing.
    *   Interactively verify skip logic, validation constraints, calculated fields, and multi-language translations (e.g., English, French, Vietnamese, Spanish) in real time.
*   **Expressive Form Logic (XLSForm-Compliant)**:
    *   Supports conditional visibility (**Skip Logic**), input validation with localized error messages (**Constraints**), **Cascading Selects** (e.g., filtering villages by district), **Conditional Requirements**, **Background Calculations**, **Dynamic Repeat Counts**, **Variable Substitution** in labels (e.g., *"How long has ${farmer_name} managed this plot?"*), **Repeat Aggregations** (`sum`, `count`, `min`, `max`), and offline **Table Lookups** (`pulldata`).
*   **Harmonized Spatial Question Types**:
    *   **Drop a pin (Point)**: Combines GPS sensor capture with manual reticle placement.
    *   **Trace path (Line)**: Walked GPS path tracking or manual line drawing with live length calculation.
    *   **Draw or walk perimeter (Polygon)**: Walked boundary tracking or manual vertex drawing with live enclosed area (hectares/acres) and perimeter calculations.
    *   **Anti-Spoofing & Quality Policies**: Organizers can disable manual map drawing on any spatial question to require physical hardware GPS fixes on the ground, reject mock GPS locations, and enforce minimum GPS accuracy thresholds (e.g., `<= 5m`).

### Field Data Collection (Mobile App — Android & iOS)

*   **Guided Offline Preparation & Storage Guardrails**:
    *   **Take Offline Workflow**: Collectors select target map areas before leaving connectivity to pre-cache multi-zoom vector and satellite basemaps alongside survey forms, map layers, and data tables.
    *   **Storage Protection**: The app monitors available device storage, warns before space is exhausted, and lets users safely clear local copies of photos that have already synced to the cloud.
*   **Feature-First Map Navigation & Wayfinding**:
    *   **Unified Entity-Only Map**: Map layers are always **Map features** (spatial entities with live workflow status badges `○` / `◐` / `✓`), eliminating clutter or duplicate pins from raw form submissions. The geometry answers of a submission are drawn on the map only while that submission or its form is open.
    *   **Line-of-Sight Wayfinding**: Selecting a target map feature displays a live compass heading, bearing, and "as-the-crow-flies" distance to guide collectors under dense canopy where road routing fails.
    *   **Direct Action Launch & Submission Timeline**: Tapping a map feature marker opens its current attributes, chronological submission history, and one-tap buttons to launch linked follow-up forms or register a new map feature on the spot.
*   **Real-Time Spatial HUD & Capture Guardrails**:
    *   Displays live walked perimeter, enclosed area (in metric or imperial units), horizontal GPS accuracy, and elevation during capture.
    *   Provides tactile **haptic vibration feedback** when adding points/vertices, actively prevents **self-intersecting ("bowtie") polygons**, and displays the plot's unique, deterministically computed **GeoID** immediately upon save.
*   **Offline QR Code Geometry Exchange**:
    *   **Scan to Import**: Collectors can scan a QR code from a paper land certificate or partner app (such as WHIMO) to instantly populate, validate, and render a plot polygon or point into the active question without re-walking the boundary.
    *   **Display to Share**: Any captured geometry can be displayed on-screen as a high-contrast QR code for instant, 100% offline peer-to-peer handoff.
*   **Field Usability & On-Device Curation**:
    *   **Conversational Flexibility**: Jump non-linearly between questions during interviews, switch UI and form languages on the fly, and use split-screen landscape layouts on tablets.
    *   **On-Device Self-Correction**: Collectors can edit or delete their own field-created map features and submissions directly on-device to fix mistakes immediately.
    *   **Read-Only Viewer Mode**: Supervisors or guests with `Viewer` access can browse the map, map features, and submissions on mobile without accidentally modifying data.

### Visual Classification & Photo-Interpretation (Web Console)

Open Foris Collect One integrates **Collect Earth Online (CEO)** directly into the Web Console so institutions can run remote satellite interpretation and ground verification in a single project:

*   **Sample Design Generation**:
    *   Built-in statistical sampling engine supporting systematic grid, simple random, stratified random, and cluster designs within uploaded regions of interest (Shapefile/GeoJSON), plus support for configurable sub-plot sample point grids (e.g., 3x3 points per plot) or importing externally generated sample designs.
*   **Multi-Temporal Imagery & Time Series**:
    *   Configure project-specific imagery layers—including high-resolution basemaps, Planet NICFI mosaics, Sentinel-2 composites, Google Earth Engine layers, and WMS/WMTS/XYZ services—with side-by-side/swipe date comparison and per-plot spectral time-series charts.
    *   Automatically logs the exact imagery source and date used for every interpreted label.
*   **High-Throughput Interpretation & Consensus QA/QC**:
    *   Keyboard-driven plot navigation, embedded reference guides, and plot flagging/skipping for ambiguous plots (which can then be routed to mobile field teams for ground-truthing).
    *   Assign plots to multiple interpreters, track inter-interpreter agreement on a **Disagreement Dashboard**, resolve conflicts, and import legacy CEO projects without losing completed work.

### Data Review, Traceability, & Compliance

*   **Desktop Data Entry, QA/QC, & Interactive GIS Editing**:
    *   **Synchronized Table & Map Workspace**: Filter, sort (including by last updated date), search across attributes, and link map features to table rows via matching numerical badges.
    *   **Vertex-Level Boundary Refinement**: Drag, insert, or delete polygon vertices in the browser to correct GPS canopy drift against clear satellite imagery without re-surveying.
    *   **Media Inspection & Bulk Download**: Inspect photos in a high-resolution lightbox displaying embedded camera EXIF metadata (timestamp, device model, GPS coordinates) and bulk-download filtered media as ZIP archives.
    *   **Offline Conflict Resolution Queue**: When multiple offline collectors update the same map feature concurrently, all submission logs are preserved and conflicting feature attribute updates are routed to a side-by-side review queue for supervisor resolution.
*   **End-to-End Versioning, Soft Delete, & Audit Trails**:
    *   **Survey Lifecycle States**: Manage surveys across five states: **`SURVEY_STATE_DRAFT`** (design/testing, hidden from field apps), **`SURVEY_STATE_PUBLISHED`** (open for collection), **`SURVEY_STATE_CLOSED`** (collection ended, read-only), **`SURVEY_STATE_ARCHIVED`** (hidden from default lists, preserved for the record), and **`SURVEY_STATE_DELETED`** (soft-deleted, recoverable from the trash before purge), with visual diffs before publishing form updates.
    *   **Historical Rendering**: Every submission is always viewed using the exact form version active when it was collected, preventing broken labels or mismatched answers when forms evolve.
    *   **Non-Destructive Soft Delete & 30-Day Trash**: Deleting a question retires it from future collection while preserving all historical answers. Deleted surveys, forms, and submissions move to a 30-day recovery trash before permanent removal.
    *   **Immutable Audit Log**: Every schema change, submission edit, and geometry refinement is recorded in an exportable audit log with user identity, UTC timestamp, and before/after field diffs—allowing supervisors to inspect or revert any change.

### Exports, Farmer Receipts, & Ecosystem Integrations

*   **Schema-Harmonized Dataset Exports**:
    *   Export data as **CSV, GeoJSON, or Shapefile** with custom filenames and dedicated GPS accuracy and altitude columns.
    *   **Automatic Version Harmonization**: Exports automatically align submissions from older form versions to the latest published schema, with a one-click toggle to include or exclude soft-deleted questions.
*   **Standardized Summary PDFs & Offline Farmer Receipts**:
    *   Generate clean, publication-ready summary PDFs for any map feature or submission—featuring a high-contrast map snapshot, GeoID, calculated area/perimeter, and formatted responses.
    *   Available as individual or bulk PDF/ZIP downloads in the Web Console, and generated **100% offline on the Mobile App** so data collectors can share digital receipts via WhatsApp/Bluetooth or print physical receipts on portable Bluetooth printers at the farm gate.
*   **Partner Platform APIs & Webhooks**:
    *   Native bi-directional integration with **FAO FERM** (Framework for Ecosystem Restoration Monitoring) and **Open Foris Arena**, plus configurable real-time **Webhooks** with custom auth headers to stream incoming records into external national registries or enterprise pipelines.

### Governance, Sharing, & MAP Impact Dashboards

*   **Multi-Tenant Organizations & Flexible Sharing**:
    *   Users and surveys belong to **Organizations** with pooled resource quotas.
    *   **Stepped General Access Controls**: Share surveys with two stepped sliders, **Who can view data** and **Who can collect data**, across four audience stops (**Contributors & organizers**, **Invited people**, **Anyone in your organization**, and **Anyone**). Invite people by email (with bulk paste and automated invites) or by link / QR code for instant onboarding in the field, and optionally hide a survey that is open to **Anyone** from the survey directory.
    *   **Peer Visibility & Consent**: Organizers control whether collectors can see peers' submissions on the map or only their own, and can embed custom informed-consent questions directly inside forms without rigid app-level onboarding hurdles.
*   **Built-In Impact Measurement (MAP Framework)**:
    *   Organizers choose one or more **purposes** when creating a survey (e.g., *EUDR due diligence*, *Restoration monitoring (FERM)*, *Producer registration*). Each purpose (*Purpose Pack*) seeds starter forms whose questions are linked to standard **dictionary concepts**, and Collect One maps purposes and concepts to the **MAP pillars** behind the scenes:
        *   **Mitigation**: Hectares under restoration/afforestation, multi-wave tree survival rates, canopy density, and carbon/biomass indicators.
        *   **Adaptation**: Smallholder farmers and cooperatives registered, climate-resilient agroforestry adoption, and market-access readiness.
        *   **Protection**: Intact forest and buffer hectares monitored, deforestation-free plot boundaries verified (e.g., EUDR), disturbance alerts ground-truthed, and community tenure mapped.
    *   **Dictionary Linking**: While typing a question label in the Form Designer, organizers see non-intrusive suggestions from the dictionary; selecting one links the question (and fills in the type and choices for new questions) so its answers aggregate consistently across surveys and languages.
    *   **Organization Libraries**: Purposes, form templates, and dictionary concepts are defined per organization. The **"All users"** organization holds the global library that applies to every survey, curated by its Managers; organizations can add their own entries and hide global templates they don't use.
    *   Powers live **Organization & Survey MAP Dashboards** in the Web Console, a **Public Anonymized MAP Dashboard**, and **Automated Monthly Sponsor Digests**.
    *   See **[Impact Measurement](impact-measurement.md)** for the measurement approach and the **[library specification](../technical/model/library/00-introduction.md)** for the data model.


## Scale, Quotas, & Service Guardrails

### Platform Scale Targets

*   **1 Million Features & Submissions**: Both the Web Console and Mobile App are engineered to smoothly render and cluster up to **1,000,000 map features** (points, lines, and polygons) and ingest up to **1,000,000 submissions** per campaign.

### Tiered Quota Limits

Usage is governed at the organization and user level across two tiers *(see [#2820](https://github.com/google/ground-platform/issues/2820) for foundation-supported quota expansion)*:

<!-- mdformat off -->

| Administrative Scope (Survey Organizers) | Basic Tier (Default) | Sponsored Tier |
| :--- | :--- | :--- |
| **Maximum surveys per owner** | 5 | 100 |
| **Maximum forms per survey** | 5 | 10 |
| **Maximum questions per form** | 10 | 50 |
| **Maximum photo questions per form** | 1 | 10 |
| **Maximum preloaded map features** (`max_predefined_entities`) | 1,000 | 10,000 |
| **Maximum generated sample plots** (`max_generated_entities`) | 10,000 | 100,000 |
| **Maximum vertices per polygon ring** (`max_area_vertices`) | 5,000 | 50,000 |
| **Maximum collaborators in survey ACL** | 10 | 50 |

| Field Collection Scope (Per Data Collector) | Basic Tier (Default) | Sponsored Tier |
| :--- | :--- | :--- |
| **Maximum active surveys per user** | 5 | 100 |
| **Maximum field-created map features per user** | 100 | 200 |
| **Maximum submissions per preloaded map feature per user** | 10 | 50 |

<!-- mdformat on -->

### Universal Design & Input Guardrails

*   **Text Length Limits**: Survey/form titles up to **100 characters**; descriptions, choice labels, and feature properties up to **255 characters**; instruction notes up to **1,024 characters**; open text responses default to **255 characters** (single-line) and **2,000 characters** (multiline), overridable per question via an explicit `string-length(.) <= N` constraint.
*   **Geometry & Media Limits**: Polygon vertex counts are governed by the tiered `max_area_vertices` quota (**5,000** Basic / **50,000** Sponsored, replacing the former fixed 50-vertex limit); photo downscaling is configured per question via XForms `orx:max-pixels` (long-edge pixel bound; photos are never upscaled), honoring EXIF orientation upright without stripping EXIF metadata.


## Not in Scope & Future Work

To keep Open Foris Collect One focused on cross-platform reliability, XLSForm compatibility, and visual classification parity, the following items are **out of scope for the initial release** and tracked as **[feature requests](https://github.com/google/ground-platform/issues)**:

*   **Direct Database Streaming (P3)**: Live two-way sync with Google Sheets, BigQuery, or Earth Engine feature tables (use CSV/GeoJSON/Shapefile exports, webhooks, or REST APIs instead).
*   **Custom Mobile Tile Services & Offline Drone Rasters (P3)**: Custom WMS/XYZ layers are supported in the Web Console for visual classification, while Mobile App offline basemaps standardize on built-in vector and satellite tiles (no sideloaded MBTiles, COGs, or UAV orthomosaics on mobile).
*   **Dynamic On-Map Heatmaps & Custom BI Charts (P3)**: Beyond the built-in **MAP Impact Dashboards**, **Per-Plot Spectral Time Series**, and **Visual Classification QA/QC Dashboards**, ad-hoc statistical charting is left to external GIS/BI tools.
*   **Refreshed Public Website**: See the **[Website Outline](website-outline.md)** document for the proposed `openforis.org/collect-one` structure and copy strategy.

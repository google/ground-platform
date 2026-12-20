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

# Open Foris Collect One Website Outline

## Global Navigation & Sitemap

The website `openforis.org/collect-one` serves as a lightweight, GitHub-driven,
shared home for technical developers, survey organizers, remote-sensing
interpreters, and field data collectors using **Open Foris Collect One**—the
natural evolution of **Open Foris Ground** and **Collect Earth Online (CEO)**
co-maintained by **FAO** and **SIG** in collaboration with **Google**:

*   **Header Navigation**:
    *   **Features**: Direct link to XLSForm parity, Map-first, Offline
        satellite basemaps.
    *   **Use Cases**: Forest Monitoring (EUDR), Ecosystem Restoration (FERM),
        Smallholder Supply Chains.
    *   **Pricing & Quotas**: Matrix of Basic vs. Sponsored tiers.
    *   **Docs Hub**: Developer Guides and Survey Organizer handbooks.
    *   **Community**: Open Foris Governance Charter, Steering Committee, GitHub
        Repository.
*   **Primary CTA Buttons**:
    *   **"Open Web Console"** (redirects to the cloud-hosted web survey
        designer).
    *   **"Download App"** (direct links to Google Play and Apple App Store).

## Page-by-Page Copy Strategy

## Home Page

*   **Hero Section**:
    *   *Headline*: "Map-Centric, Offline-First Field Data Collection for
        Environmental and Social Impact."
    *   *Sub-headline*: "Now natively on **Android and iOS**. Fully compatible
        with XLSForm and XForms schemas."
    *   *Visuals*: A split screen showcasing the Web WYSIWYG editor with live
        mobile and web previews preloading a farm registry next to an active
        mobile screen displaying a walked cocoa perimeter in Ghana with live
        acreage calculations.
*   **The Interoperability Difference**: Section explaining the key value
    propositions:
    *   **We are Map-First**: Traditional apps are form-first; we are built for
        projects where the geographical feature on the map is the primary unit
        of work.
    *   **Zero-Config XLSForm Sync**: Import existing forms instantly.
    *   **Preloaded Entity Registries**: Track subjects longitudinally over
        time.
*   **Trust Logos**: Google, FAO, SERVIR, SIG, YouthMappers.

## Features Page

*   **Pillar 1: WYSIWYG Web Console & Desktop GIS**: No-code visual form editor
    with live mobile and web form previews, versioned surveys and forms,
    in-browser survey data collection, interactive point and polygon drawing and
    vertex editing, entity and submission summary PDF generation and download,
    and administrative dataset governance with complete audit logging and
    version-harmonized data exports.
*   **Pillar 2: Rugged Mobile Client**: Cross-platform shared core, offline
    basemap caching, three native geometry question types, QR code geometry
    capture, on-device entity and submission PDF generation and sharing,
    toggleable geometries, and live area/perimeter/line HUD.
*   **Pillar 3: Data Pipelines & APIs**: Extensible data enrichment hooks, local
    GeoID generation, built-in satellite visual interpretation, and partner APIs/webhooks for FERM and Open Foris Arena.

## Use Cases Page

*   **Traceable Supply Chains (Ghana Cocoa & Burundi Coffee)**: Case study copy
    detailing how 21,000 cocoa polygons and 30,000 coffee plots were mapped to
    comply with EUDR regulations.
*   **Ecosystem Restoration & M&E (Kenya)**: Highlighting Nandi County's
    cooperative success, where local farmers achieved 60% mapping coverage of
    their cooperatives in under two months.

## Pricing & Quotas Page

*   **Basic Plan (Free & Self-Service)**: Explicitly details the Basic limits
    (max 5 surveys, 1,000 predefined entities, 10,000 generated sample plots,
    5,000 vertices per polygon ring, 10 ACL users) to manage resource
    consumption.
*   **Sponsored Plan (Managed/Institutional)**: Details the Sponsored limits
    (max 100 surveys, 10,000 predefined entities, 100,000 generated sample
    plots, 50,000 vertices per polygon ring, 50 ACL users) and prioritized
    support. *(Custom XYZ basemap layers are configurable by any organization
    Manager, not restricted to the Sponsored tier.)*
*   **Paid Quota Expansion (Roadmap)**: Outlines future self-service options for
    non-profits to purchase additional quota via a foundation-supported payment
    model to scale beyond Basic tier limits.

## Docs Hub & Developer Portal

To eliminate documentation redundancy, this page utilizes a clean markdown
reader that dynamically renders files hosted directly in the GitHub repository:

*   **Survey Organizer Guides**: Form design, schema versioning and draft
    publishing, preloading lookups, audit log inspection, entity and submission
    summary PDF generation, and exporting CSV/GeoJSON datasets with soft-deleted
    question controls.
*   **Data Collector Handbooks**: Offline map caching guides, wayfinding
    checklists, QR code geometry scanning, on-device PDF generation/sharing, and
    external GNSS Bluetooth receiver integration.
*   **Developer & Maintainer Docs**: Consolidated backend deployment,
    cross-platform mobile build guides, and Cloud Marketplace deployment
    scripts.

## Community & Governance Page

*   **Open Foris Governance Charter**: The operational guidelines and bylaws of
    the joint Open Foris framework uniting Ground and Collect Earth Online into
    Open Foris Collect One.
*   **Co-Maintenance & Steering Committee**: Introducing joint stewardship by
    **FAO** and **SIG** alongside **Google**, **SERVIR**, and regional SMEs.
*   **Get Involved**: Links to Google Groups mailing list, biweekly standup
    notes, and GitHub issues triaged for community contributions.

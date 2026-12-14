<!--
 Copyright 2026 The Collect One Authors.

 Licensed under the Apache License, Version 2.0 (the "License");
 you may not use this file except in compliance with the License.
 You may obtain a copy of the License at

     http://www.apache.org/licenses/LICENSE-2.0

 Unless required by applicable law or agreed to in writing, software
 distributed under the License is distributed on an "AS IS" BASIS,
 WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 See the License for the specific language governing permissions and
 limitations under the License.
-->

# Domain Layer

**TL;DR:** The `domain` package is the innermost core of the Collect One clients' Clean Architecture, containing pure Kotlin business models, repository contracts, and reusable use cases with zero dependencies on UI, storage, or platform frameworks.

## Scope & Purpose

The Domain layer defines *what* the application does independently of *how* data is stored or rendered. It is divided into six sub-packages:

- `model/`: Immutable domain entities, value objects, geometry/measurement types, and pure domain transformation rules (including `model/editor/` for Survey and Form authoring models, derivation, and projection).
- `importer/`: Builds editor models from form definitions (`FormDef`) and Collect Earth projects (`FormImport`, `CollectEarthIdmParser`, and the constraint, display-logic, and status-rule importers).
- `exporter/`: Compiles editor models into XForms-modelled form definitions (`FormDef`) (`EditorXFormsGenerator`, `XFormsEntityPlan`, `XFormsDatasetInstances`) and publishes drafts (`FormPublishing`). Also declares `RecordReportExporter`, the port through which data collection builds and delivers the printable reports of records.
- `validation/`: Validates editor models (`FormEditorValidator`, `EntityDatasetValidator`, `SaveToValidator`) and holds the validation rules of questions (`ValidationRules`).
- `repository/`: Abstract repository interfaces (`SurveyRepository`, `SurveyEditorRepository`, `MutationRepository`, `OrganizationRepository`, `AuthRepository`, `SettingsRepository`, `LocationRepository`, `PlaceRepository`, `InitialSyncRepository`, `TransactionRunner`) that define reactive `Flow` queries and `suspend` mutation contracts.
- `usecase/`: Reusable business logic, multi-repository transactional workflows, and domain algorithms (`CompleteFormSubmissionUseCase`, `LaunchFormUseCase`, `ClusterMapFeaturesUseCase`, `ComputeWayfindingNavigationUseCase`, `CreateSurveyUseCase`, etc.).

## Role in the Overall Architecture

In the concentric Clean Architecture model, `domain/` occupies the center ring:

```
UI Layer (ui/<feature>/*: ViewModels, UI state, views)
        ↓ depends on
Domain Layer (domain/usecase/* → domain/repository/* → domain/model/*)
        ↑ implemented by
Data Layer (data/repository/*)
```

Both the **UI** layer and the **Data** layer depend inward on `domain/`. Repository interfaces live here so that ViewModels and Use Cases can orchestrate data access without coupling to `data/`.

## Dependency Rules

- **Inbound access**: Consumed by `ui/`, `data/`, and `di/`.
- **Outbound dependencies**: Pure Kotlin (`kotlinx.coroutines`, `org.openforis.collectone.core.*` shared domain primitives). Enforced by `LayerDependencyArchitectureTest`, `domain/` **never** imports `data/`, `client/`, `di/`, `ui/`, or Compose UI libraries.

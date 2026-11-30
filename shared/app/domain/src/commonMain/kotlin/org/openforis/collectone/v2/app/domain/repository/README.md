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

# Domain Repository Contracts

**TL;DR:** The `domain/repository` package defines the pure Kotlin interfaces through which Use Cases and ViewModels observe and mutate application state.

## Scope & Purpose

Following the Dependency Inversion Principle, repository contracts are owned by the Domain layer and implemented by the Data layer (`data/repository/`). Each interface exposes cold/hot Kotlin `Flow` streams for reactive state observation and `suspend` functions for state mutations:

- `SurveyRepository`: Observe and mutate surveys, active survey selection, forms, map layers, geospatial entities, and records/submissions.
- `SurveyEditorRepository`: Load, observe (`observeDraft`), and save (`saveDraft`) `SurveyEditorDraft` instances with automatic runtime projection.
- `MutationRepository`: Observe and update the offline upload/mutation queue.
- `ImpactEventRepository`: Append-only log of impact events (exports, receipts, survey closes) and their upload state.
- `OrganizationRepository`: Observe and mutate organizations, members, roles, and imagery sources.
- `LibraryRepository`: Observe and update each organization's library (concepts, Form templates, Purpose Packs, export profiles, and hidden global entries); the `"All users"` library is the global library.
- `AuthRepository`: Observe authentication state and trigger sign-in/sign-out transitions.
- `SettingsRepository`: Observe and update user preferences, units, theme, and offline basemap settings.
- `LocationRepository`: Query and update device GNSS/GPS location state.
- `PlaceRepository`: Search geocoded places for map navigation and survey area selection.
- `SampleDataRepository`: Seed the local data store with sample data, or reset it to them.
- `OfflineMapRepository`: The map areas saved on the device for offline use: estimate, name, save, cancel, resume, and remove them, and observe their layers' download progress.
- `DeviceStorageRepository`: The device's measured free and total storage.
- `UserDataSyncRepository`: Progress of the initial sync with the user data service, whether the user's changes are saved, and when the device last synced.
- `NoticeRepository`: The session's notice, one short message at a time, that whichever screen is visible shows. In memory, one per client session.
- `OpenOrganizationRepository`: Which organization the web console's organization page shows. In memory, not stored.
- `TransactionRunner`: Execute multi-repository writes atomically within a single transaction.

## Role in the Overall Architecture

`domain/repository/` decouples business logic and presentation from persistence details:

```
ViewModels (ui/<feature>/*ViewModel) & Use Cases (domain/usecase/*)
        ↓ call interfaces in
Domain Repository Contracts (domain/repository/*)
        ↑ implemented by
Repository Implementations (data/repository/*)
```

Because ViewModels and Use Cases depend only on these interfaces, unit tests in `commonTest` can inject lightweight fake repositories or in-memory test stores without spinning up platform clients.

## Dependency Rules

- **Inbound access**: Consumed by `domain/usecase/`, the feature ViewModels (`ui/<feature>/`), `di/`, and implemented by `data/repository/`.
- **Outbound dependencies**: Depends only on `domain/model/` and `kotlinx.coroutines.flow.Flow`. Enforced by `LayerDependencyArchitectureTest`, `domain/repository/` **never** imports `data/`, `client/`, `di/`, or `ui/`.

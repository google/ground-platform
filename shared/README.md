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

# Collect One Shared Multiplatform Modules (`shared/`)

This directory contains all shared Protocol Buffer schemas and Kotlin
Multiplatform (KMP) / Compose Multiplatform (CMP) modules used across the
Collect One platform applications (`androidApp`, `webApp`, and
`mobileWebApp`).

## Submodules

| Directory | Gradle project | Targets | Description |
| :--- | :--- | :--- | :--- |
| [`protos/`](protos/README.md) | *(Proto3 Schemas)* | All Platforms | Canonical `.proto` contracts for common primitives, forms, surveys, operational data, sync, and client state. |
| [`assets/`](assets/README.md) | *(Static Assets)* | All Platforms | Shared visual brand assets (logo and app icon). |
| [`core/`](core/README.md) | `:shared:core` | JVM, JS, WasmJS | Pure KMP runtime: TextProto/JSON serialization, XPath 1.0 + XForms evaluator, reactive `FormEngine`, sparse mutations, and GeoID/KML (no UI/Compose or Android dependencies; Android consumes the JVM target). |
| [`ui/`](ui/README.md) | `:shared:ui` | Android/JVM, JS, WasmJS | Shared Compose Multiplatform theme (`AppTheme`), design tokens, and the form runner (`MobileFormRunner`). |
| [`map/`](map/README.md) | `:shared:map` (+ `geometry`) | Android/JVM, WasmJS | Compose Multiplatform map (`AppMap`) with per-platform native renderers and Compose-free geometry types in [`map/geometry/`](map/geometry/) (`:shared:map:geometry`). |
| [`app/`](app/README.md) | `:shared:app` (+ subprojects) | Android/JVM, WasmJS | Shared client application core split by Clean Architecture layer (`domain`, `data`, `resources`, `ui-common`), feature modules, test fixtures, and session shell/composition root. |
| [`web/`](web/README.md) | `:shared:web` (+ subprojects) | JVM (tests), WasmJS | Web Console shell (`WebConsoleApp()`), web domain, resources, shared UI, page feature modules, and test fixtures hosted by `webApp`. |
| [`mobile/`](mobile/README.md) | `:shared:mobile` | Android/JVM, WasmJS | Shared mobile screens, navigation, services (`ConnectivityMonitor`), and `MobileApp()` root shared across `androidApp` and `mobileWebApp`. |

See [`docs/technical/client/modules.md`](../docs/technical/client/modules.md) for the enforced Gradle dependency graphs across `shared/app` and `shared/web`.

## Dependency Layering

```text
           ┌──────────────────────────────────────┐
           │            shared/protos             │
           └──────────────────▲───────────────────┘
                              │ (Wire codegen)
           ┌──────────────────┴───────────────────┐
           │             shared/core              │
           │           (JVM, JS, Wasm)            │
           └─────────▲──────────────────▲─────────┘
                     │                  │
     ┌───────────────┴──────┐   ┌───────┴────────────────┐
     │      shared/ui       │   │   shared/map (+geom)   │
     │  (Android/JVM/Wasm)  │   │   (Android/JVM/Wasm)   │
     └───────────────▲──────┘   └──────────▲─────────────┘
                     │                     │
                     └───────────┬─────────┘
                                 │
                     ┌───────────┴──────────────┐
                     │        shared/app        │
                     │ (domain, data, features) │
                     └──────▲────────────▲──────┘
                            │            │
             ┌──────────────┴───┐    ┌───┴──────────────┐
             │  shared/mobile   │    │    shared/web    │
             │  (Android/Wasm)  │    │ (JVM tests/Wasm) │
             └──▲────────────▲──┘    └────────▲─────────┘
                │            │                │
       ┌────────┴─┐ ┌────────┴────┐     ┌─────┴──────┐
       │androidApp│ │mobileWebApp │     │   webApp   │
       └──────────┘ └─────────────┘     └────────────┘
```

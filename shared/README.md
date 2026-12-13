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
Collect One platform applications (`androidApp`, `iosApp`, `webApp`,
`mobileWebApp`, and `balloonFormApp`).

## Submodules

| Directory | Gradle project | Targets | Description |
| :--- | :--- | :--- | :--- |
| [`protos/`](protos/README.md) | *(Proto3 Schemas)* | All Platforms | Canonical `.proto` contracts for common primitives, forms, surveys, operational data, organizations, libraries, Earth Engine expressions, sync, feedback, and client state. |
| [`assets/`](assets/README.md) | *(Static Assets)* | All Platforms | Canonical global library `.textproto` seeds (`assets/library/`) and shared visual brand assets. |
| [`core/`](core/README.md) | `:shared:core` | JVM, iOS, JS, WasmJS | Pure KMP runtime: XForms/TextProto/JSON serialization, XPath 1.0 + XForms evaluator, reactive `FormEngine`, sparse mutations, sampling, GeoID/KML, and impact calculations (no UI/Compose or Android dependencies; Android consumes the JVM target). |
| [`ui/`](ui/README.md) | `:shared:ui` (+ `testing`) | Android/JVM, iOS, JS, WasmJS | Shared Compose Multiplatform theme (`AppTheme`), design tokens, form runners (`MobileFormRunner`, `CompactFormRunner`), and example form fixtures (`:shared:ui:testing`). |
| [`map/`](map/README.md) | `:shared:map` (+ `geometry`) | Android/JVM, iOS, WasmJS | Compose Multiplatform map (`AppMap`) with per-platform native renderers and Compose-free geometry types in [`map/geometry/`](map/geometry/) (`:shared:map:geometry`). |
| [`app/`](app/README.md) | `:shared:app` (+ subprojects) | Android/JVM, WasmJS, iOS (opt-in) | Shared client application core split by Clean Architecture layer (`domain`, `data`, `resources`, `ui-common`), feature modules, test fixtures, and session shell/composition root. |
| [`web/`](web/README.md) | `:shared:web` (+ subprojects) | JVM (tests), WasmJS | Web Console shell (`WebConsoleApp()`), web domain, resources, shared UI, page feature modules, and test fixtures hosted by `webApp`. |
| [`mobile/`](mobile/README.md) | `:shared:mobile` | Android/JVM, WasmJS, iOS (opt-in) | Shared mobile screens, navigation, services (`ConnectivityMonitor`), and `MobileApp()` root shared across `androidApp`, `iosApp`, and `mobileWebApp`. Exports `AppMobile` XCFramework for Xcode. |

See [`docs/technical/client/modules.md`](../docs/technical/client/modules.md) for the enforced Gradle dependency graphs across `shared/app` and `shared/web`.

## Dependency Layering

```text
           ┌──────────────────────────────────────┐
           │            shared/protos             │
           └──────────────────▲───────────────────┘
                              │ (Wire codegen)
           ┌──────────────────┴───────────────────┐
           │             shared/core              │
           │        (JVM, iOS, JS, Wasm)          │
           └─────────▲──────────────────▲─────────┘
                     │                  │
     ┌───────────────┴──────┐   ┌───────┴────────────────┐
     │      shared/ui       │   │   shared/map (+geom)   │
     │ (Android/JVM/iOS/Wasm)│   │  (Android/JVM/iOS/Wasm)│
     └───────▲──────────▲───┘   └──────────▲─────────────┘
             │          │                  │
  ┌──────────┴────┐     └────────┬─────────┘
  │balloonFormApp │              │
  │   (WasmJS)    │  ┌───────────┴──────────────┐
  └───────────────┘  │        shared/app        │
                     │ (domain, data, features) │
                     └──────▲────────────▲──────┘
                            │            │
             ┌──────────────┴───┐    ┌───┴──────────────┐
             │  shared/mobile   │    │    shared/web    │
             │(Android/iOS/Wasm)│    │ (JVM tests/Wasm) │
             └─▲──────▲──────▲──┘    └────────▲─────────┘
               │      │      │                │
       ┌───────┴─┐ ┌──┴───┐ ┌┴────────────┐ ┌─┴──────────┐
       │androidApp│ │iosApp│ │mobileWebApp │ │   webApp   │
       └─────────┘ └──────┘ └─────────────┘ └────────────┘
```

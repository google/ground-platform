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

# Collect One Shared Assets (`shared/assets/`)

Canonical non-code assets shared across the Collect One clients and backend.

## Contents

-   **`library/`**: Global library seed files (`core.textproto`,
    `eudr.textproto`, `ferm.textproto`, `iplc.textproto`, `lulc.textproto`,
    `pame.textproto`, `timber.textproto`). Each file is a
    `openforis.collectone.v1.library.LibraryBundle` message defining shared
    concepts, form templates, Purpose Packs, and export profiles (see
    [`docs/technical/model/library/`](../../docs/technical/model/library/00-introduction.md)).
-   **`logo.svg`** & **`app_icon.png`**: Shared visual brand assets.

## Regenerating Global Library Seeds

`GlobalLibrarySeedTest` keeps `library/*.textproto` in sync with the Kotlin
seed fixtures in `:shared:app:testing` (`GlobalLibrarySeedData.kt`). After
updating the Kotlin fixtures, rewrite the `.textproto` files from the repository
root:

```bash
./gradlew :shared:app:data:jvmTest -PregenerateLibrarySeed
```

/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */

// When embedded inside a sandboxed KML balloon iframe without `allow-same-origin`
// (such as Google Earth Web), Chromium throws a SecurityError merely reading the
// `window.caches` getter, which aborts Compose Multiplatform's `supportsCacheApi()`
// check before font and string resources can load.
try {
  void window.caches;
} catch (e) {
  try {
    Object.defineProperty(window, 'caches', {
      value: undefined,
      configurable: true,
    });
  } catch (_) {}
}

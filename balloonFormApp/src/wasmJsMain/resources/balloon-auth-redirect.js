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

// Redirect standalone `/balloon/balloon-auth.html` requests to the root `/balloon-auth.html`
// page when hosted alongside the Web Console so Firebase OAuth popups run without COEP.
if (window.location.pathname.indexOf('/balloon/') !== -1) {
  window.location.replace(
    window.location.origin + '/balloon-auth.html' + window.location.search + window.location.hash
  );
}

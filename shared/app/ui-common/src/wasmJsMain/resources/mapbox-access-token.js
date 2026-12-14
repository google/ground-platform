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

// Mapbox access token for Mapbox GL JS (text glyphs) and Mapbox lookups, from the
// `mapbox_token` URL parameter, window.MAPBOX_ACCESS_TOKEN, or local storage
// (COLLECT_ONE_MAPBOX_TOKEN). The survey maps' basemap tiles don't need one.
(function () {
  function resolveAccessToken() {
    try {
      const params = new URLSearchParams(window.location.search || '');
      const fromQuery = params.get('mapbox_token');
      if (fromQuery && fromQuery.startsWith('pk.')) return fromQuery;
      if (
        window.MAPBOX_ACCESS_TOKEN &&
        String(window.MAPBOX_ACCESS_TOKEN).startsWith('pk.')
      ) {
        return String(window.MAPBOX_ACCESS_TOKEN);
      }
      const stored =
        window.localStorage &&
        window.localStorage.getItem('COLLECT_ONE_MAPBOX_TOKEN');
      if (stored && stored.startsWith('pk.')) return stored;
    } catch (e) {}
    return '';
  }
  const token = resolveAccessToken();
  if (token) {
    window.MAPBOX_ACCESS_TOKEN = token;
    if (window.mapboxgl) window.mapboxgl.accessToken = token;
  }
})();

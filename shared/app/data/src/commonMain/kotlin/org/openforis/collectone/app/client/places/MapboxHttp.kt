/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.client.places

import io.ktor.client.HttpClient

/** HTTP client for Mapbox requests, or `null` on platforms without a network client yet. */
internal expect fun createPlacesHttpClient(): HttpClient?

/** A Mapbox public access token (`pk.…`) configured for this session, if any. */
internal expect fun mapboxAccessToken(): String?

/** How long a Mapbox lookup may take before it is given up. */
internal const val MAPBOX_REQUEST_TIMEOUT_MS: Long = 5_000L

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
package org.openforis.collectone.v2.app.domain.model.whisp

import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.domain.model.displayProperties

/** Default key prefix attached to Open Foris Whisp enrichment properties on entities. */
const val WHISP_PROPERTY_PREFIX = "whisp_"

/** True when [this] property key was added by Open Foris Whisp enrichment. */
fun String.isWhispPropertyKey(): Boolean = startsWith(WHISP_PROPERTY_PREFIX)

/**
 * Organizer-defined properties of the entity, excluding both presentation keys and `whisp_*`
 * enrichment fields (which have their own Risk analysis presentation).
 */
val GeospatialEntityItem.regularDisplayProperties: List<Pair<String, String>>
  get() = displayProperties.filterNot { (key, _) -> key.isWhispPropertyKey() }

/** True when the entity carries any `whisp_*` enrichment properties. */
val GeospatialEntityItem.hasWhispAnalysis: Boolean
  get() = properties.keys.any { it.isWhispPropertyKey() }

/** Structured Open Foris Whisp risk analysis parsed from [GeospatialEntityItem.properties]. */
val GeospatialEntityItem.whispAnalysis: WhispAnalysis?
  get() = WhispAnalysis.parse(properties)

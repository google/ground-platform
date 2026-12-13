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
@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package org.openforis.collectone.core.geo.io

import org.openforis.collectone.proto.common.Position

internal fun StringBuilder.appendLookAt(indent: String, center: Position, range: Int) {
  appendLine("$indent<LookAt>")
  appendLine(
    "$indent  <longitude>${KmlBalloonWriter.formatDecimal(center.longitude, 6)}</longitude>"
  )
  appendLine("$indent  <latitude>${KmlBalloonWriter.formatDecimal(center.latitude, 6)}</latitude>")
  appendLine("$indent  <altitude>0</altitude>")
  appendLine("$indent  <range>$range</range>")
  appendLine("$indent  <tilt>0</tilt>")
  appendLine("$indent  <heading>0</heading>")
  appendLine("$indent  <altitudeMode>relativeToGround</altitudeMode>")
  appendLine("$indent</LookAt>")
}

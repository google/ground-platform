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
package org.openforis.collectone.v2.web.ui.surveyeditor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.openforis.collectone.v2.app.ui.text.UiText
import org.openforis.collectone.v2.core.geo.io.GeoIssue
import org.openforis.collectone.v2.core.geo.io.GeoIssueSeverity
import org.openforis.collectone.v2.web.ui.text.geoIssueText

/** One line of an [IssueList]: an error or a warning, in the user's language. */
data class IssueLine(val severity: GeoIssueSeverity, val text: UiText)

/** This file problem as a line of an [IssueList]. */
fun GeoIssue.toIssueLine(): IssueLine = IssueLine(severity, geoIssueText(this))

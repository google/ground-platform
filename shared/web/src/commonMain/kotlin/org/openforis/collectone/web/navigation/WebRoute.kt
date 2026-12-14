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
package org.openforis.collectone.web.navigation

import kotlinx.serialization.Serializable

/**
 * A page of the web console: a destination of its `NavHost` and a URL of its own (see
 * [WebUrls.pathOf]).
 *
 * Optional arguments that name a part of a page (a tab, a wizard step, an editor section) are URL
 * segments (see [WebUrls]); `null` is the page's default part.
 */
sealed interface WebRoute

/** The landing page: the surveys the signed-in user can open. */
@Serializable data object SurveysRoute : WebRoute

/** The map and data tables of the survey [surveyId]. */
@Serializable data class SurveyDashboardRoute(val surveyId: String) : WebRoute

/**
 * The Survey editor of [surveyId], showing [section]: `sharing`, `forms/<key>`, `datasets/<key>`,
 * or `null` for the survey details.
 */
@Serializable
data class SurveyEditorRoute(val surveyId: String, val section: String? = null) : WebRoute

/** The 5-step Survey Creation Wizard, on [step] (`null` for the first step). */
@Serializable data class CreateSurveyRoute(val step: String? = null) : WebRoute

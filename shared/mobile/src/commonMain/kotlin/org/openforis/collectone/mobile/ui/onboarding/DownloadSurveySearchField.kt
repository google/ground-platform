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
package org.openforis.collectone.mobile.ui.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.ui.common.CompactSearchField
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_clear_search_content_description
import org.openforis.collectone.mobile.resources.mobile_download_survey_search_content_description
import org.openforis.collectone.mobile.resources.mobile_download_survey_search_placeholder

/**
 * Compact search field of the Download survey screen: a search icon, the [query] (or a
 * placeholder), and a clear button on the right while there is a query.
 */
@Composable
internal fun DownloadSurveySearchField(
  query: String,
  onQueryChange: (String) -> Unit,
  onClear: () -> Unit,
  modifier: Modifier = Modifier,
) {
  CompactSearchField(
    query = query,
    onQueryChange = onQueryChange,
    onClear = onClear,
    placeholder = stringResource(Res.string.mobile_download_survey_search_placeholder),
    searchContentDescription =
      stringResource(Res.string.mobile_download_survey_search_content_description),
    clearContentDescription = stringResource(Res.string.mobile_clear_search_content_description),
    modifier = modifier,
    inputTraversalIndex = 0f,
  )
}

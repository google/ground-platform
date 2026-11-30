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
package org.openforis.collectone.v2.web.ui.shell

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.di.AppData
import org.openforis.collectone.v2.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn

/** Owns the web console shell's recently-opened survey ID history. */
class WebShellViewModel(dispatcher: CoroutineDispatcher = ViewModelDispatcher) :
  ViewModel(viewModelScopeOn(dispatcher)) {
  private val mutableRecentSurveyIds = MutableStateFlow<List<String>>(emptyList())
  val recentSurveyIds: StateFlow<List<String>> = mutableRecentSurveyIds.asStateFlow()

  fun recordSurveyOpened(surveyId: String, previousActiveSurveyId: String? = null) {
    mutableRecentSurveyIds.update { current ->
      val head = listOfNotNull(surveyId, previousActiveSurveyId?.takeIf { it.isNotBlank() })
      (head + current).distinct().take(MAX_RECENT_SURVEYS)
    }
  }

  fun resetRecentSurveys() {
    mutableRecentSurveyIds.value = emptyList()
  }

  /** Up to 5 recently viewed surveys of [data], starting with the currently active survey. */
  fun recentSurveys(data: AppData): List<SurveyPreviewItem> {
    val byId = data.surveys.associateBy { it.id }
    val orderedIds =
      (listOf(data.activeSurveyId) + recentSurveyIds.value + data.surveys.map { it.id }).distinct()
    return orderedIds.mapNotNull { byId[it] }.take(MAX_RECENT_SURVEYS)
  }

  private companion object {
    const val MAX_RECENT_SURVEYS = 5
  }
}

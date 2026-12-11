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
package org.openforis.collectone.mobile

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.openforis.collectone.app.domain.model.editor.SurveyAccess

/**
 * The survey a mobile host was asked to open by a share link or QR code, until [MobileApp] opens
 * it.
 *
 * The operating system hands the link to the host (`collectone://surveys/<id>`, from the Android
 * activity's intent or the iOS app's `onOpenURL`), often before the app's session exists and
 * sometimes before the user has signed in. The host passes it to [open]; [MobileApp] opens the
 * survey once the user is past onboarding, then calls [consume]. Process-wide, as the hosts' entry
 * points are; only the latest link is kept.
 */
object SurveyLinks {
  private val _pendingSurveyId = MutableStateFlow<String?>(null)

  /** The ID of the survey waiting to be opened, or `null`. */
  val pendingSurveyId: StateFlow<String?> = _pendingSurveyId.asStateFlow()

  /**
   * Asks the app to open the survey [link] names, when it is a survey link or a survey ID
   * ([SurveyAccess.surveyIdFromLink]). Returns whether it is one, so hosts can pass other URLs on
   * (iOS delivers the sign-in callback the same way).
   */
  fun open(link: String?): Boolean {
    val surveyId = link?.let(SurveyAccess::surveyIdFromLink) ?: return false
    _pendingSurveyId.value = surveyId
    return true
  }

  /**
   * Stops waiting to open [surveyId]. Returns `false` when it is no longer the survey waiting (it
   * was opened already, or a later link replaced it).
   */
  fun consume(surveyId: String): Boolean = _pendingSurveyId.compareAndSet(surveyId, null)
}

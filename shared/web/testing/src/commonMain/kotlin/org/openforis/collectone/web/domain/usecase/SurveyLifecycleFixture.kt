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
package org.openforis.collectone.web.domain.usecase

import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import org.openforis.collectone.app.data.datasource.local.store.LocalStore
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.data.repository.AuthRepositoryImpl
import org.openforis.collectone.app.data.repository.SurveyRepositoryImpl
import org.openforis.collectone.app.testing.FakeClock

/** A [SurveyLifecycleUseCase] over [store] with a settable clock. */
class SurveyLifecycleFixture(val store: LocalStore = seededStore()) {
  val clock = FakeClock(Instant.parse("2026-10-07T00:00:00Z"))
  val surveyRepository = SurveyRepositoryImpl(store)
  val authRepository = AuthRepositoryImpl()
  val lifecycle =
    SurveyLifecycleUseCase(
      surveyRepository = surveyRepository,
      clock = clock,
    )

  fun survey(id: String) = runNow { surveyRepository.getSurveys().first { it.id == id } }
}

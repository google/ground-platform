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
package org.openforis.collectone.app.data.seed

import org.openforis.collectone.app.data.seed.backend.BackendStaticSurveyEditorData
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft

/**
 * Facade delegating to [BackendStaticSurveyEditorData] (static sample data moved out of the client
 * and into the Kotlin gRPC backend service).
 */
object SampleSurveyEditorData {
  const val MEKONG_DELTA_SURVEY_ID: String = BackendStaticSurveyEditorData.MEKONG_DELTA_SURVEY_ID

  fun kenyaCoffeeDraft(derived: SurveyEditorDraft): SurveyEditorDraft =
    BackendStaticSurveyEditorData.kenyaCoffeeDraft(derived)

  fun mekongDeltaDraft(derived: SurveyEditorDraft): SurveyEditorDraft =
    BackendStaticSurveyEditorData.mekongDeltaDraft(derived)

  fun kenyaSurveyArea(): SurveyArea = BackendStaticSurveyEditorData.kenyaSurveyArea()

  fun kenyaSharing(): SharingSettings = BackendStaticSurveyEditorData.kenyaSharing()

  fun mekongDeltaSharing(): SharingSettings = BackendStaticSurveyEditorData.mekongDeltaSharing()

  fun farmers(): EntityDataset = BackendStaticSurveyEditorData.farmers()

  fun treeSpecies(): EntityDataset = BackendStaticSurveyEditorData.treeSpecies()
}

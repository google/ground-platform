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
package org.openforis.collectone.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.core.forms.model.ControlState
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer

/** A [FormRunnerViewModel] over the form whose `FormDef` textproto is given. */
internal fun formController(formTextProto: String): FormRunnerViewModel =
  FormRunnerViewModel(formDef = TextProtoSerializer.deserializeFormDef(formTextProto))

/** The control of the current step, read during composition so it follows every answer. */
internal fun FormRunnerViewModel.currentQuestion(): ControlState =
  (currentStep as FormWizardStep.QuestionStep).control

/** A [GeoLocationSource] that always reports [fix]. */
internal class FixedGeoLocationSource(fix: GeoLocationFix?) : GeoLocationSource {
  override val currentFix: StateFlow<GeoLocationFix?> = MutableStateFlow(fix)
}

/** A fix with a known position and accuracy near the Eiffel Tower. */
internal val PARIS_FIX =
  GeoLocationFix(latitude = 48.858370, longitude = 2.294481, accuracyMeters = 4.0)

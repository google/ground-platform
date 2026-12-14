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
package org.openforis.collectone.app.data.mapper.survey

import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.proto.survey.FormAvailability as FormAvailabilityProto
import org.openforis.collectone.proto.survey.SurveyState

/**
 * Maps a survey's lifecycle state and its forms' platform availability between domain models and
 * their `SurveyDef` / `FormLaunchConfig` encodings.
 */
internal object SurveyLifecycleMapper {
  fun surveyStateToProto(state: SurveyLifecycleState): SurveyState =
    when (state) {
      SurveyLifecycleState.DRAFT -> SurveyState.DRAFT
      SurveyLifecycleState.PUBLISHED -> SurveyState.PUBLISHED
      SurveyLifecycleState.CLOSED -> SurveyState.CLOSED
      SurveyLifecycleState.ARCHIVED -> SurveyState.ARCHIVED
    }

  fun surveyStateFromProto(proto: SurveyState): SurveyLifecycleState =
    when (proto) {
      SurveyState.DRAFT -> SurveyLifecycleState.DRAFT
      SurveyState.CLOSED -> SurveyLifecycleState.CLOSED
      SurveyState.ARCHIVED -> SurveyLifecycleState.ARCHIVED
      else -> SurveyLifecycleState.PUBLISHED
    }

  /** Encodes [availability]; `null` (unset) means available on all platforms. */
  fun formAvailabilityToProto(availability: FormAvailability): FormAvailabilityProto? =
    when (availability) {
      FormAvailability.BOTH -> null
      FormAvailability.MOBILE -> FormAvailabilityProto(web = false, mobile = true)
      FormAvailability.WEB -> FormAvailabilityProto(web = true, mobile = false)
      FormAvailability.NONE -> FormAvailabilityProto(web = false, mobile = false)
    }

  /**
   * Decodes `FormLaunchConfig.availability`: unset (how [formAvailabilityToProto] writes `BOTH`)
   * means both platforms, while a set message with neither flag means no platform.
   */
  fun formAvailabilityFromProto(proto: FormAvailabilityProto?): FormAvailability =
    when {
      proto == null -> FormAvailability.BOTH
      proto.web && proto.mobile -> FormAvailability.BOTH
      proto.mobile -> FormAvailability.MOBILE
      proto.web -> FormAvailability.WEB
      else -> FormAvailability.NONE
    }
}

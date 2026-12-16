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

import org.openforis.collectone.app.data.mapper.parseIsoToInstant
import org.openforis.collectone.app.data.mapper.toKotlinInstant
import org.openforis.collectone.app.domain.model.EffortComparison
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.SurveyOutcome
import org.openforis.collectone.app.domain.model.SurveyOutcomeKind
import org.openforis.collectone.app.domain.model.editor.isoUtc
import org.openforis.collectone.proto.survey.FormAvailability as FormAvailabilityProto
import org.openforis.collectone.proto.survey.SurveyOutcome as SurveyOutcomeProto
import org.openforis.collectone.proto.survey.SurveyState

/**
 * Maps a survey's lifecycle state, its forms' platform availability, and its post-survey outcome
 * between domain models and their `SurveyDef` / `FormLaunchConfig` encodings.
 */
internal object SurveyLifecycleMapper {
  fun surveyStateToProto(state: SurveyLifecycleState): SurveyState =
    when (state) {
      SurveyLifecycleState.DRAFT -> SurveyState.SURVEY_STATE_DRAFT
      SurveyLifecycleState.PUBLISHED -> SurveyState.SURVEY_STATE_PUBLISHED
      SurveyLifecycleState.CLOSED -> SurveyState.SURVEY_STATE_CLOSED
      SurveyLifecycleState.ARCHIVED -> SurveyState.SURVEY_STATE_ARCHIVED
    }

  fun surveyStateFromProto(proto: SurveyState): SurveyLifecycleState =
    when (proto) {
      SurveyState.SURVEY_STATE_DRAFT -> SurveyLifecycleState.DRAFT
      SurveyState.SURVEY_STATE_CLOSED -> SurveyLifecycleState.CLOSED
      SurveyState.SURVEY_STATE_ARCHIVED -> SurveyLifecycleState.ARCHIVED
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

  fun surveyOutcomeToProto(outcome: SurveyOutcome): SurveyOutcomeProto =
    SurveyOutcomeProto(
      outcomes =
        outcome.outcomes.map { kind ->
          when (kind) {
            SurveyOutcomeKind.SUBMITTED_EUDR_DDS ->
              SurveyOutcomeProto.Outcome.OUTCOME_SUBMITTED_EUDR_DDS
            SurveyOutcomeKind.REPORTED_FERM -> SurveyOutcomeProto.Outcome.OUTCOME_REPORTED_FERM
            SurveyOutcomeKind.LAND_TITLING -> SurveyOutcomeProto.Outcome.OUTCOME_LAND_TITLING
            SurveyOutcomeKind.SHARED_WITH_BUYERS ->
              SurveyOutcomeProto.Outcome.OUTCOME_SHARED_WITH_BUYERS
            SurveyOutcomeKind.TRAINED_OR_VALIDATED_MODEL ->
              SurveyOutcomeProto.Outcome.OUTCOME_TRAINED_OR_VALIDATED_MODEL
            SurveyOutcomeKind.PROTECTED_AREA_MANAGEMENT ->
              SurveyOutcomeProto.Outcome.OUTCOME_PROTECTED_AREA_MANAGEMENT
            SurveyOutcomeKind.NOT_YET -> SurveyOutcomeProto.Outcome.OUTCOME_NOT_YET
          }
        },
      effort_comparison =
        when (outcome.effortComparison) {
          EffortComparison.LESS -> SurveyOutcomeProto.EffortComparison.EFFORT_COMPARISON_LESS
          EffortComparison.SAME -> SurveyOutcomeProto.EffortComparison.EFFORT_COMPARISON_SAME
          EffortComparison.MORE -> SurveyOutcomeProto.EffortComparison.EFFORT_COMPARISON_MORE
          null -> SurveyOutcomeProto.EffortComparison.EFFORT_COMPARISON_UNSPECIFIED
        },
      answered_at = parseIsoToInstant(outcome.answeredAt),
      answered_by = outcome.answeredBy,
    )

  fun surveyOutcomeFromProto(proto: SurveyOutcomeProto): SurveyOutcome =
    SurveyOutcome(
      outcomes =
        proto.outcomes
          .mapNotNull { o ->
            when (o) {
              SurveyOutcomeProto.Outcome.OUTCOME_SUBMITTED_EUDR_DDS ->
                SurveyOutcomeKind.SUBMITTED_EUDR_DDS
              SurveyOutcomeProto.Outcome.OUTCOME_REPORTED_FERM -> SurveyOutcomeKind.REPORTED_FERM
              SurveyOutcomeProto.Outcome.OUTCOME_LAND_TITLING -> SurveyOutcomeKind.LAND_TITLING
              SurveyOutcomeProto.Outcome.OUTCOME_SHARED_WITH_BUYERS ->
                SurveyOutcomeKind.SHARED_WITH_BUYERS
              SurveyOutcomeProto.Outcome.OUTCOME_TRAINED_OR_VALIDATED_MODEL ->
                SurveyOutcomeKind.TRAINED_OR_VALIDATED_MODEL
              SurveyOutcomeProto.Outcome.OUTCOME_PROTECTED_AREA_MANAGEMENT ->
                SurveyOutcomeKind.PROTECTED_AREA_MANAGEMENT
              SurveyOutcomeProto.Outcome.OUTCOME_NOT_YET -> SurveyOutcomeKind.NOT_YET
              SurveyOutcomeProto.Outcome.OUTCOME_UNSPECIFIED -> null
            }
          }
          .toSet(),
      effortComparison =
        when (proto.effort_comparison) {
          SurveyOutcomeProto.EffortComparison.EFFORT_COMPARISON_LESS -> EffortComparison.LESS
          SurveyOutcomeProto.EffortComparison.EFFORT_COMPARISON_SAME -> EffortComparison.SAME
          SurveyOutcomeProto.EffortComparison.EFFORT_COMPARISON_MORE -> EffortComparison.MORE
          SurveyOutcomeProto.EffortComparison.EFFORT_COMPARISON_UNSPECIFIED -> null
        },
      answeredAt = proto.answered_at?.let { isoUtc(it.toKotlinInstant()) }.orEmpty(),
      answeredBy = proto.answered_by,
    )
}

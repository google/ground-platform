/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.data.sync.recording

import com.squareup.wire.ofEpochSecond
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.mapper.ProtoOrganizationMapper
import org.openforis.collectone.app.data.sync.OutboxRecorder
import org.openforis.collectone.app.data.sync.Rebaser
import org.openforis.collectone.app.data.sync.diff.MutationDiffs
import org.openforis.collectone.app.data.sync.diff.OrganizationMutationDiffs
import org.openforis.collectone.app.data.sync.diff.SurveyMutationDiffs
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.SubmissionMutation
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.library.LibraryMutation
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.survey.Organization as OrganizationProto
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation

// Turns what a RecordingTransaction changed (its snapshots from before the writes against the store
// now) into outbox mutations.

internal fun RecordingTransaction.recordOrganization(
  recorder: OutboxRecorder,
  id: String,
  before: OrganizationProto?,
) {
  val after = raw.organization(id)?.let { ProtoOrganizationMapper.organizationToProto(it) }
  val target = MutationTarget.Organization(id)
  val key = Rebaser.organizationKey(id)
  val base = raw.organizationBase(id)?.version ?: 0L
  fun record(m: OrganizationMutation) =
    recorder.record(raw, target, key, MutationPayload.Organization(m), baseRevision = base)
  when {
    before == null && after == null -> Unit
    before == null -> record(OrganizationMutation(upsert = after))
    after == null -> record(OrganizationMutation(upsert = OrganizationProto(is_deleted = true)))
    else -> {
      val diff = OrganizationMutationDiffs.organization(before, after)
      if (diff.requiresUpsert) {
        record(OrganizationMutation(upsert = after))
      } else {
        diff.mutations.forEach(::record)
      }
    }
  }
}

internal fun RecordingTransaction.recordLibrary(
  recorder: OutboxRecorder,
  id: String,
  before: OrganizationLibraryRecord?,
) {
  val after = raw.library(id)?.let { ProtoOrganizationMapper.libraryToProto(it) } ?: return
  val target = MutationTarget.Library(id)
  val key = Rebaser.libraryKey(id)
  val base = raw.libraryBase(id)?.version ?: 0L
  if (before == null) {
    recorder.record(
      raw,
      target,
      key,
      MutationPayload.Library(LibraryMutation(upsert = after)),
      baseRevision = base,
    )
    return
  }
  OrganizationMutationDiffs.library(before, after).forEach {
    recorder.record(raw, target, key, MutationPayload.Library(it), baseRevision = base)
  }
}

internal fun RecordingTransaction.recordSurvey(
  recorder: OutboxRecorder,
  surveyId: String,
  before: SurveySnapshot?,
) {
  val after = surveySnapshot(surveyId)
  val saved = MutationTarget.Survey(surveyId, workingCopy = false)
  val key = Rebaser.surveyKey(surveyId)
  fun record(m: SurveyMutation, target: MutationTarget = saved) =
    recorder.record(raw, target, key, MutationPayload.Survey(m))
  when {
    before == null && after == null -> Unit
    after == null -> record(SurveyMutation(upsert = SurveyDef(trash_time = ofEpochSecond(1L, 0L))))
    before == null -> {
      record(SurveyMutation(upsert = MutationDiffs.upsertOf(after.def)))
      record(SurveyMutation(acl_upsert = after.acl))
    }
    else -> {
      val effectiveAfter =
        after.def.withLayerVisibilityFrom(before.def).let {
          if (surveyId in draftsWritten) {
            it
          } else {
            it.copy(
              entity_count = before.def.entity_count,
              entity_datasets = before.def.entity_datasets,
            )
          }
        }
      SurveyMutationDiffs.survey(before.def, effectiveAfter).forEach(::record)
      SurveyMutationDiffs.acl(before.acl, after.acl).forEach(::record)
    }
  }
}

/**
 * [this] with each existing map layer's `visible_by_default` taken from [other]: showing and hiding
 * layers on the map is a local view preference, not a survey edit.
 */
private fun SurveyDef.withLayerVisibilityFrom(other: SurveyDef): SurveyDef {
  val mapConfig = map_config ?: return this
  val visibility = other.map_config?.layers.orEmpty().associate { it.id to it.visible_by_default }
  return copy(
    map_config =
      mapConfig.copy(
        layers =
          mapConfig.layers.map { layer ->
            visibility[layer.id]?.let { layer.copy(visible_by_default = it) } ?: layer
          }
      )
  )
}

internal fun RecordingTransaction.recordData(
  recorder: OutboxRecorder,
  surveyId: String,
  before: DataSnapshot,
) {
  val after = dataSnapshot(surveyId)
  val target = MutationTarget.Data(surveyId)
  fun record(key: String, m: DataMutation, baseRevision: Long) =
    recorder.record(raw, target, key, MutationPayload.Data(m), baseRevision = baseRevision)

  recordEntityDiffs(surveyId, before.entities, after.entities, ::record)
  recordSubmissionDiffs(surveyId, before.submissions, after.submissions, ::record)
}

private fun RecordingTransaction.recordEntityDiffs(
  surveyId: String,
  before: Map<String, EntityRecord>,
  after: Map<String, EntityRecord>,
  record: (key: String, m: DataMutation, baseRevision: Long) -> Unit,
) {
  for (id in (before.keys + after.keys).distinct()) {
    val old = before[id]
    val new = after[id]
    val key = Rebaser.entityKey(id)
    val base = raw.entityBase(surveyId, id)?.revision ?: 0L
    fun upsert(recordValue: EntityRecord) =
      record(
        key,
        DataMutation(
          entity_mutation =
            EntityMutation(
              entity_id = id,
              dataset_id = recordValue.dataset_id,
              upsert = recordValue,
            )
        ),
        base,
      )
    when {
      old == null && new == null -> Unit
      new == null ->
        record(
          key,
          DataMutation(
            entity_mutation =
              EntityMutation(entity_id = id, upsert = EntityRecord(is_deleted = true))
          ),
          base,
        )
      old == null -> upsert(new)
      else -> {
        val diff = MutationDiffs.entity(old, new)
        when {
          diff.requiresUpsert -> upsert(new)
          !diff.diff.isEmpty ->
            record(
              key,
              DataMutation(
                entity_mutation =
                  EntityMutation(
                    entity_id = id,
                    dataset_id = new.dataset_id,
                    delete = diff.diff.delete,
                    upsert = diff.diff.upsert,
                  )
              ),
              base,
            )
        }
      }
    }
  }
}

private fun RecordingTransaction.recordSubmissionDiffs(
  surveyId: String,
  before: Map<String, SubmissionRecord>,
  after: Map<String, SubmissionRecord>,
  record: (key: String, m: DataMutation, baseRevision: Long) -> Unit,
) {
  for (id in (before.keys + after.keys).distinct()) {
    val old = before[id]
    val new = after[id]
    val key = Rebaser.submissionKey(id)
    val base = raw.submissionBase(surveyId, id)?.revision ?: 0L
    fun upsert(recordValue: SubmissionRecord) =
      record(
        key,
        DataMutation(
          submission_mutation =
            SubmissionMutation(
              submission_id = id,
              form_id = recordValue.form_id,
              upsert = MutationDiffs.upsertOf(recordValue),
            )
        ),
        base,
      )
    when {
      old == null && new == null -> Unit
      new == null ->
        record(
          key,
          DataMutation(
            submission_mutation =
              SubmissionMutation(submission_id = id, upsert = SubmissionRecord(is_deleted = true))
          ),
          base,
        )
      old == null -> upsert(new)
      else -> {
        val diff = MutationDiffs.submission(old, new)
        when {
          diff.requiresUpsert -> upsert(new)
          !diff.diff.isEmpty ->
            record(
              key,
              DataMutation(
                submission_mutation =
                  SubmissionMutation(
                    submission_id = id,
                    form_id = new.form_id,
                    delete = diff.diff.delete,
                    upsert = diff.diff.upsert,
                  )
              ),
              base,
            )
        }
      }
    }
  }
}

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
package org.openforis.collectone.server.service

import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.SubmissionMutation

// Who may change a record: the checks a data mutation makes against the caller's role and the
// record's creator.

/** Fails with `PERMISSION_DENIED` unless the caller may change [mutation]'s target record. */
internal fun DataMutationApplier.checkMayChange(mutation: DataMutation) {
  val em = mutation.entity_mutation
  val sm = mutation.submission_mutation
  val existingCreator =
    when {
      em != null -> existingEntityCreator(em)
      sm != null -> existingSubmissionCreator(sm)
      else -> null
    }
  if (ownRecordsOnly && existingCreator != null && existingCreator != access.userId) {
    throw Access.denied("records other collectors created in survey $surveyId")
  }
}

/**
 * Below organizer, collectors change only field-created entities (or patch properties on predefined
 * entities when submitting a form), and delete only their own.
 */
internal fun DataMutationApplier.existingEntityCreator(em: EntityMutation): String? {
  val stored = storedEntity(targetIdOf(em)) ?: return null
  if (!isOrganizer) {
    if (!stored.is_field_created) {
      if (!isPropertiesOnlyPatch(em)) {
        throw Access.denied("predefined entities in survey $surveyId")
      }
      return null
    }
    val isDelete = em.upsert?.is_deleted == true
    val entCreator = stored.audit_info?.created_by.orEmpty()
    if (isDelete && entCreator.isNotBlank() && entCreator != access.userId) {
      throw Access.denied("entities created by another collector in survey $surveyId")
    }
  }
  return stored.audit_info?.created_by.orEmpty()
}

/**
 * True when [em] only sets or clears `properties` (such as workflow `status`, `marker-symbol`,
 * `marker-color`, and `save_to` attributes updated when a collector submits a form on a predefined
 * entity), without replacing, deleting, relabeling, or moving the entity.
 */
internal fun DataMutationApplier.isPropertiesOnlyPatch(em: EntityMutation): Boolean {
  val up = em.upsert
  val del = em.delete
  if (up == null && del == null) return false
  val emptyUp = EntityRecord(properties = up?.properties.orEmpty())
  val emptyDel = EntityRecord(properties = del?.properties.orEmpty())
  return (up == null || up == emptyUp) && (del == null || del == emptyDel)
}

/** Below organizer, collectors change only their own submissions. */
internal fun DataMutationApplier.existingSubmissionCreator(sm: SubmissionMutation): String? {
  val stored = storedSubmission(targetIdOf(sm)) ?: return null
  if (!isOrganizer) {
    val subCreator = stored.audit_info?.created_by.orEmpty()
    if (subCreator.isNotBlank() && subCreator != access.userId) {
      throw Access.denied("submissions created by another collector in survey $surveyId")
    }
  }
  return stored.audit_info?.created_by.orEmpty()
}

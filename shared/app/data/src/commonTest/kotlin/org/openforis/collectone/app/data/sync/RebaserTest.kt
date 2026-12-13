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
package org.openforis.collectone.app.data.sync

import com.squareup.wire.ofEpochSecond
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.openforis.collectone.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.app.data.datasource.local.store.MutationPayload
import org.openforis.collectone.app.data.datasource.local.store.MutationTarget
import org.openforis.collectone.app.data.datasource.local.store.OutboxState
import org.openforis.collectone.app.data.datasource.local.store.SurveyBase
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.domain.error.DomainError
import org.openforis.collectone.app.domain.model.SyncStatus
import org.openforis.collectone.app.testing.FakeClock
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.SubmissionMutation
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.library.ConceptDef
import org.openforis.collectone.proto.library.LibraryBundle
import org.openforis.collectone.proto.library.LibraryMutation
import org.openforis.collectone.proto.library.OrganizationLibraryRecord
import org.openforis.collectone.proto.survey.Organization as OrganizationProto
import org.openforis.collectone.proto.survey.OrganizationMutation
import org.openforis.collectone.proto.survey.SurveyDef
import org.openforis.collectone.proto.survey.SurveyMutation

/**
 * Rebase on remote changes (`docs/technical/sync-engine.md`): remote copies replace the base, and
 * pending mutations are re-applied on top of them.
 */
class RebaserTest {
  private val store = InMemoryLocalStore()
  private val recorder =
    OutboxRecorder(clock = FakeClock(kotlin.time.Instant.fromEpochSeconds(1_800_000_000L)))
  private val data = MutationTarget.Data(SURVEY)

  private fun entity(label: String, seconds: Long, vararg props: Pair<String, String>) =
    EntityRecord(
      entity_id = ENTITY,
      survey_id = SURVEY,
      label = label,
      revision = seconds,
      properties = props.associate { (k, v) -> k to TypedValue(string_value = v) },
      commit_timestamp = ofEpochSecond(seconds, 0L),
    )

  private fun recordLabel(label: String) = runNow {
    store.transaction {
      recorder.record(
        this,
        data,
        Rebaser.entityKey(ENTITY),
        MutationPayload.Data(
          DataMutation(
            entity_mutation =
              EntityMutation(entity_id = ENTITY, upsert = EntityRecord(label = label))
          )
        ),
      )
    }
  }

  private fun accept(record: EntityRecord) = runNow {
    store.transaction { Rebaser(this).acceptData(SURVEY, listOf(record), emptyList()) }
  }

  private fun view() = runNow { store.transaction { entity(SURVEY, ENTITY) } }

  @Test
  fun remoteChangeBeforeSend_updatesBase_thenReappliesPendingMutation() {
    accept(entity("Server", 1_000))
    recordLabel("Mine")

    accept(entity("Theirs", 1_001, "crop" to "coffee"))

    val local = view()!!
    assertEquals("Mine", local.label)
    assertEquals(mapOf("crop" to "coffee"), local.properties)
    assertEquals(SyncStatus.UPLOADING, local.syncStatus)
    assertEquals("Theirs", runNow { store.transaction { entityBase(SURVEY, ENTITY) } }!!.label)
  }

  @Test
  fun pendingPatchThatMatchesTheNewBase_isDropped() {
    accept(entity("Server", 1_000))
    recordLabel("Agreed")

    accept(entity("Agreed", 1_001))

    assertEquals(emptyList(), runNow { store.transaction { outbox() } })
    assertEquals(SyncStatus.SYNCED, view()!!.syncStatus)
  }

  @Test
  fun olderRemoteCopy_doesNotReplaceANewerBase() {
    accept(entity("New", 2_000))

    accept(entity("Old", 1_000))

    assertEquals("New", view()!!.label)
  }

  @Test
  fun higherRevision_wins_andLowerOrEqualIsIgnored_whateverTheCommitTimestamp() {
    accept(entity("V5", 1_000).copy(revision = 5))

    // A later commit timestamp doesn't make a copy newer; only the revision does.
    accept(entity("Equal", 9_000).copy(revision = 5))
    assertEquals("V5", view()!!.label)
    accept(entity("Lower", 9_001).copy(revision = 4))
    assertEquals("V5", view()!!.label)

    // A higher revision wins even with an earlier commit timestamp.
    accept(entity("V6", 500).copy(revision = 6))
    assertEquals("V6", view()!!.label)
  }

  @Test
  fun organizationAndLibrary_compareVersionsNotTimestamps() {
    val org =
      OrganizationProto(
        organization_id = "o1",
        name = "V2",
        version = 2L,
        commit_timestamp = ofEpochSecond(1_000L, 0L),
      )
    runNow {
      store.transaction {
        val rebaser = Rebaser(this)
        rebaser.acceptOrganization(org)
        rebaser.acceptOrganization(
          org.copy(name = "Stale", version = 2L, commit_timestamp = ofEpochSecond(9_000L, 0L))
        )
        rebaser.acceptOrganization(
          org.copy(name = "Older", version = 1L, commit_timestamp = ofEpochSecond(9_001L, 0L))
        )
      }
    }
    assertEquals("V2", runNow { store.transaction { organization("o1") } }!!.name)
    runNow {
      store.transaction {
        Rebaser(this)
          .acceptOrganization(
            org.copy(name = "V3", version = 3L, commit_timestamp = ofEpochSecond(1L, 0L))
          )
      }
    }
    assertEquals("V3", runNow { store.transaction { organization("o1") } }!!.name)

    val library =
      OrganizationLibraryRecord(
        organization_id = "o1",
        version = 4L,
        commit_timestamp = ofEpochSecond(1_000L, 0L),
      )
    runNow {
      store.transaction {
        val rebaser = Rebaser(this)
        rebaser.acceptLibrary(library)
        rebaser.acceptLibrary(
          library.copy(
            is_deleted = true,
            version = 4L,
            commit_timestamp = ofEpochSecond(9_000L, 0L),
          )
        )
      }
    }
    assertEquals(false, runNow { store.transaction { libraryBase("o1") } }!!.is_deleted)
  }

  @Test
  fun survey_comparesTheSharedRecordVersion() {
    fun base(title: String, recordVersion: Long, seconds: Long) =
      SurveyBase(
        saved =
          SurveyDef(
            survey_id = SURVEY,
            title = title,
            record_version = recordVersion,
            commit_timestamp = ofEpochSecond(seconds, 0L),
          )
      )
    runNow { store.transaction { Rebaser(this).acceptSurvey(SURVEY, base("V3", 3, 1_000)) } }
    runNow { store.transaction { Rebaser(this).acceptSurvey(SURVEY, base("Equal", 3, 9_000)) } }
    runNow { store.transaction { Rebaser(this).acceptSurvey(SURVEY, base("Lower", 2, 9_001)) } }
    assertEquals("V3", runNow { store.transaction { surveyBase(SURVEY) } }!!.saved!!.title)

    // A working-copy edit bumps the shared version, so a base whose newest part is the working copy
    // wins over the older saved revision.
    val withWorkingCopy =
      base("V3", 3, 1_000)
        .copy(workingCopy = SurveyDef(survey_id = SURVEY, title = "Draft", record_version = 4))
    runNow { store.transaction { Rebaser(this).acceptSurvey(SURVEY, withWorkingCopy) } }
    assertEquals("Draft", runNow { store.transaction { surveyBase(SURVEY) } }!!.workingCopy!!.title)
  }

  @Test
  fun libraryTombstone_removesTheLocalLibrary() {
    val library = OrganizationLibraryRecord(organization_id = "o1", version = 1L)
    runNow { store.transaction { Rebaser(this).acceptLibrary(library) } }
    assertEquals(true, runNow { store.transaction { library("o1") } } != null)

    runNow {
      store.transaction {
        Rebaser(this).acceptLibrary(library.copy(is_deleted = true, version = 2L))
      }
    }

    assertNull(runNow { store.transaction { library("o1") } })
  }

  @Test
  fun forgetLibrary_removesTheLocalLibrary() {
    runNow {
      store.transaction {
        Rebaser(this).acceptLibrary(OrganizationLibraryRecord(organization_id = "o1", version = 1L))
        Rebaser(this).forgetLibrary("o1")
      }
    }
    assertNull(runNow { store.transaction { library("o1") } })
    assertNull(runNow { store.transaction { libraryBase("o1") } })
  }

  @Test
  fun remoteDelete_rejectsPendingMutations_andRemovesTheRecord() {
    accept(entity("Server", 1_000))
    recordLabel("Mine")

    accept(entity("Server", 1_001).copy(is_deleted = true))

    assertNull(view())
    val pending = runNow { store.transaction { outbox() } }.single()
    assertEquals(OutboxState.REJECTED, pending.state)
    assertEquals(DomainError.NotFound, pending.lastError)
    assertEquals(Rebaser.DELETED_ELSEWHERE, pending.lastErrorDetail)
  }

  @Test
  fun organization_rebasesPendingRename_onRemoteChange() {
    val base =
      OrganizationProto(
        organization_id = "o1",
        name = "Old",
        description = "D1",
        version = 1L,
        commit_timestamp = ofEpochSecond(1_000L, 0L),
      )
    runNow { store.transaction { Rebaser(this).acceptOrganization(base) } }
    runNow {
      store.transaction {
        recorder.record(
          this,
          MutationTarget.Organization("o1"),
          Rebaser.organizationKey("o1"),
          MutationPayload.Organization(
            OrganizationMutation(upsert = OrganizationProto(name = "Renamed"))
          ),
        )
        Rebaser(this).rebaseOrganization("o1")
      }
    }

    runNow {
      store.transaction {
        Rebaser(this)
          .acceptOrganization(
            base.copy(
              description = "D2",
              version = 2L,
              commit_timestamp = ofEpochSecond(1_001L, 0L),
            )
          )
      }
    }

    val org = runNow { store.transaction { organization("o1") } }!!
    assertEquals("Renamed", org.name)
    assertEquals("D2", org.description)
  }

  @Test
  fun surveyFold_appliesWorkingCopyPatches_andSavePromotesThem() {
    val saved = SurveyDef(survey_id = SURVEY, title = "Saved", saved_revision_number = 1)
    var seq = 0L
    fun pending(workingCopy: Boolean, mutation: SurveyMutation) =
      org.openforis.collectone.app.data.datasource.local.store.PendingMutation(
        mutationId = "m${++seq}",
        clientSeq = seq,
        target = MutationTarget.Survey(SURVEY, workingCopy),
        recordKey = Rebaser.surveyKey(SURVEY),
        payload = MutationPayload.Survey(mutation),
      )
    val edit = pending(true, SurveyMutation(upsert = SurveyDef(title = "Draft")))

    val editing = RecordFolds.survey(SurveyBase(saved = saved), SURVEY, listOf(edit)).value!!
    assertEquals("Saved", editing.saved?.title)
    assertEquals("Draft", editing.workingCopy?.title)

    val published =
      RecordFolds.survey(
          SurveyBase(saved = saved),
          SURVEY,
          listOf(edit, pending(false, SurveyMutation(save_working_copy = true))),
        )
        .value!!
    assertEquals("Draft", published.saved?.title)
    assertEquals(2L, published.saved?.saved_revision_number)
    assertNull(published.workingCopy)
  }

  @Test
  fun surveyFold_ofANewSurvey_startsAtSavedRevisionOne_likeTheServer() {
    val create =
      org.openforis.collectone.app.data.datasource.local.store.PendingMutation(
        mutationId = "m1",
        clientSeq = 1L,
        target = MutationTarget.Survey(SURVEY, workingCopy = false),
        recordKey = Rebaser.surveyKey(SURVEY),
        payload = MutationPayload.Survey(SurveyMutation(upsert = SurveyDef(survey_id = SURVEY))),
      )

    val created = RecordFolds.survey(base = null, SURVEY, listOf(create)).value!!

    assertEquals(1L, created.saved?.saved_revision_number)
  }

  private fun recordData(key: String, mutation: DataMutation, baseRevision: Long) = runNow {
    store.transaction {
      recorder.record(this, data, key, MutationPayload.Data(mutation), baseRevision = baseRevision)
    }
  }

  @Test
  fun acceptData_refreshesBaseRevisionOnWholeRecordUpsert_butPreservesCreatesAndSparsePatches() {
    accept(entity("V1", 1_000).copy(revision = 1L))
    recordData(
      Rebaser.entityKey(ENTITY),
      DataMutation(
        entity_mutation =
          EntityMutation(
            entity_id = ENTITY,
            dataset_id = "d2",
            upsert = EntityRecord(entity_id = ENTITY, dataset_id = "d2", label = "Moved"),
          )
      ),
      baseRevision = 1L,
    )
    recordData(
      Rebaser.entityKey("e-new"),
      DataMutation(
        entity_mutation =
          EntityMutation(
            entity_id = "e-new",
            upsert = EntityRecord(entity_id = "e-new", label = "Offline"),
          )
      ),
      baseRevision = 0L,
    )
    recordData(
      Rebaser.submissionKey("sub-1"),
      DataMutation(
        submission_mutation =
          SubmissionMutation(submission_id = "sub-1", upsert = SubmissionRecord(entity_label = "E"))
      ),
      baseRevision = 2L,
    )
    recordData(
      Rebaser.submissionKey("sub-2"),
      DataMutation(
        submission_mutation =
          SubmissionMutation(
            submission_id = "sub-2",
            form_id = "f2",
            upsert = SubmissionRecord(submission_id = "sub-2", form_id = "f2"),
          )
      ),
      baseRevision = 2L,
    )

    runNow {
      store.transaction {
        Rebaser(this)
          .acceptData(
            SURVEY,
            entities =
              listOf(
                entity("V5", 2_000).copy(revision = 5L),
                EntityRecord(entity_id = "e-new", survey_id = SURVEY, revision = 3L),
              ),
            submissions =
              listOf(
                SubmissionRecord(submission_id = "sub-1", survey_id = SURVEY, revision = 7L),
                SubmissionRecord(submission_id = "sub-2", survey_id = SURVEY, revision = 9L),
              ),
          )
      }
    }

    val byKey = runNow { store.transaction { outbox() } }.associateBy { it.recordKey }
    assertEquals(5L, byKey.getValue(Rebaser.entityKey(ENTITY)).baseRevision)
    assertEquals(0L, byKey.getValue(Rebaser.entityKey("e-new")).baseRevision)
    assertEquals(2L, byKey.getValue(Rebaser.submissionKey("sub-1")).baseRevision)
    assertEquals(9L, byKey.getValue(Rebaser.submissionKey("sub-2")).baseRevision)
  }

  @Test
  fun acceptOrganizationAndLibrary_refreshBaseRevisionOnWholeRecordUpserts() {
    runNow {
      store.transaction {
        recorder.record(
          this,
          MutationTarget.Organization("o1"),
          Rebaser.organizationKey("o1"),
          MutationPayload.Organization(
            OrganizationMutation(upsert = OrganizationProto(organization_id = "o1", name = "New"))
          ),
          baseRevision = 1L,
        )
        recorder.record(
          this,
          MutationTarget.Library("o1"),
          Rebaser.libraryKey("o1"),
          MutationPayload.Library(
            LibraryMutation(
              upsert =
                OrganizationLibraryRecord(
                  organization_id = "o1",
                  bundle = LibraryBundle(concepts = listOf(ConceptDef(id = "c-local"))),
                )
            )
          ),
          baseRevision = 2L,
        )
        Rebaser(this).acceptOrganization(OrganizationProto(organization_id = "o1", version = 4L))
        Rebaser(this).acceptLibrary(OrganizationLibraryRecord(organization_id = "o1", version = 6L))
      }
    }

    val byKey = runNow { store.transaction { outbox() } }.associateBy { it.recordKey }
    assertEquals(4L, byKey.getValue(Rebaser.organizationKey("o1")).baseRevision)
    assertEquals(6L, byKey.getValue(Rebaser.libraryKey("o1")).baseRevision)
  }

  private companion object {
    const val SURVEY = "s1"
    const val ENTITY = "e1"
  }
}

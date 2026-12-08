/**
 * Copyright 2019 The Ground Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the 'License');
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an 'AS IS' BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import { Injectable, Injector, runInInjectionContext } from '@angular/core';
import { Auth } from '@angular/fire/auth';
import {
  CollectionReference,
  DocumentData,
  FieldPath,
  Firestore,
  QueryDocumentSnapshot,
  Transaction,
  collection,
  collectionData,
  deleteDoc,
  doc,
  docData,
  getDoc,
  getDocs,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
} from '@angular/fire/firestore';
import { registry, toDocumentData } from '@ground/lib';
import { GroundProtos } from '@ground/proto';
import { getDownloadURL, getStorage, ref } from 'firebase/storage';
import { List, Map, OrderedMap } from 'immutable';
import { Observable, combineLatest, from } from 'rxjs';
import { map } from 'rxjs/operators';

import { FirebaseDataConverter } from 'app/converters/firebase-data-converter';
import { loiDocToModel } from 'app/converters/loi-data-converter';
import {
  jobToDocument,
  surveyToDocument,
} from 'app/converters/proto-model-converter';
import { submissionDocToModel } from 'app/converters/submission-data-converter';
import {
  jobDocToModel,
  jobDocsToModel,
  surveyDocToModel,
} from 'app/converters/survey-data-converter';
import { Job } from 'app/models/job.model';
import { LocationOfInterest } from 'app/models/loi.model';
import { Role } from 'app/models/role.model';
import { Submission } from 'app/models/submission/submission.model';
import {
  Survey,
  SurveyGeneralAccess,
  SurveyState,
} from 'app/models/survey.model';
import { Task } from 'app/models/task/task.model';
import { User } from 'app/models/user.model';

import Pb = GroundProtos.ground.v1beta1;

const l = registry.getFieldIds(Pb.LocationOfInterest);
const s = registry.getFieldIds(Pb.Survey);
const sb = registry.getFieldIds(Pb.Submission);

const Source = Pb.LocationOfInterest.Source;
const AclRole = Pb.Role;
const GeneralAccess = Pb.Survey.GeneralAccess;

const SURVEYS_COLLECTION_NAME = 'surveys';
const JOBS_COLLECTION_NAME = 'jobs';

// eslint-disable-next-line @typescript-eslint/no-explicit-any
export type JsonBlob = { [field: string]: any };

// TODO: Make DataStoreService and interface and turn this into concrete
// implementation (e.g., CloudFirestoreService).
@Injectable({
  providedIn: 'root',
})
export class DataStoreService {
  constructor(
    private db: Firestore,
    private injector: Injector
  ) {}

  /**
   * Returns an Observable that loads and emits the survey with the specified
   * uuid.
   *
   * @param id the id of the requested survey.
   */
  loadSurvey$(id: string): Observable<Survey> {
    return runInInjectionContext(this.injector, () =>
      combineLatest([
        docData(doc(this.db, SURVEYS_COLLECTION_NAME, id)),
        this.loadJobs$(id),
      ]).pipe(
        map(surveyAndJobs => {
          const [s, jobs] = surveyAndJobs;

          const survey = surveyDocToModel(id, s as DocumentData, jobs);

          if (survey instanceof Error) throw survey;

          return survey;
        })
      )
    );
  }

  /**
   * Returns an Observable that loads and emits all the jobs
   * based on provided parameters.
   *
   * @param id the id of the requested survey.
   */
  loadJobs$(id: string): Observable<List<Job>> {
    return runInInjectionContext(this.injector, () =>
      collectionData(
        collection(this.db, `${SURVEYS_COLLECTION_NAME}/${id}/jobs`)
      ).pipe(map(data => jobDocsToModel(data as DocumentData[])))
    );
  }

  /**
   * Returns the raw survey object from the db. Used for debugging only.
   */
  async loadRawSurvey(id: string) {
    const d = await runInInjectionContext(this.injector, () =>
      getDoc(doc(this.db, SURVEYS_COLLECTION_NAME, id))
    );
    return d.data();
  }

  /**
   * Updates the raw survey object in the db. Used for debugging only.
   */
  async saveRawSurvey(id: string, data: JsonBlob) {
    await runInInjectionContext(this.injector, () =>
      setDoc(doc(this.db, SURVEYS_COLLECTION_NAME, id), data)
    );
  }

  /**
   * Returns an Observable that loads and emits the list of surveys accessible
   * to the specified user.
   */
  loadAccessibleSurveys$(userEmail: string): Observable<List<Survey>> {
    return runInInjectionContext(this.injector, () => {
      const surveysRef = collection(this.db, SURVEYS_COLLECTION_NAME);
      const accessibleRestrictedSurveys$ = collectionData(
        query(
          surveysRef,
          where(new FieldPath(s.acl, userEmail), 'in', [
            AclRole.VIEWER,
            AclRole.DATA_COLLECTOR,
            AclRole.SURVEY_ORGANIZER,
          ])
        ),
        { idField: 'id' }
      ).pipe(
        map(surveys =>
          surveys
            .map(s => surveyDocToModel(s['id'], s as DocumentData))
            .filter(DataStoreService.filterAndLogError<Survey>)
            .map(survey => survey as Survey)
        ),
        map(surveys =>
          surveys.filter(
            survey => survey.generalAccess === SurveyGeneralAccess.RESTRICTED
          )
        )
      );

      const accessibleUnlistedSurveys$ = collectionData(
        query(
          surveysRef,
          where(s.generalAccess, '==', GeneralAccess.UNLISTED),
          where(new FieldPath(s.acl, userEmail), 'in', [
            AclRole.VIEWER,
            AclRole.DATA_COLLECTOR,
            AclRole.SURVEY_ORGANIZER,
          ])
        ),
        { idField: 'id' }
      ).pipe(
        map(surveys =>
          surveys
            .map(s => surveyDocToModel(s['id'], s as DocumentData))
            .filter(DataStoreService.filterAndLogError<Survey>)
            .map(survey => survey as Survey)
        )
      );

      const publicSurveys$ = collectionData(
        query(surveysRef, where(s.generalAccess, '==', GeneralAccess.PUBLIC)),
        { idField: 'id' }
      ).pipe(
        map(surveys =>
          surveys
            .map(s => surveyDocToModel(s['id'], s as DocumentData))
            .filter(DataStoreService.filterAndLogError<Survey>)
            .map(survey => survey as Survey)
        )
      );

      return combineLatest([
        accessibleRestrictedSurveys$,
        accessibleUnlistedSurveys$,
        publicSurveys$,
      ]).pipe(
        map(([restricted, unlisted, publicSurveys]) =>
          List([...restricted, ...unlisted, ...publicSurveys])
        )
      );
    });
  }

  /**
   * Updates the survey with new title, description and jobs, and handles deletion of associated
   * LOIs and submissions for the jobs to be deleted. Note that LOI/submission deletion is
   * asynchronous and might leave unreferenced data temporarily. A scheduled job should delete
   * these unreferenced lois and submissions(TODO(#1532)).
   *
   * @param survey The updated Survey object containing the modified survey data.
   * @param jobIdsToDelete List of job ids to delete. This is used to delete all the lois and
   *  submissions that are related to the jobs to be deleted.
   */
  async updateSurvey(
    survey: Survey,
    jobIdsToDelete?: List<string>
  ): Promise<void> {
    const { id: surveyId, jobs } = survey;

    await runInInjectionContext(this.injector, () =>
      runTransaction(this.db, async transaction => {
        const promises: Promise<void>[] = [];

        if (jobIdsToDelete) {
          for (const jobId of jobIdsToDelete) {
            promises.push(
              this._deleteJobAndRelatedData(transaction, surveyId, jobId)
            );
          }
        }

        const jobsToUpdate = jobs.filter(
          ({ id }) => !jobIdsToDelete?.includes(id)
        );
        for (const job of jobsToUpdate.values()) {
          promises.push(
            this._addOrUpdateJobInTransaction(transaction, surveyId, job)
          );
        }

        await Promise.all(promises);

        const surveyRef = runInInjectionContext(this.injector, () =>
          doc(this.db, SURVEYS_COLLECTION_NAME, surveyId)
        );
        transaction.update(
          surveyRef,
          surveyToDocument(surveyId, survey, {
            lastModified: this.newAuditInfo(),
          })
        );
      })
    );
  }

  /**
   * Updates the survey with new name.
   *
   * @param surveyId The ID of the survey to update.
   * @param name The new name of the survey.
   */
  updateSurveyTitle(surveyId: string, name: string): Promise<void> {
    return this.updateSurveyFields(surveyId, { [s.name]: name });
  }

  /**
   * Updates the survey with new name and new description.
   *
   * @param surveyId The ID of the survey to update.
   * @param name The new name of the survey.
   * @param description The new description of the survey.
   */
  updateSurveyTitleAndDescription(
    surveyId: string,
    name: string,
    description: string
  ): Promise<void> {
    return this.updateSurveyFields(surveyId, {
      [s.name]: name,
      [s.description]: description,
    });
  }

  /**
   * Writes only the given survey fields and the modification time, leaving
   * the rest of the survey (state, access, data visibility) as it is.
   */
  private updateSurveyFields(
    surveyId: string,
    fields: DocumentData
  ): Promise<void> {
    const lastModified = toDocumentData(this.newAuditInfo());
    return runInInjectionContext(this.injector, () =>
      updateDoc(doc(this.db, SURVEYS_COLLECTION_NAME, surveyId), {
        ...fields,
        [s.lastModified]: lastModified,
      })
    );
  }

  addOrUpdateJob(surveyId: string, job: Job): Promise<void> {
    return runInInjectionContext(this.injector, () =>
      setDoc(
        doc(this.db, `${SURVEYS_COLLECTION_NAME}/${surveyId}/jobs`, job.id),
        jobToDocument(job)
      )
    );
  }

  /**
   * @private
   * Adds or updates a specific job within a Firestore transaction.
   *
   * @param transaction The Firestore transaction to perform the operation within.
   * @param surveyId The ID of the survey the job belongs to.
   * @param job The Job object to add or update.
   */
  private async _addOrUpdateJobInTransaction(
    transaction: Transaction,
    surveyId: string,
    job: Job
  ): Promise<void> {
    const jobRef = runInInjectionContext(this.injector, () =>
      doc(this.db, `${SURVEYS_COLLECTION_NAME}/${surveyId}/jobs`, job.id)
    );
    transaction.set(jobRef, jobToDocument(job));
  }

  /**
   * @private
   * Deletes a specific job and all its associated Locations of Interest (LOIs)
   * and submissions within a Firestore transaction.
   *
   * @param transaction The Firestore transaction to perform the deletions within.
   * @param surveyId The ID of the survey the job belongs to.
   * @param jobId The ID of the job to delete.
   */
  private async _deleteJobAndRelatedData(
    transaction: Transaction,
    surveyId: string,
    jobId: string
  ): Promise<void> {
    const loisQuery = runInInjectionContext(this.injector, () =>
      query(
        collection(this.db, `${SURVEYS_COLLECTION_NAME}/${surveyId}/lois`),
        where(l.jobId, '==', jobId)
      )
    );
    const loisSnapshot = await runInInjectionContext(this.injector, () =>
      getDocs(loisQuery)
    );
    loisSnapshot.forEach(doc => {
      transaction.delete(doc.ref);
    });

    const submissionsQuery = runInInjectionContext(this.injector, () =>
      query(
        collection(
          this.db,
          `${SURVEYS_COLLECTION_NAME}/${surveyId}/submissions`
        ),
        where(sb.jobId, '==', jobId)
      )
    );
    const submissionsSnapshot = await runInInjectionContext(this.injector, () =>
      getDocs(submissionsQuery)
    );
    submissionsSnapshot.forEach(doc => {
      transaction.delete(doc.ref);
    });

    const jobRef = runInInjectionContext(this.injector, () =>
      doc(this.db, `${SURVEYS_COLLECTION_NAME}/${surveyId}/jobs`, jobId)
    );
    transaction.delete(jobRef);
  }

  async deleteSurvey(survey: Survey): Promise<void> {
    const { id: surveyId, jobs } = survey;

    await runInInjectionContext(this.injector, () =>
      runTransaction(this.db, async transaction => {
        await Promise.all(
          Array.from(jobs.values()).map(({ id: jobId }) =>
            this._deleteJobAndRelatedData(transaction, surveyId, jobId)
          )
        );

        const surveyRef = runInInjectionContext(this.injector, () =>
          doc(this.db, SURVEYS_COLLECTION_NAME, surveyId)
        );
        transaction.delete(surveyRef);
      })
    );
  }

  async deleteSubmissionsByLoiId(
    surveyId: string,
    loiId: string,
    ownerId?: string
  ): Promise<void> {
    const submissionsRef = collection(
      this.db,
      `${SURVEYS_COLLECTION_NAME}/${surveyId}/submissions`
    );
    const byLoi = query(submissionsRef, where(sb.loiId, '==', loiId));
    const submissions = ownerId
      ? query(byLoi, where(sb.ownerId, '==', ownerId))
      : byLoi;
    const querySnapshot = await runInInjectionContext(this.injector, () =>
      getDocs(submissions)
    );
    await Promise.all(
      querySnapshot.docs.map(doc =>
        runInInjectionContext(this.injector, () => deleteDoc(doc.ref))
      )
    );
  }

  /**
   * Deletes an LOI and its submissions. Pass `ownerId` when the user can only
   * delete their own submissions, so the query stays within what the rules let
   * them read.
   */
  async deleteLocationOfInterest(
    surveyId: string,
    loiId: string,
    ownerId?: string
  ): Promise<void> {
    await this.deleteSubmissionsByLoiId(surveyId, loiId, ownerId);

    return await runInInjectionContext(this.injector, () =>
      deleteDoc(doc(this.db, SURVEYS_COLLECTION_NAME, surveyId, 'lois', loiId))
    );
  }

  async deleteSubmission(
    surveyId: string,
    submissionId: string
  ): Promise<void> {
    return await runInInjectionContext(this.injector, () =>
      deleteDoc(
        doc(
          this.db,
          SURVEYS_COLLECTION_NAME,
          surveyId,
          'submissions',
          submissionId
        )
      )
    );
  }

  updateSubmission(surveyId: string, submission: Submission) {
    return runInInjectionContext(this.injector, () =>
      setDoc(
        doc(
          this.db,
          `${SURVEYS_COLLECTION_NAME}/${surveyId}/submissions`,
          submission.id
        ),
        FirebaseDataConverter.submissionToJS(submission)
      )
    );
  }

  /**
   * Returns a stream containing the user with the specified id. Remote changes
   * to the user will cause a new value to be emitted.
   *
   * @param uid the unique id used to represent the user in the data store.
   */
  user$(uid: string): Observable<User | undefined> {
    return runInInjectionContext(this.injector, () =>
      docData(doc(this.db, 'users', uid)).pipe(
        map(data => FirebaseDataConverter.toUser(data as DocumentData, uid))
      )
    );
  }

  /**
   * Returns a promise resolving to true if the user's email is granted access
   * by the passlist: either an exact-email entry (`passlist/<email>`) or a
   * domain-wide entry (`passlist/@<domain>`).
   *
   * @param userEmail The email of the user to check against the passlist.
   */
  async isPasslisted(userEmail: string): Promise<boolean> {
    const emailSnapshot = await runInInjectionContext(this.injector, () =>
      getDoc(doc(this.db, 'passlist', userEmail))
    );

    if (emailSnapshot.exists()) return true;

    const domain = userEmail.split('@')[1];
    if (!domain) return false;

    const domainSnapshot = await runInInjectionContext(this.injector, () =>
      getDoc(doc(this.db, 'passlist', `@${domain}`))
    );

    return domainSnapshot.exists();
  }

  private toLocationsOfInterest(
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    loiIds: any[]
  ): List<LocationOfInterest> {
    return List(
      loiIds
        .map(obj => loiDocToModel(obj.id, obj))
        .filter(DataStoreService.filterAndLogError<LocationOfInterest>)
        .map(loi => loi as LocationOfInterest)
    );
  }

  /**
   * Returns an Observable that loads and emits all the locations of interest
   * based on provided parameters.
   *
   * @param survey the survey instance.
   * @param userEmail the email of the user to filter the results.
   * @param canViewAll a flag indicating whether the user has permission to view all LOIs for this survey.
   */
  getAccessibleLois$(
    { id: surveyId }: Survey,
    userId: string,
    canViewAll: boolean
  ): Observable<List<LocationOfInterest>> {
    return runInInjectionContext(this.injector, () => {
      if (canViewAll) {
        return collectionData(
          collection(this.db, `${SURVEYS_COLLECTION_NAME}/${surveyId}/lois`),
          { idField: 'id' }
        ).pipe(map(docs => this.toLocationsOfInterest(docs)));
      }

      const importedLois = collectionData(
        query(
          collection(this.db, `${SURVEYS_COLLECTION_NAME}/${surveyId}/lois`),
          where(l.source, '==', Source.IMPORTED)
        ),
        { idField: 'id' }
      );

      const fieldDataLois = collectionData(
        query(
          collection(this.db, `${SURVEYS_COLLECTION_NAME}/${surveyId}/lois`),
          where(l.source, '==', Source.FIELD_DATA),
          where(l.ownerId, '==', userId)
        ),
        { idField: 'id' }
      );

      return combineLatest([importedLois, fieldDataLois]).pipe(
        map(([predefinedLois, fieldDataLois]) =>
          this.toLocationsOfInterest(
            (predefinedLois as unknown[]).concat(fieldDataLois)
          )
        )
      );
    });
  }

  /**
   * Returns an Observable that loads and emits all the submissions
   * based on provided parameters.
   *
   * @param survey the survey instance.
   * @param loi the loi instance.
   * @param userEmail the email of the user to filter the results.
   * @param canViewAll a flag indicating whether the user has permission to view all LOIs for this survey.
   */
  getAccessibleSubmissions$(
    survey: Survey,
    loi: LocationOfInterest,
    userId: string,
    canViewAll: boolean
  ): Observable<List<Submission>> {
    return runInInjectionContext(this.injector, () => {
      const submissionsRef = collection(
        this.db,
        `${SURVEYS_COLLECTION_NAME}/${survey.id}/submissions`
      );
      const q = this.canViewSubmissions(
        submissionsRef,
        loi.id,
        userId,
        canViewAll
      );
      return collectionData(q, { idField: 'id' }).pipe(
        map(array =>
          List(
            array
              .map(obj =>
                submissionDocToModel(survey.getJob(loi.jobId)!, obj['id'], obj)
              )
              .filter(DataStoreService.filterAndLogError<Submission>)
              .map(submission => submission as Submission)
          )
        )
      );
    });
  }

  // TODO: Define return type here and throughout.
  loadSubmission$(
    survey: Survey,
    loi: LocationOfInterest,
    submissionId: string
  ): Observable<Submission | Error> {
    return from(
      getDoc(
        doc(
          this.db,
          `${SURVEYS_COLLECTION_NAME}/${survey.id}/submissions`,
          submissionId
        )
      )
    ).pipe(
      map(doc =>
        submissionDocToModel(
          survey.getJob(loi.jobId)!,
          doc.id,
          doc.data()! as DocumentData
        )
      )
    );
  }

  tasks$(surveyId: string, jobId: string): Observable<List<Task>> {
    return this.loadJobs$(surveyId).pipe(
      map(jobs => {
        const job = jobs.find(job => job.id === jobId);

        return job?.tasks?.toList() ?? List<Task>();
      })
    );
  }

  generateId() {
    return runInInjectionContext(
      this.injector,
      () => doc(collection(this.db, 'ids')).id
    );
  }

  getServerTimestamp() {
    return serverTimestamp();
  }

  /**
   * Returns audit info for a write made now by the signed-in user. Survey docs
   * store timestamps as protos rather than Firestore timestamps, so the server
   * time can't be a `serverTimestamp()` placeholder: it is the client's guess,
   * which `onWriteSurvey` replaces with the commit time.
   */
  private newAuditInfo(): Pb.AuditInfo {
    const user = this.injector.get(Auth).currentUser;
    if (!user) throw new Error('Login required to write survey.');
    const now = new GroundProtos.google.protobuf.Timestamp({
      seconds: Math.floor(Date.now() / 1000),
    });
    return new Pb.AuditInfo({
      userId: user.uid,
      displayName: user.displayName ?? undefined,
      photoUrl: user.photoURL ?? undefined,
      emailAddress: user.email ?? undefined,
      clientTimestamp: now,
      serverTimestamp: now,
    });
  }

  /**
   * Creates a new survey in the remote db using the specified title,
   * returning the id of the newly created survey. ACLs are initialized
   * to include the specified user email as survey organizer.
   */
  async createSurvey(
    name: string,
    description: string,
    user: User
  ): Promise<string> {
    const surveyId = this.generateId();
    const { email: ownerEmail, id: ownerId } = user;
    const acl = Map<string, Role>({ [ownerEmail]: Role.SURVEY_ORGANIZER });
    const auditInfo = this.newAuditInfo();
    await setDoc(
      doc(this.db, SURVEYS_COLLECTION_NAME, surveyId),
      surveyToDocument(
        surveyId,
        {
          title: name,
          description,
          acl,
          ownerId,
          state: SurveyState.DRAFT,
        },
        { created: auditInfo, lastModified: auditInfo }
      )
    );
    return Promise.resolve(surveyId);
  }

  async copySurvey(surveyId: string): Promise<string> {
    const newSurveyId = this.generateId();

    const surveyDoc = await getDoc(
      doc(this.db, SURVEYS_COLLECTION_NAME, surveyId)
    );

    const survey = surveyDocToModel(surveyId, surveyDoc.data() as DocumentData);

    if (survey instanceof Error) return '';

    const auditInfo = this.newAuditInfo();
    const organizers = survey.acl.filter(
      role => role === Role.SURVEY_ORGANIZER
    );
    const newSurvey = surveyToDocument(
      newSurveyId,
      {
        ...survey,
        id: newSurveyId,
        title: 'Copy of ' + survey.title,
        // Whoever makes the copy owns and organizes it, as with a new survey.
        acl: auditInfo.emailAddress
          ? organizers.set(auditInfo.emailAddress, Role.SURVEY_ORGANIZER)
          : organizers,
        ownerId: auditInfo.userId,
      },
      { created: auditInfo, lastModified: auditInfo }
    );

    await setDoc(doc(this.db, SURVEYS_COLLECTION_NAME, newSurveyId), newSurvey);

    const jobsCollectionRef = collection(
      this.db,
      `${SURVEYS_COLLECTION_NAME}/${surveyId}/${JOBS_COLLECTION_NAME}`
    );

    const qs = await getDocs(jobsCollectionRef);

    // Wait for every job so callers don't open the copy before its jobs exist.
    await Promise.all(
      qs.docs.map((jobDoc: QueryDocumentSnapshot<DocumentData>) => {
        const newJobId = this.generateId();

        const job = jobDocToModel(jobDoc.data());

        const newJob = jobToDocument({
          ...job,
          id: newJobId,
        } as Job);

        return setDoc(
          doc(
            this.db,
            `${SURVEYS_COLLECTION_NAME}/${newSurveyId}/${JOBS_COLLECTION_NAME}`,
            newJobId
          ),
          newJob
        );
      })
    );

    return newSurveyId;
  }

  getImageDownloadURL(path: string) {
    return runInInjectionContext(this.injector, () =>
      getDownloadURL(ref(getStorage(), path))
    );
  }

  async getTermsOfService(locale: string): Promise<string> {
    const tos = await runInInjectionContext(this.injector, () =>
      getDoc(doc(this.db, 'config', 'tos'))
    );
    const translations = tos.get('translations') ?? {};
    const language = locale.split('-')[0];
    return translations[locale] ?? translations[language] ?? tos.get('text');
  }

  async getAccessDeniedMessage(): Promise<{ message?: string; link?: string }> {
    const accessDeniedMessage = await runInInjectionContext(this.injector, () =>
      getDoc(doc(this.db, 'config', 'accessDenied'))
    );
    return {
      message: accessDeniedMessage.get('message'),
      link: accessDeniedMessage.get('link'),
    };
  }

  /**
   * Converts list of tasks to ordered map.
   */
  convertTasksListToMap(tasks: List<Task>): Map<string, Task> {
    let tasksMap = OrderedMap<string, Task>();
    tasks.forEach((task: Task) => {
      const taskId = task.id ? task.id : this.generateId();
      tasksMap = tasksMap.set(taskId, task);
    });
    return tasksMap;
  }

  public static filterAndLogError<T>(entityOrError: T | Error) {
    if (entityOrError instanceof Error) {
      console.error(entityOrError);
      return false;
    }
    return true;
  }

  /**
   * Creates a new Query object to filter submissions based on
   * LOI and user IDs. User ID is ignored if user can manage this
   * survey (i.e., they can view all submissions by default).
   */
  private canViewSubmissions(
    ref: CollectionReference,
    loiId: string,
    userId: string,
    canViewAll: boolean
  ) {
    const q = query(ref, where(sb.loiId, '==', loiId));

    return canViewAll ? q : query(q, where(sb.ownerId, '==', userId));
  }
}

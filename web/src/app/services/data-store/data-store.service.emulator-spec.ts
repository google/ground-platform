/**
 * Copyright 2026 The Ground Authors.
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

import { Injector } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FirebaseApp, deleteApp, initializeApp } from '@angular/fire/app';
import { Auth } from '@angular/fire/auth';
import {
  DocumentData,
  Firestore,
  connectFirestoreEmulator,
  getFirestore,
} from '@angular/fire/firestore';
import { toDocumentData } from '@ground/lib';
import { GroundProtos } from '@ground/proto';
import { List, Map, OrderedMap } from 'immutable';
import { Observable, debounceTime, firstValueFrom } from 'rxjs';

import {
  jobToDocument,
  surveyToDocument,
} from 'app/converters/proto-model-converter';
import { Coordinate } from 'app/models/geometry/coordinate';
import { Point } from 'app/models/geometry/point';
import { Job } from 'app/models/job.model';
import { LocationOfInterest } from 'app/models/loi.model';
import { Role } from 'app/models/role.model';
import { Submission } from 'app/models/submission/submission.model';
import {
  Survey,
  SurveyDataVisibility,
  SurveyGeneralAccess,
  SurveyState,
} from 'app/models/survey.model';
import { Task, TaskType } from 'app/models/task/task.model';
import { User, UserType } from 'app/models/user.model';
import { DataStoreService } from 'app/services/data-store/data-store.service';

import Pb = GroundProtos.ground.v1beta1;

interface KarmaConfig {
  firestoreEmulatorHost?: string;
  firebaseProjectId?: string;
}

const { firestoreEmulatorHost: emulatorHost, firebaseProjectId: projectId } = (
  window as unknown as { __karma__: { config: KarmaConfig } }
).__karma__.config;

const user = (id: string, domain = 'test.it') =>
  new User(id, `${id}@${domain}`, true, id, '', UserType.UNDEFINED);

const OWNER = user('owner');
const ORGANIZER = user('organizer');
const COLLECTOR = user('collector');
const OTHER_COLLECTOR = user('other-collector');
const OUTSIDER = user('outsider', 'elsewhere.it');

const SURVEY_ID = 'survey1';

const PERMISSION_DENIED = jasmine.objectContaining({
  code: 'permission-denied',
});

// Emulator REST helpers. Requests made as "owner" bypass the rules.

const documentsUrl = () =>
  `http://${emulatorHost}/v1/projects/${projectId}/databases/(default)/documents`;

const ADMIN = { Authorization: 'Bearer owner' };

/** Encodes a value as a Firestore REST API `Value`. */
function toRestValue(value: unknown): object {
  if (value === null || value === undefined) return { nullValue: null };
  if (typeof value === 'boolean') return { booleanValue: value };
  if (typeof value === 'number') {
    return Number.isInteger(value)
      ? { integerValue: String(value) }
      : { doubleValue: value };
  }
  if (typeof value === 'string') return { stringValue: value };
  if (Array.isArray(value)) {
    return { arrayValue: { values: value.map(toRestValue) } };
  }
  return { mapValue: { fields: toRestFields(value as DocumentData) } };
}

function toRestFields(data: DocumentData): object {
  return Object.fromEntries(
    Object.entries(data).map(([key, value]) => [key, toRestValue(value)])
  );
}

async function seedDoc(path: string, data: DocumentData = {}) {
  const response = await fetch(`${documentsUrl()}/${path}`, {
    method: 'PATCH',
    headers: ADMIN,
    body: JSON.stringify({ fields: toRestFields(data) }),
  });
  if (!response.ok) throw new Error(`Seeding ${path}: ${response.status}`);
}

/** Returns the ids of the documents in a collection, bypassing the rules. */
async function listIds(collectionPath: string): Promise<string[]> {
  const response = await fetch(`${documentsUrl()}/${collectionPath}`, {
    headers: ADMIN,
  });
  if (!response.ok) throw new Error(`Listing: ${response.status}`);
  const { documents = [] } = (await response.json()) as {
    documents?: { name: string }[];
  };
  return documents.map(({ name }) => name.split('/').pop()!).sort();
}

async function exists(path: string): Promise<boolean> {
  const response = await fetch(`${documentsUrl()}/${path}`, {
    headers: ADMIN,
  });
  return response.ok;
}

async function clearFirestore() {
  const response = await fetch(
    `http://${emulatorHost}/emulator/v1/projects/${projectId}/databases/(default)/documents`,
    { method: 'DELETE' }
  );
  if (!response.ok) throw new Error(`Clearing data: ${response.status}`);
}

// Test data, written as the app's own converters write it.

function seedSurvey(
  id: string,
  {
    acl = Map<string, Role>(),
    generalAccess = SurveyGeneralAccess.RESTRICTED,
    dataVisibility = SurveyDataVisibility.CONTRIBUTOR_AND_ORGANIZERS,
    state = SurveyState.READY,
  }: {
    acl?: Map<string, Role>;
    generalAccess?: SurveyGeneralAccess;
    dataVisibility?: SurveyDataVisibility;
    state?: SurveyState;
  } = {}
) {
  return seedDoc(
    `surveys/${id}`,
    surveyToDocument(id, {
      title: `Survey ${id}`,
      description: 'Description',
      ownerId: OWNER.id,
      acl,
      generalAccess,
      dataVisibility,
      state,
    })
  );
}

function newJob(id: string, index = 0): Job {
  const task = new Task('t1', TaskType.TEXT, 'Notes', false, 0);
  return new Job(id, index, '#00ff00', `Job ${id}`, OrderedMap([['t1', task]]));
}

function seedJob(surveyId: string, job: Job) {
  return seedDoc(`surveys/${surveyId}/jobs/${job.id}`, jobToDocument(job));
}

function auditInfo(author: User) {
  const time = new GroundProtos.google.protobuf.Timestamp({ seconds: 100 });
  return new Pb.AuditInfo({
    userId: author.id,
    emailAddress: author.email,
    displayName: author.displayName,
    clientTimestamp: time,
    serverTimestamp: time,
  });
}

function seedLoi(
  id: string,
  jobId: string,
  owner: User,
  source = Pb.LocationOfInterest.Source.FIELD_DATA
) {
  return seedDoc(
    `surveys/${SURVEY_ID}/lois/${id}`,
    toDocumentData(
      new Pb.LocationOfInterest({
        id,
        jobId,
        ownerId: owner.id,
        source,
        geometry: new Pb.Geometry({
          point: new Pb.Point({
            coordinates: new Pb.Coordinates({ latitude: 10, longitude: 20 }),
          }),
        }),
        created: auditInfo(owner),
        lastModified: auditInfo(owner),
      })
    )
  );
}

function seedSubmission(id: string, loiId: string, jobId: string, owner: User) {
  return seedDoc(
    `surveys/${SURVEY_ID}/submissions/${id}`,
    toDocumentData(
      new Pb.Submission({
        id,
        loiId,
        jobId,
        ownerId: owner.id,
        created: auditInfo(owner),
        lastModified: auditInfo(owner),
      })
    )
  );
}

const loi = (id: string) =>
  new LocationOfInterest(id, 'job1', new Point(new Coordinate(20, 10)), Map());

/**
 * Returns the value an observable settles on. Listeners can emit a partial
 * result from the local cache before the server responds, so the first value
 * isn't necessarily complete.
 */
const settled = <T>(observable: Observable<T>): Promise<T> =>
  firstValueFrom(observable.pipe(debounceTime(200)));

const ids = (items: List<{ id: string }>) =>
  items
    .map(item => item.id)
    .toArray()
    .sort();

describe('DataStoreService against the Firestore emulator', () => {
  const apps: FirebaseApp[] = [];

  /**
   * Returns a Firestore client authenticated as `user`. Each call makes a new
   * app, since the emulator identifies the caller from a token fixed when
   * connecting, and a fresh client can't see another one's pending writes.
   */
  function firestoreAs(user: User): Firestore {
    return TestBed.runInInjectionContext(() => {
      const app = initializeApp(
        { projectId, apiKey: 'fake-api-key' },
        `${user.id}-${apps.length}`
      );
      apps.push(app);
      const db = getFirestore(app);
      const [host, port] = emulatorHost!.split(':');
      connectFirestoreEmulator(db, host, Number(port), {
        mockUserToken: { user_id: user.id, email: user.email },
      });
      return db as Firestore;
    });
  }

  /** Returns a service whose reads and writes are made as `user`. */
  function serviceAs(user: User): DataStoreService {
    const injector = Injector.create({
      providers: [
        {
          provide: Auth,
          useValue: {
            currentUser: {
              uid: user.id,
              email: user.email,
              displayName: user.displayName,
              photoURL: null,
            },
          },
        },
      ],
      parent: TestBed.inject(Injector),
    });
    return new DataStoreService(firestoreAs(user), injector);
  }

  beforeAll(() => {
    if (!emulatorHost || !projectId) {
      throw new Error('Run these tests with `nx run web:test:emulator`.');
    }
  });

  beforeEach(async () => {
    await clearFirestore();
    await seedDoc(`passlist/${OWNER.email}`);
    await seedDoc(`passlist/${ORGANIZER.email}`);
  });

  afterEach(async () => {
    await TestBed.runInInjectionContext(() =>
      Promise.all(apps.splice(0).map(app => deleteApp(app)))
    );
  });

  describe('surveys', () => {
    it('lists a created survey for its organizer only', async () => {
      const surveyId = await serviceAs(ORGANIZER).createSurvey(
        'Trees',
        'Count trees',
        ORGANIZER
      );

      const organizerSurveys = await settled(
        serviceAs(ORGANIZER).loadAccessibleSurveys$(ORGANIZER.email)
      );
      const outsiderSurveys = await settled(
        serviceAs(OUTSIDER).loadAccessibleSurveys$(OUTSIDER.email)
      );

      expect(ids(organizerSurveys)).toEqual([surveyId]);
      expect(organizerSurveys.first()!.title).toBe('Trees');
      expect(organizerSurveys.first()!.state).toBe(SurveyState.DRAFT);
      expect(outsiderSurveys.size).toBe(0);
    });

    it('refuses to create surveys for users not on the passlist', async () => {
      await expectAsync(
        serviceAs(COLLECTOR).createSurvey('Trees', '', COLLECTOR)
      ).toBeRejectedWith(PERMISSION_DENIED);
    });

    it('lists restricted and unlisted surveys shared with the user, and every public survey, once', async () => {
      const withCollector = Map<string, Role>({
        [COLLECTOR.email]: Role.DATA_COLLECTOR,
      });
      const { UNLISTED, PUBLIC } = SurveyGeneralAccess;
      await seedSurvey('restricted-shared', { acl: withCollector });
      await seedSurvey('restricted-other');
      await seedSurvey('unlisted-shared', {
        acl: withCollector,
        generalAccess: UNLISTED,
      });
      await seedSurvey('unlisted-other', { generalAccess: UNLISTED });
      await seedSurvey('public-shared', {
        acl: withCollector,
        generalAccess: PUBLIC,
      });
      await seedSurvey('public-other', { generalAccess: PUBLIC });

      const surveys = await settled(
        serviceAs(COLLECTOR).loadAccessibleSurveys$(COLLECTOR.email)
      );

      // Not deduplicated with ids(), so a survey listed twice would show.
      expect(
        surveys
          .map(survey => survey.id)
          .toArray()
          .sort()
      ).toEqual([
        'public-other',
        'public-shared',
        'restricted-shared',
        'unlisted-shared',
      ]);
    });

    it('loads a survey with its jobs', async () => {
      await seedSurvey(SURVEY_ID, {
        acl: Map<string, Role>({ [COLLECTOR.email]: Role.DATA_COLLECTOR }),
      });
      await seedJob(SURVEY_ID, newJob('job1'));

      const survey = await settled(serviceAs(COLLECTOR).loadSurvey$(SURVEY_ID));

      expect(survey.title).toBe(`Survey ${SURVEY_ID}`);
      expect(survey.getJob('job1')!.tasks!.get('t1')!.label).toBe('Notes');
    });

    describe('title and description updates', () => {
      beforeEach(() =>
        seedSurvey(SURVEY_ID, {
          acl: Map<string, Role>({ [ORGANIZER.email]: Role.SURVEY_ORGANIZER }),
          generalAccess: SurveyGeneralAccess.UNLISTED,
          dataVisibility: SurveyDataVisibility.ALL_SURVEY_PARTICIPANTS,
          state: SurveyState.READY,
        })
      );

      function reload(): Promise<Survey> {
        return settled(serviceAs(ORGANIZER).loadSurvey$(SURVEY_ID));
      }

      function expectUnchangedSettings(survey: Survey) {
        expect(survey.state).withContext('state').toBe(SurveyState.READY);
        expect(survey.generalAccess)
          .withContext('generalAccess')
          .toBe(SurveyGeneralAccess.UNLISTED);
        expect(survey.dataVisibility)
          .withContext('dataVisibility')
          .toBe(SurveyDataVisibility.ALL_SURVEY_PARTICIPANTS);
        expect(survey.acl.get(ORGANIZER.email)).toBe(Role.SURVEY_ORGANIZER);
        expect(survey.ownerId).toBe(OWNER.id);
      }

      it('updates the title, keeping the other settings', async () => {
        await serviceAs(ORGANIZER).updateSurveyTitle(SURVEY_ID, 'New title');

        const survey = await reload();
        expect(survey.title).toBe('New title');
        expect(survey.description).toBe('Description');
        expectUnchangedSettings(survey);
      });

      it('updates the title and description, keeping the other settings', async () => {
        await serviceAs(ORGANIZER).updateSurveyTitleAndDescription(
          SURVEY_ID,
          'New title',
          'New description'
        );

        const survey = await reload();
        expect(survey.title).toBe('New title');
        expect(survey.description).toBe('New description');
        expectUnchangedSettings(survey);
      });
    });

    describe('with jobs, LOIs and submissions', () => {
      beforeEach(async () => {
        await seedSurvey(SURVEY_ID, {
          acl: Map<string, Role>({
            [ORGANIZER.email]: Role.SURVEY_ORGANIZER,
            [COLLECTOR.email]: Role.DATA_COLLECTOR,
          }),
        });
        for (const jobId of ['job1', 'job2']) {
          await seedJob(SURVEY_ID, newJob(jobId));
          await seedLoi(`${jobId}-loi`, jobId, COLLECTOR);
          await seedSubmission(
            `${jobId}-submission`,
            `${jobId}-loi`,
            jobId,
            COLLECTOR
          );
        }
      });

      it('saves a survey, deleting removed jobs with their LOIs and submissions', async () => {
        const organizer = serviceAs(ORGANIZER);
        const survey = await settled(organizer.loadSurvey$(SURVEY_ID));
        const renamed = survey.getJob('job2')!.copyWith({ name: 'Renamed' });

        await organizer.updateSurvey(
          survey.copyWith({
            title: 'Saved survey',
            jobs: survey.jobs.set('job2', renamed),
          }),
          List(['job1'])
        );

        const saved = await settled(
          serviceAs(ORGANIZER).loadSurvey$(SURVEY_ID)
        );
        expect(saved.title).toBe('Saved survey');
        expect(saved.jobs.keySeq().toArray()).toEqual(['job2']);
        expect(saved.getJob('job2')!.name).toBe('Renamed');
        expect(await listIds(`surveys/${SURVEY_ID}/lois`)).toEqual([
          'job2-loi',
        ]);
        expect(await listIds(`surveys/${SURVEY_ID}/submissions`)).toEqual([
          'job2-submission',
        ]);
      });

      it('deletes a survey with its jobs, LOIs and submissions', async () => {
        const organizer = serviceAs(ORGANIZER);
        const survey = await settled(organizer.loadSurvey$(SURVEY_ID));

        await organizer.deleteSurvey(survey);

        expect(await exists(`surveys/${SURVEY_ID}`)).toBeFalse();
        for (const collection of ['jobs', 'lois', 'submissions']) {
          expect(await listIds(`surveys/${SURVEY_ID}/${collection}`))
            .withContext(collection)
            .toEqual([]);
        }
      });

      it('refuses to delete a survey for non-organizers', async () => {
        const survey = await settled(
          serviceAs(ORGANIZER).loadSurvey$(SURVEY_ID)
        );

        await expectAsync(
          serviceAs(COLLECTOR).deleteSurvey(survey)
        ).toBeRejectedWith(PERMISSION_DENIED);
        expect(await exists(`surveys/${SURVEY_ID}`)).toBeTrue();
      });
    });

    it('saves and loads the raw survey document', async () => {
      await seedSurvey(SURVEY_ID, {
        acl: Map<string, Role>({ [ORGANIZER.email]: Role.SURVEY_ORGANIZER }),
      });
      const organizer = serviceAs(ORGANIZER);
      const raw = (await organizer.loadRawSurvey(SURVEY_ID))!;
      const nameField = '2';

      await organizer.saveRawSurvey(SURVEY_ID, {
        ...raw,
        [nameField]: 'Raw title',
      });

      const survey = await settled(organizer.loadSurvey$(SURVEY_ID));
      expect(survey.title).toBe('Raw title');
    });
  });

  describe('LOIs and submissions', () => {
    const { IMPORTED } = Pb.LocationOfInterest.Source;

    async function seedSurveyWithData(
      dataVisibility = SurveyDataVisibility.CONTRIBUTOR_AND_ORGANIZERS
    ) {
      await seedSurvey(SURVEY_ID, {
        acl: Map<string, Role>({
          [ORGANIZER.email]: Role.SURVEY_ORGANIZER,
          [COLLECTOR.email]: Role.DATA_COLLECTOR,
          [OTHER_COLLECTOR.email]: Role.DATA_COLLECTOR,
        }),
        dataVisibility,
      });
      await seedJob(SURVEY_ID, newJob('job1'));
      await seedLoi('imported', 'job1', ORGANIZER, IMPORTED);
      await seedLoi('mine', 'job1', COLLECTOR);
      await seedLoi('theirs', 'job1', OTHER_COLLECTOR);
      await seedSubmission('my-submission', 'imported', 'job1', COLLECTOR);
      await seedSubmission(
        'their-submission',
        'imported',
        'job1',
        OTHER_COLLECTOR
      );
    }

    async function loisFor(user: User, canViewAll: boolean) {
      const service = serviceAs(user);
      const survey = await settled(service.loadSurvey$(SURVEY_ID));
      return settled(service.getAccessibleLois$(survey, user.id, canViewAll));
    }

    async function submissionsFor(user: User, canViewAll: boolean) {
      const service = serviceAs(user);
      const survey = await settled(service.loadSurvey$(SURVEY_ID));
      return settled(
        service.getAccessibleSubmissions$(
          survey,
          loi('imported'),
          user.id,
          canViewAll
        )
      );
    }

    describe('when collectors only see their own data', () => {
      beforeEach(() => seedSurveyWithData());

      it('shows organizers every LOI', async () => {
        expect(ids(await loisFor(ORGANIZER, true))).toEqual([
          'imported',
          'mine',
          'theirs',
        ]);
      });

      it('shows collectors imported LOIs and their own', async () => {
        expect(ids(await loisFor(COLLECTOR, false))).toEqual([
          'imported',
          'mine',
        ]);
      });

      it('shows organizers every submission of an LOI', async () => {
        expect(ids(await submissionsFor(ORGANIZER, true))).toEqual([
          'my-submission',
          'their-submission',
        ]);
      });

      it('shows collectors only their own submissions of an LOI', async () => {
        expect(ids(await submissionsFor(COLLECTOR, false))).toEqual([
          'my-submission',
        ]);
      });

      it('loads a single submission', async () => {
        const service = serviceAs(COLLECTOR);
        const survey = await settled(service.loadSurvey$(SURVEY_ID));

        const submission = (await settled(
          service.loadSubmission$(survey, loi('imported'), 'my-submission')
        )) as Submission;

        expect(submission.id).toBe('my-submission');
        expect(submission.loiId).toBe('imported');
      });

      it("deletes only the collector's own submissions of an LOI", async () => {
        await serviceAs(COLLECTOR).deleteSubmissionsByLoiId(
          SURVEY_ID,
          'imported',
          COLLECTOR.id
        );

        expect(await listIds(`surveys/${SURVEY_ID}/submissions`)).toEqual([
          'their-submission',
        ]);
      });

      it('deletes a submission', async () => {
        await serviceAs(COLLECTOR).deleteSubmission(SURVEY_ID, 'my-submission');

        expect(await listIds(`surveys/${SURVEY_ID}/submissions`)).toEqual([
          'their-submission',
        ]);
      });

      it('lets organizers delete an LOI with all its submissions', async () => {
        await serviceAs(ORGANIZER).deleteLocationOfInterest(
          SURVEY_ID,
          'imported'
        );

        expect(await listIds(`surveys/${SURVEY_ID}/lois`)).toEqual([
          'mine',
          'theirs',
        ]);
        expect(await listIds(`surveys/${SURVEY_ID}/submissions`)).toEqual([]);
      });

      it('lets collectors delete their own LOI', async () => {
        await seedSubmission('on-mine', 'mine', 'job1', COLLECTOR);

        await serviceAs(COLLECTOR).deleteLocationOfInterest(
          SURVEY_ID,
          'mine',
          COLLECTOR.id
        );

        expect(await listIds(`surveys/${SURVEY_ID}/lois`)).toEqual([
          'imported',
          'theirs',
        ]);
        expect(await exists(`surveys/${SURVEY_ID}/submissions/on-mine`))
          .withContext('submission on the deleted LOI')
          .toBeFalse();
      });
    });

    describe('when collectors see all survey data', () => {
      beforeEach(() =>
        seedSurveyWithData(SurveyDataVisibility.ALL_SURVEY_PARTICIPANTS)
      );

      it('shows collectors every LOI', async () => {
        expect(ids(await loisFor(COLLECTOR, true))).toEqual([
          'imported',
          'mine',
          'theirs',
        ]);
      });

      it('shows collectors every submission of an LOI', async () => {
        expect(ids(await submissionsFor(COLLECTOR, true))).toEqual([
          'my-submission',
          'their-submission',
        ]);
      });
    });
  });

  describe('copySurvey()', () => {
    beforeEach(async () => {
      await seedSurvey('original', {
        acl: Map<string, Role>({
          [OWNER.email]: Role.SURVEY_ORGANIZER,
          [ORGANIZER.email]: Role.SURVEY_ORGANIZER,
          [COLLECTOR.email]: Role.DATA_COLLECTOR,
        }),
      });
      await seedJob('original', newJob('job1', 0));
      await seedJob('original', newJob('job2', 1));
    });

    it('copies the survey, keeping only its organizers', async () => {
      const copyId = await serviceAs(ORGANIZER).copySurvey('original');

      const copy = await settled(serviceAs(ORGANIZER).loadSurvey$(copyId));
      expect(copy.title).toBe('Copy of Survey original');
      expect(copy.acl.keySeq().toArray().sort()).toEqual([
        ORGANIZER.email,
        OWNER.email,
      ]);
    });

    it('copies the jobs before returning', async () => {
      const copyId = await serviceAs(ORGANIZER).copySurvey('original');

      const copiedJobs = await settled(serviceAs(ORGANIZER).loadJobs$(copyId));
      // Copies get new random ids, so they come back in no particular order.
      expect(
        copiedJobs
          .map(job => job.name)
          .sort()
          .toArray()
      ).toEqual(['Job job1', 'Job job2']);
      for (const job of copiedJobs) {
        expect(job.tasks!.get('t1')!.label).toBe('Notes');
      }
    });

    it('makes whoever copies the survey its owner', async () => {
      const copyId = await serviceAs(ORGANIZER).copySurvey('original');

      const copy = await settled(serviceAs(ORGANIZER).loadSurvey$(copyId));
      expect(copy.ownerId).toBe(ORGANIZER.id);
    });
  });

  describe('users, passlist and config', () => {
    it('checks the passlist by exact email and by domain', async () => {
      await seedDoc('passlist/@elsewhere.it');

      expect(
        await serviceAs(ORGANIZER).isPasslisted(ORGANIZER.email)
      ).toBeTrue();
      expect(await serviceAs(OUTSIDER).isPasslisted(OUTSIDER.email)).toBeTrue();
      expect(
        await serviceAs(COLLECTOR).isPasslisted(COLLECTOR.email)
      ).toBeFalse();
    });

    it('loads user profiles', async () => {
      await seedDoc(`users/${COLLECTOR.id}`, {
        email: COLLECTOR.email,
        displayName: 'Collector',
        userType: 'ADMIN',
      });

      const profile = await settled(serviceAs(ORGANIZER).user$(COLLECTOR.id));
      const missing = await settled(serviceAs(ORGANIZER).user$('nobody'));

      expect(profile!.email).toBe(COLLECTOR.email);
      expect(profile!.displayName).toBe('Collector');
      expect(profile!.userType).toBe(UserType.ADMIN);
      expect(missing).toBeUndefined();
    });

    it('picks the terms of service for the locale, then its language', async () => {
      await seedDoc('config/tos', {
        text: 'Terms',
        translations: { es: 'Términos', 'pt-BR': 'Termos' },
      });
      const service = serviceAs(COLLECTOR);

      expect(await service.getTermsOfService('pt-BR')).toBe('Termos');
      expect(await service.getTermsOfService('es-MX')).toBe('Términos');
      expect(await service.getTermsOfService('fr-FR')).toBe('Terms');
    });

    it('loads the access denied message', async () => {
      await seedDoc('config/accessDenied', {
        message: 'Ask for access',
        link: 'https://example.com',
      });

      expect(await serviceAs(OUTSIDER).getAccessDeniedMessage()).toEqual({
        message: 'Ask for access',
        link: 'https://example.com',
      });
    });
  });
});

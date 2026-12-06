/**
 * Copyright 2023 The Ground Authors.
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

import { TestBed } from '@angular/core/testing';
import { List, Map, OrderedMap } from 'immutable';
import { of } from 'rxjs';

import { Job } from 'app/models/job.model';
import { Role } from 'app/models/role.model';
import {
  DataSharingType,
  Survey,
  SurveyDataVisibility,
  SurveyGeneralAccess,
} from 'app/models/survey.model';
import { Task, TaskType } from 'app/models/task/task.model';

import { DraftSurveyService } from './draft-survey.service';
import { DataStoreService } from '../data-store/data-store.service';

describe('DraftSurveyService', () => {
  let service: DraftSurveyService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [{ provide: DataStoreService, useValue: {} }],
    });
    service = TestBed.inject(DraftSurveyService);
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('deletes a job added and removed after the survey was saved', async () => {
    const survey = new Survey(
      '123',
      'title',
      'description',
      Map<string, Job>(),
      Map<string, Role>(),
      '',
      { type: DataSharingType.PRIVATE }
    );
    const dataStore = jasmine.createSpyObj('DataStoreService', [
      'loadSurvey$',
      'updateSurvey',
    ]);
    dataStore.loadSurvey$.and.returnValue(of(survey));
    dataStore.updateSurvey.and.resolveTo();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [{ provide: DataStoreService, useValue: dataStore }],
    });
    service = TestBed.inject(DraftSurveyService);
    await service.init('123');

    const job = new Job('job1', -1, undefined, 'Job');
    service.addOrUpdateJob(job);
    await service.updateSurvey();
    service.deleteJob(service.getSurvey().jobs.get('job1')!);
    await service.updateSurvey();

    const deletedJobIds = dataStore.updateSurvey.calls.mostRecent().args[1];
    expect(deletedJobIds.toArray()).toEqual(['job1']);
  });

  describe('editing a saved survey', () => {
    const task = new Task('task1', TaskType.TEXT, 'Name', false, 0);
    const tasks = OrderedMap([[task.id, task]]);
    const job1 = new Job('job1', 0, undefined, 'Job 1', tasks);
    const job2 = new Job('job2', 1, undefined, 'Job 2', tasks);
    let dataStore: jasmine.SpyObj<DataStoreService>;

    beforeEach(async () => {
      const survey = new Survey(
        'survey1',
        'title',
        'description',
        Map({ job1, job2 }),
        Map<string, Role>(),
        '',
        { type: DataSharingType.PRIVATE }
      );
      dataStore = jasmine.createSpyObj<DataStoreService>('DataStoreService', [
        'loadSurvey$',
        'updateSurvey',
        'convertTasksListToMap',
      ]);
      dataStore.loadSurvey$.and.returnValue(of(survey));
      dataStore.updateSurvey.and.resolveTo();
      dataStore.convertTasksListToMap.and.callFake(list =>
        OrderedMap(list.map(t => [t.id, t] as [string, Task]))
      );
      TestBed.resetTestingModule();
      TestBed.configureTestingModule({
        providers: [{ provide: DataStoreService, useValue: dataStore }],
      });
      service = TestBed.inject(DraftSurveyService);
      await service.init('survey1');
    });

    function isPublishable(): boolean {
      return service.valid.every(valid => valid);
    }

    it('deletes only the jobs removed since loading', async () => {
      service.addOrUpdateJob(new Job('job3', -1, undefined, 'Job 3', tasks));
      service.deleteJob(job2);

      await service.updateSurvey();

      const [saved, deletedJobIds] = dataStore.updateSurvey.calls.mostRecent()
        .args as [Survey, List<string>];
      expect(saved.jobs.keySeq().toArray()).toEqual(['job1', 'job3']);
      expect(deletedJobIds.toArray()).toEqual(['job2']);
    });

    it('adds new jobs after the existing ones, even after a deletion', () => {
      service.deleteJob(job1);
      service.addOrUpdateJob(new Job('job3', -1, undefined, 'Job 3', tasks));

      expect(service.getSurvey().jobs.get('job3')!.index).toBe(2);
    });

    it('blocks publishing a new job until it has valid tasks', () => {
      service.addOrUpdateJob(new Job('job3', -1, undefined, 'Job 3'));
      expect(isPublishable()).toBeFalse();

      service.addOrUpdateTasks('job3', List([task]), true);
      expect(isPublishable()).toBeTrue();
    });

    it('gives a duplicate job the validity of the job it copies', () => {
      service.addOrUpdateTasks('job1', List([task]), false);

      service.addOrUpdateJob(
        new Job('copy1', -1, undefined, 'Copy of Job 1', tasks),
        job1
      );
      service.addOrUpdateJob(
        new Job('copy2', -1, undefined, 'Copy of Job 2', tasks),
        job2
      );

      expect(service.valid.get('copy1')).toBeFalse();
      expect(service.valid.get('copy2')).toBeTrue();
    });

    it('marks every kind of edit as unsaved until the survey is saved', async () => {
      const edits: [string, () => void][] = [
        ['title', () => service.updateTitleAndDescription('New', '', true)],
        ['ACL', () => service.updateAcl(Map({ 'a@example.com': Role.VIEWER }))],
        [
          'general access',
          () => service.updateGeneralAccess(SurveyGeneralAccess.PUBLIC),
        ],
        [
          'data visibility',
          () =>
            service.updateDataVisibility(
              SurveyDataVisibility.ALL_SURVEY_PARTICIPANTS
            ),
        ],
        [
          'data sharing terms',
          () => service.updateDataSharingTerms(DataSharingType.PUBLIC),
        ],
        ['job', () => service.addOrUpdateJob(job1.copyWith({ name: 'New' }))],
        ['job deletion', () => service.deleteJob(job2)],
        ['tasks', () => service.addOrUpdateTasks('job1', List([task]), true)],
      ];

      for (const [name, edit] of edits) {
        await service.init('survey1');
        expect(service.dirty).withContext(`${name} before`).toBeFalse();

        edit();
        expect(service.dirty).withContext(name).toBeTrue();

        await service.updateSurvey();
        expect(service.dirty).withContext(`${name} saved`).toBeFalse();
      }
    });
  });
});

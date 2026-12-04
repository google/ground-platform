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

import { TestBed } from '@angular/core/testing';
import { Firestore } from '@angular/fire/firestore';
import { List } from 'immutable';

import { Task, TaskType } from 'app/models/task/task.model';
import { DataStoreService } from 'app/services/data-store/data-store.service';

describe('DataStoreService', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [{ provide: Firestore, useValue: {} }],
    })
  );

  it('should be created', () => {
    const service: DataStoreService = TestBed.inject(DataStoreService);
    expect(service).toBeTruthy();
  });

  describe('convertTasksListToMap()', () => {
    it('keys tasks by id in list order, generating missing ids', () => {
      const service = TestBed.inject(DataStoreService);
      spyOn(service, 'generateId').and.returnValue('generated');
      const tasks = List([
        new Task('b', TaskType.TEXT, 'B', false, 0),
        new Task('', TaskType.NUMBER, 'No id', false, 1),
        new Task('a', TaskType.DATE, 'A', false, 2),
      ]);

      const map = service.convertTasksListToMap(tasks);

      expect(map.keySeq().toArray()).toEqual(['b', 'generated', 'a']);
      expect(map.get('generated')!.label).toBe('No id');
    });
  });
});

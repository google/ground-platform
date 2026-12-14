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

import { Map as ImmutableMap, List, OrderedMap } from 'immutable';

import { AuditInfo } from 'app/models/audit-info.model';
import { Coordinate } from 'app/models/geometry/coordinate';
import { Point } from 'app/models/geometry/point';
import { Job } from 'app/models/job.model';
import { MultipleSelection } from 'app/models/submission/multiple-selection';
import { Result, ResultValue } from 'app/models/submission/result.model';
import { Submission } from 'app/models/submission/submission.model';
import { Task, TaskType } from 'app/models/task/task.model';

import {
  isResultCompatible,
  numberGeometries,
  resultToString,
} from './result-display';

describe('result-display', () => {
  const point = new Point(new Coordinate(1, 2));
  const values: Record<string, ResultValue> = {
    text: 'text',
    number: 5,
    date: new Date('2023-01-01T12:00:00'),
    selection: new MultipleSelection(List(['a', 'b']), 'x'),
    geometry: point,
    nothing: null,
  };
  const accepted = new Map<TaskType, string[]>([
    [TaskType.TEXT, ['text', 'number']],
    [TaskType.NUMBER, ['text', 'number']],
    [TaskType.PHOTO, ['text']],
    [TaskType.DATE, ['date']],
    [TaskType.TIME, ['date']],
    [TaskType.DATE_TIME, ['date']],
    [TaskType.MULTIPLE_CHOICE, ['selection']],
    [TaskType.DROP_PIN, ['geometry']],
    [TaskType.DRAW_AREA, ['geometry']],
    [TaskType.CAPTURE_LOCATION, ['geometry']],
  ]);

  for (const [taskType, names] of accepted) {
    it(`isResultCompatible accepts only ${names} for ${TaskType[taskType]}`, () => {
      for (const [name, value] of Object.entries(values)) {
        expect(isResultCompatible(taskType, value))
          .withContext(`${TaskType[taskType]} with ${name}`)
          .toBe(names.includes(name));
      }
    });
  }

  it('resultToString shows every kind of result as text', () => {
    expect(resultToString('text')).toBe('text');
    expect(resultToString(5)).toBe('5');
    expect(resultToString(values['date'])).toBe(
      (values['date'] as Date).toLocaleString()
    );
    expect(resultToString(values['selection'])).toBe('a, b, Other: x');
    expect(resultToString(point)).toBe('POINT');
    expect(resultToString(null)).toBe('');
  });

  describe('numberGeometries', () => {
    const auditInfo = new AuditInfo(
      { id: 'u', email: 'u@test.com', isAuthenticated: true },
      new Date(),
      new Date()
    );

    function submissionOf(
      tasks: Task[],
      data: Record<string, Result>
    ): Submission {
      const job = new Job(
        'job',
        0,
        undefined,
        'Job',
        OrderedMap(tasks.map(task => [task.id, task]))
      );
      return new Submission(
        'sub',
        'loi',
        job,
        auditInfo,
        auditInfo,
        ImmutableMap(data)
      );
    }

    const task = (id: string, type: TaskType, index: number) =>
      new Task(id, type, id, false, index);

    it('counts only geometries, in task order', () => {
      // Listed out of order: numbering follows the task index.
      const submission = submissionOf(
        [
          task('area', TaskType.DRAW_AREA, 3),
          task('text', TaskType.TEXT, 0),
          task('location', TaskType.CAPTURE_LOCATION, 1),
          task('photo', TaskType.PHOTO, 2),
        ],
        {
          area: new Result(point),
          text: new Result('text'),
          location: new Result(point),
          photo: new Result('photo.jpg'),
        }
      );

      expect([...numberGeometries(submission)]).toEqual([
        ['location', 1],
        ['area', 2],
      ]);
    });

    it('leaves out geometries the panel and map do not show', () => {
      const addLoi = new Task(
        'addLoi',
        TaskType.DROP_PIN,
        'addLoi',
        true,
        0,
        undefined,
        undefined,
        true
      );
      const submission = submissionOf(
        [
          addLoi,
          task('skipped', TaskType.DROP_PIN, 1),
          task('unanswered', TaskType.DROP_PIN, 2),
          task('changedType', TaskType.CAPTURE_LOCATION, 3),
          task('pin', TaskType.DROP_PIN, 4),
        ],
        {
          addLoi: new Result(point),
          skipped: new Result(null, true),
          changedType: new Result('was a text task'),
          pin: new Result(point),
        }
      );

      expect([...numberGeometries(submission)]).toEqual([['pin', 1]]);
    });
  });
});

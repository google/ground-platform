/**
 * Copyright 2024 The Ground Authors.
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

import { Timestamp } from '@angular/fire/firestore';
import { registry } from '@ground/lib';
import { GroundProtos } from '@ground/proto';
import { List, Map } from 'immutable';

import { Coordinate } from 'app/models/geometry/coordinate';
import { Point } from 'app/models/geometry/point';
import { Job } from 'app/models/job.model';
import { Submission } from 'app/models/submission/submission.model';
import {
  Cardinality,
  MultipleChoice,
} from 'app/models/task/multiple-choice.model';
import { Option } from 'app/models/task/option.model';
import { Task, TaskType } from 'app/models/task/task.model';

import { FirebaseDataConverter } from './firebase-data-converter';
import { submissionDocToModel } from './submission-data-converter';

import Pb = GroundProtos.ground.v1beta1;

const sb = registry.getFieldIds(Pb.Submission);
const ai = registry.getFieldIds(Pb.AuditInfo);
const td = registry.getFieldIds(Pb.TaskData);
const td_tr = registry.getFieldIds(Pb.TaskData.TextResponse);
const td_nr = registry.getFieldIds(Pb.TaskData.NumberResponse);
const td_dr = registry.getFieldIds(Pb.TaskData.DateTimeResponse);
const td_mcr = registry.getFieldIds(Pb.TaskData.MultipleChoiceResponses);
const td_dgr = registry.getFieldIds(Pb.TaskData.DrawGeometryResult);
const g = registry.getFieldIds(Pb.Geometry);
const p = registry.getFieldIds(Pb.Point);
const c = registry.getFieldIds(Pb.Coordinates);

const job001: Job = new Job(
  /* id= */ 'job001',
  /* index= */ 0,
  '#ffffff',
  'Test job',
  Map([
    ['task001', new Task('task001', TaskType.TEXT, '', true, 1)],
    ['task002', new Task('task002', TaskType.NUMBER, '', true, 2)],
    ['task003', new Task('task003', TaskType.DATE, '', true, 3)],
    ['task004', new Task('task004', TaskType.DATE, '', true, 4)],
    [
      'task005',
      new Task(
        'task005',
        TaskType.MULTIPLE_CHOICE,
        '',
        false,
        5,
        new MultipleChoice(
          Cardinality.SELECT_MULTIPLE,
          List([
            new Option('optionId001', '', '', 1),
            new Option('optionId002', '', '', 2),
          ]),
          true
        )
      ),
    ],
  ])
);

const submissionDoc001 = {
  [sb.created]: {
    [ai.userId]: 'creator001',
    [ai.clientTimestamp]: undefined,
    [ai.serverTimestamp]: undefined,
    [ai.displayName]: 'Creator',
    [ai.emailAddress]: 'creator@test.com',
  },
  [sb.lastModified]: {
    [ai.userId]: 'modifier001',
    [ai.clientTimestamp]: undefined,
    [ai.serverTimestamp]: undefined,
    [ai.displayName]: 'Modifier',
    [ai.emailAddress]: 'modifier@test.com',
  },
  [sb.loiId]: 'loi001',
  [sb.jobId]: 'job001',
  [sb.taskData]: [
    {
      [td.taskId]: 'task001',
      [td.textResponse]: { [td_tr.text]: 'text result' },
    },
    { [td.taskId]: 'task002', [td.numberResponse]: { [td_nr.number]: 123 } },
    {
      [td.taskId]: 'task003',
      [td.dateTimeResponse]: {
        [td_dr.dateTime]: { 1: 1641533340 },
      },
    },
    {
      [td.taskId]: 'task004',
      [td.dateTimeResponse]: {
        [td_dr.dateTime]: { 1: 1641534444 },
      },
    },
    {
      [td.taskId]: 'task005',
      [td.multipleChoiceResponses]: {
        [td_mcr.selectedOptionIds]: ['optionId001', 'optionId002'],
      },
    },
  ],
};

const submission001 = {
  created: {
    clientTimestamp: new Date(0),
    serverTimestamp: new Date(0),
    user: {
      displayName: 'Creator',
      email: 'creator@test.com',
      id: 'creator001',
    },
  },
  lastModified: {
    clientTimestamp: new Date(0),
    serverTimestamp: new Date(0),
    user: {
      displayName: 'Modifier',
      email: 'modifier@test.com',
      id: 'modifier001',
    },
  },
  loiId: 'loi001',
  jobId: 'job001',
  data: {
    task001: 'text result',
    task002: 123,
    task003: new Timestamp(1641533340, 0),
    task004: new Timestamp(1641534444, 0),
    task005: ['optionId001', 'optionId002'],
  },
};

describe('submissionDocToModel_Error', () => {
  it('returns Error when created audit info is missing', () => {
    const { [sb.created]: _, ...dataWithoutCreated } = submissionDoc001;
    const result = submissionDocToModel(
      job001,
      'submission001',
      dataWithoutCreated
    );
    expect(result instanceof Error).toBeTrue();
    expect((result as Error).message).toContain(
      'Missing created audit info in submission submission001'
    );
  });

  it('returns Error when last_modified audit info is missing', () => {
    const { [sb.lastModified]: _, ...dataWithoutLastModified } =
      submissionDoc001;
    const result = submissionDocToModel(
      job001,
      'submission001',
      dataWithoutLastModified
    );
    expect(result instanceof Error).toBeTrue();
    expect((result as Error).message).toContain(
      'Missing last_modified audit info in submission submission001'
    );
  });
});

describe('submissionDocToModel', () => {
  it('Submission converts back and forth without losing data', () => {
    const submission001JS = FirebaseDataConverter.submissionToJS(
      submissionDocToModel(
        job001,
        'submission001',
        submissionDoc001
      ) as Submission
    );

    expect(submission001JS).toEqual(submission001);
  });
});

describe('submissionDocToModel with draw geometry results', () => {
  const job = new Job(
    /* id= */ 'job002',
    /* index= */ 0,
    '#ffffff',
    'Test job',
    Map([
      ['task001', new Task('task001', TaskType.DROP_PIN, '', true, 1)],
      ['task002', new Task('task002', TaskType.DROP_PIN, '', true, 2)],
    ])
  );
  const submissionDoc = {
    ...submissionDoc001,
    [sb.jobId]: 'job002',
    [sb.taskData]: [
      {
        [td.taskId]: 'task001',
        [td.drawGeometryResult]: {
          [td_dgr.geometry]: {
            [g.point]: {
              [p.coordinates]: { [c.latitude]: 10, [c.longitude]: 20 },
            },
          },
          [td_dgr.accuracy]: 3.2,
          [td_dgr.altitude]: 250,
        },
      },
      {
        [td.taskId]: 'task002',
        [td.drawGeometryResult]: {
          [td_dgr.geometry]: {
            [g.point]: {
              [p.coordinates]: { [c.latitude]: 1, [c.longitude]: 2 },
            },
          },
        },
      },
    ],
  };

  it('reads accuracy and altitude of pins dropped at the device location', () => {
    const submission = submissionDocToModel(
      job,
      'submission002',
      submissionDoc
    ) as Submission;

    const point = submission.data.get('task001')!.value as Point;
    expect(point.coord).toEqual(new Coordinate(20, 10));
    expect(point.accuracy).toBe(3.2);
    expect(point.altitude).toBe(250);
  });

  it('leaves accuracy and altitude unset for pins placed manually', () => {
    const submission = submissionDocToModel(
      job,
      'submission002',
      submissionDoc
    ) as Submission;

    const point = submission.data.get('task002')!.value as Point;
    expect(point.coord).toEqual(new Coordinate(2, 1));
    expect(point.accuracy).toBeUndefined();
    expect(point.altitude).toBeUndefined();
  });
});

describe('submissionDocToModel task data', () => {
  const td_clr = registry.getFieldIds(Pb.TaskData.CaptureLocationResult);
  const td_tpr = registry.getFieldIds(Pb.TaskData.TakePhotoResult);

  const job = new Job('job003', 0, '#ffffff', 'Test job', Map());

  function convert(taskData: object[]): Submission {
    return submissionDocToModel(job, 'submission003', {
      ...submissionDoc001,
      [sb.jobId]: 'job003',
      [sb.taskData]: taskData,
    }) as Submission;
  }

  beforeEach(() => {
    spyOn(console, 'warn');
  });

  it('marks skipped tasks as skipped, ignoring any value', () => {
    const submission = convert([
      { [td.taskId]: 'skipped', [td.skipped]: true },
      {
        [td.taskId]: 'skippedWithValue',
        [td.skipped]: true,
        [td.textResponse]: { [td_tr.text]: 'stale' },
      },
    ]);

    for (const taskId of ['skipped', 'skippedWithValue']) {
      const result = submission.data.get(taskId)!;
      expect(result.skipped).withContext(taskId).toBeTrue();
      expect(result.value).withContext(taskId).toBeNull();
    }
  });

  it('leaves out tasks that are neither answered nor skipped', () => {
    const submission = convert([
      { [td.taskId]: 'unanswered' },
      { [td.taskId]: 'answered', [td.textResponse]: { [td_tr.text]: 'Hi' } },
    ]);

    expect(submission.data.has('unanswered')).toBeFalse();
    expect(submission.data.get('answered')!.value).toBe('Hi');
  });

  it('reads captured locations with their accuracy and altitude', () => {
    const submission = convert([
      {
        [td.taskId]: 'location',
        [td.captureLocationResult]: {
          [td_clr.coordinates]: { [c.latitude]: 10, [c.longitude]: 20 },
          [td_clr.accuracy]: 5,
          [td_clr.altitude]: 100,
        },
      },
    ]);

    const point = submission.data.get('location')!.value as Point;
    expect(point.coord).toEqual(new Coordinate(20, 10));
    expect(point.accuracy).toBe(5);
    expect(point.altitude).toBe(100);
  });

  it('reads photo paths', () => {
    const submission = convert([
      {
        [td.taskId]: 'photo',
        [td.takePhotoResult]: {
          [td_tpr.photoPath]: 'user-media/surveys/s1/submissions/photo.jpg',
        },
      },
    ]);

    expect(submission.data.get('photo')!.value).toBe(
      'user-media/surveys/s1/submissions/photo.jpg'
    );
  });

  it('returns an Error when the job or LOI id is missing', () => {
    const { [sb.jobId]: _job, ...withoutJob } = submissionDoc001;
    const { [sb.loiId]: _loi, ...withoutLoi } = submissionDoc001;

    expect(
      (submissionDocToModel(job, 'submission003', withoutJob) as Error).message
    ).toContain('Missing job_id');
    expect(
      (submissionDocToModel(job, 'submission003', withoutLoi) as Error).message
    ).toContain('Missing loi_id');
  });
});

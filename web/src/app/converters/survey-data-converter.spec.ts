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

import { DocumentData } from '@angular/fire/firestore';
import { toDocumentData } from '@ground/lib';
import { GroundProtos } from '@ground/proto';
import { List, Map, OrderedMap } from 'immutable';

import { DataCollectionStrategy, Job } from 'app/models/job.model';
import { Role } from 'app/models/role.model';
import {
  DataSharingType,
  Survey,
  SurveyDataVisibility,
  SurveyGeneralAccess,
  SurveyState,
} from 'app/models/survey.model';
import {
  Cardinality,
  MultipleChoice,
} from 'app/models/task/multiple-choice.model';
import { Option } from 'app/models/task/option.model';
import {
  TaskConditionExpressionType,
  TaskConditionMatchType,
} from 'app/models/task/task-condition.model';
import { Task, TaskType } from 'app/models/task/task.model';

import {
  MODEL_ROLES,
  jobDocToModel,
  jobDocsToModel,
  surveyDocToModel,
} from './survey-data-converter';

import { jobToDocument } from './proto-model-converter';

import Pb = GroundProtos.ground.v1beta1;

const DrawGeometryMethod = Pb.Task.DrawGeometry.Method;
const DateTimeType = Pb.Task.DateTimeQuestion.Type;
const TEXT = Pb.Task.TextQuestion.Type.SHORT_TEXT;
const FLOAT = Pb.Task.NumberQuestion.Type.FLOAT;

/** Encodes a proto message the way it's stored in Firestore. */
function doc(message: object): DocumentData {
  return toDocumentData(message) as DocumentData;
}

type MessageClass = new (properties: object) => object;

const TASK_TYPE_CLASSES: Record<string, MessageClass> = {
  textQuestion: Pb.Task.TextQuestion,
  numberQuestion: Pb.Task.NumberQuestion,
  dateTimeQuestion: Pb.Task.DateTimeQuestion,
  drawGeometry: Pb.Task.DrawGeometry,
  captureLocation: Pb.Task.CaptureLocation,
  takePhoto: Pb.Task.TakePhoto,
  instructions: Pb.Task.InstructionsTask,
};

/**
 * Builds a task message. `toDocumentData` only encodes nested messages, so
 * nested fields are wrapped in their message classes.
 */
function task(fields: Pb.ITask): Pb.Task {
  const message = new Pb.Task(fields);
  for (const [field, messageClass] of Object.entries(TASK_TYPE_CLASSES)) {
    const value = fields[field as keyof Pb.ITask] as object | undefined;
    if (value) Object.assign(message, { [field]: new messageClass(value) });
  }
  const { multipleChoiceQuestion, conditions } = fields;
  if (multipleChoiceQuestion) {
    message.multipleChoiceQuestion = new Pb.Task.MultipleChoiceQuestion({
      ...multipleChoiceQuestion,
      options: (multipleChoiceQuestion.options ?? []).map(
        option => new Pb.Task.MultipleChoiceQuestion.Option(option)
      ),
    });
  }
  if (conditions) {
    message.conditions = conditions.map(
      condition =>
        new Pb.Task.Condition({
          multipleChoice: new Pb.Task.MultipleChoiceSelection(
            condition.multipleChoice!
          ),
        })
    );
  }
  return message;
}

function jobDoc(tasks: Pb.ITask[], extra: Pb.IJob = {}): DocumentData {
  return doc(
    new Pb.Job({
      id: 'job1',
      index: 0,
      name: 'Trees',
      ...extra,
      tasks: tasks.map(task),
      style: extra.style ? new Pb.Style(extra.style) : undefined,
      enabledIntegrations: (extra.enabledIntegrations ?? []).map(
        integration => new Pb.Integration(integration)
      ),
    })
  );
}

function taskType(task: Pb.ITask): TaskType {
  const job = jobDocToModel(jobDoc([{ id: 't1', prompt: 'Q', ...task }]));
  return job.tasks!.get('t1')!.type;
}

describe('survey-data-converter', () => {
  describe('MODEL_ROLES', () => {
    it('converts strings to enums', () => {
      expect(MODEL_ROLES.get(Pb.Role.SURVEY_ORGANIZER)).toEqual(
        Role.SURVEY_ORGANIZER
      );
      expect(MODEL_ROLES.get(Pb.Role.DATA_COLLECTOR)).toEqual(
        Role.DATA_COLLECTOR
      );
      expect(MODEL_ROLES.get(Pb.Role.VIEWER)).toEqual(Role.VIEWER);
    });
  });

  describe('surveyDocToModel()', () => {
    const fullSurvey = new Pb.Survey({
      name: 'Forest survey',
      description: 'Trees in the park',
      acl: {
        'organizer@test.it': Pb.Role.SURVEY_ORGANIZER,
        'collector@test.it': Pb.Role.DATA_COLLECTOR,
      },
      ownerId: 'owner1',
      dataSharingTerms: new Pb.Survey.DataSharingTerms({
        type: Pb.Survey.DataSharingTerms.Type.CUSTOM,
        customText: 'Share alike',
      }),
      state: Pb.Survey.State.READY,
      generalAccess: Pb.Survey.GeneralAccess.UNLISTED,
      dataVisibility: Pb.Survey.DataVisibility.ALL_SURVEY_PARTICIPANTS,
    });

    it('converts every survey field', () => {
      const survey = surveyDocToModel('survey1', doc(fullSurvey)) as Survey;

      expect(survey.id).toBe('survey1');
      expect(survey.title).toBe('Forest survey');
      expect(survey.description).toBe('Trees in the park');
      expect(survey.acl.toObject()).toEqual({
        'organizer@test.it': Role.SURVEY_ORGANIZER,
        'collector@test.it': Role.DATA_COLLECTOR,
      });
      expect(survey.ownerId).toBe('owner1');
      expect(survey.dataSharingTerms).toEqual({
        type: DataSharingType.CUSTOM,
        customText: 'Share alike',
      });
      expect(survey.state).toBe(SurveyState.READY);
      expect(survey.generalAccess).toBe(SurveyGeneralAccess.UNLISTED);
      expect(survey.dataVisibility).toBe(
        SurveyDataVisibility.ALL_SURVEY_PARTICIPANTS
      );
    });

    it('defaults to private, restricted and contributor-only data', () => {
      const survey = surveyDocToModel(
        'survey1',
        doc(new Pb.Survey({ name: 'Minimal' }))
      ) as Survey;

      expect(survey.acl.size).toBe(0);
      expect(survey.dataSharingTerms).toEqual({
        type: DataSharingType.PRIVATE,
        customText: undefined,
      });
      expect(survey.state).toBeUndefined();
      expect(survey.generalAccess).toBe(SurveyGeneralAccess.RESTRICTED);
      expect(survey.dataVisibility).toBe(
        SurveyDataVisibility.CONTRIBUTOR_AND_ORGANIZERS
      );
    });

    it('maps the public CC0 data sharing terms', () => {
      const survey = surveyDocToModel(
        'survey1',
        doc(
          new Pb.Survey({
            dataSharingTerms: new Pb.Survey.DataSharingTerms({
              type: Pb.Survey.DataSharingTerms.Type.PUBLIC_CC0,
            }),
          })
        )
      ) as Survey;

      expect(survey.dataSharingTerms.type).toBe(DataSharingType.PUBLIC);
    });

    it('indexes the given jobs by id', () => {
      const jobs = List([
        new Job('job1', 0, undefined, 'Trees'),
        new Job('job2', 1, undefined, 'Rivers'),
      ]);

      const survey = surveyDocToModel(
        'survey1',
        doc(fullSurvey),
        jobs
      ) as Survey;

      expect(survey.jobs.keySeq().toArray()).toEqual(['job1', 'job2']);
      expect(survey.jobs.get('job2')!.name).toBe('Rivers');
    });
  });

  describe('jobDocToModel()', () => {
    it('converts the job fields and integrations', () => {
      const job = jobDocToModel(
        jobDoc([], {
          index: 2,
          style: { color: '#ff0000' },
          enabledIntegrations: [{ id: 'whisp' }],
        })
      );

      expect(job.id).toBe('job1');
      expect(job.index).toBe(2);
      expect(job.name).toBe('Trees');
      expect(job.color).toBe('#ff0000');
      expect(job.enabledIntegrations.toJS()).toEqual({
        whisp: { id: 'whisp' },
      });
    });

    it('uses the predefined strategy unless a task adds LOIs', () => {
      const textTask = { id: 't1', prompt: 'Q', textQuestion: { type: TEXT } };
      expect(jobDocToModel(jobDoc([textTask])).strategy).toBe(
        DataCollectionStrategy.PREDEFINED
      );

      const addLoiTask = {
        id: 't0',
        prompt: 'Draw the site',
        level: Pb.Task.DataCollectionLevel.LOI_METADATA,
        drawGeometry: { allowedMethods: [DrawGeometryMethod.DRAW_AREA] },
      };
      const job = jobDocToModel(jobDoc([addLoiTask, textTask]));
      expect(job.strategy).toBe(DataCollectionStrategy.MIXED);
      expect(job.tasks!.get('t0')!.addLoiTask).toBeTrue();
      expect(job.tasks!.get('t1')!.addLoiTask).toBeFalse();
    });

    it('converts the common task fields', () => {
      const job = jobDocToModel(
        jobDoc([
          {
            id: 't1',
            prompt: 'Name?',
            required: true,
            index: 3,
            textQuestion: { type: TEXT },
          },
        ])
      );

      const task = job.tasks!.get('t1')!;
      expect(task.label).toBe('Name?');
      expect(task.required).toBeTrue();
      expect(task.index).toBe(3);
      expect(task.multipleChoice).toBeUndefined();
      expect(task.condition).toBeUndefined();
    });

    it('converts every task type', () => {
      const cases: [Pb.ITask, TaskType][] = [
        [{ textQuestion: { type: TEXT } }, TaskType.TEXT],
        [{ numberQuestion: { type: FLOAT } }, TaskType.NUMBER],
        [{ dateTimeQuestion: { type: DateTimeType.DATE_ONLY } }, TaskType.DATE],
        [{ dateTimeQuestion: { type: DateTimeType.TIME_ONLY } }, TaskType.TIME],
        [
          { dateTimeQuestion: { type: DateTimeType.BOTH_DATE_AND_TIME } },
          TaskType.DATE_TIME,
        ],
        [{ multipleChoiceQuestion: { options: [] } }, TaskType.MULTIPLE_CHOICE],
        [
          { drawGeometry: { allowedMethods: [DrawGeometryMethod.DRAW_AREA] } },
          TaskType.DRAW_AREA,
        ],
        [
          { drawGeometry: { allowedMethods: [DrawGeometryMethod.DROP_PIN] } },
          TaskType.DROP_PIN,
        ],
        [
          { captureLocation: { minAccuracyMeters: 0 } },
          TaskType.CAPTURE_LOCATION,
        ],
        [{ takePhoto: { maxHeadingDegrees: 360 } }, TaskType.PHOTO],
        [{ instructions: { text: 'Look around' } }, TaskType.INSTRUCTIONS],
      ];

      for (const [task, expected] of cases) {
        expect(taskType(task)).withContext(JSON.stringify(task)).toBe(expected);
      }
    });

    it('prefers drawing an area when both methods are allowed', () => {
      expect(
        taskType({
          drawGeometry: {
            allowedMethods: [
              DrawGeometryMethod.DROP_PIN,
              DrawGeometryMethod.DRAW_AREA,
            ],
          },
        })
      ).toBe(TaskType.DRAW_AREA);
    });

    it('rejects tasks of no known type', () => {
      const invalid: Pb.ITask[] = [
        {},
        { dateTimeQuestion: {} },
        { drawGeometry: { allowedMethods: [] } },
      ];
      for (const task of invalid) {
        expect(() => taskType(task))
          .withContext(JSON.stringify(task))
          .toThrowError('Error converting to Task: invalid task data');
      }
    });

    it('converts multiple choice options, sorted by index', () => {
      const job = jobDocToModel(
        jobDoc([
          {
            id: 't1',
            prompt: 'Species?',
            multipleChoiceQuestion: {
              type: Pb.Task.MultipleChoiceQuestion.Type.SELECT_MULTIPLE,
              hasOtherOption: true,
              options: [
                { id: 'oak', label: 'Oak', index: 1 },
                { id: 'pine', label: 'Pine', index: 0 },
              ],
            },
          },
        ])
      );

      const multipleChoice = job.tasks!.get('t1')!.multipleChoice!;
      expect(multipleChoice.cardinality).toBe(Cardinality.SELECT_MULTIPLE);
      expect(multipleChoice.hasOtherOption).toBeTrue();
      expect(multipleChoice.options.toArray()).toEqual([
        new Option('pine', 'pine', 'Pine', 0),
        new Option('oak', 'oak', 'Oak', 1),
      ]);
    });

    it('defaults multiple choice questions to selecting one option', () => {
      const job = jobDocToModel(
        jobDoc([
          {
            id: 't1',
            prompt: 'Healthy?',
            multipleChoiceQuestion: {
              type: Pb.Task.MultipleChoiceQuestion.Type.SELECT_ONE,
              options: [{ id: 'yes', label: 'Yes', index: 0 }],
            },
          },
        ])
      );

      expect(job.tasks!.get('t1')!.multipleChoice!.cardinality).toBe(
        Cardinality.SELECT_ONE
      );
    });

    it('converts a task condition', () => {
      const job = jobDocToModel(
        jobDoc([
          {
            id: 't2',
            prompt: 'Why?',
            textQuestion: { type: TEXT },
            conditions: [
              {
                multipleChoice: {
                  taskId: 't1',
                  optionIds: ['no'],
                  otherSelected: true,
                },
              },
            ],
          },
        ])
      );

      const condition = job.tasks!.get('t2')!.condition!;
      expect(condition.matchType).toBe(TaskConditionMatchType.MATCH_ALL);
      expect(condition.expressions.size).toBe(1);
      const expression = condition.expressions.first()!;
      expect(expression.expressionType).toBe(
        TaskConditionExpressionType.ONE_OF_SELECTED
      );
      expect(expression.taskId).toBe('t1');
      expect(expression.optionIds.toArray()).toEqual(['no']);
      expect(expression.otherSelected).toBeTrue();
    });
  });

  describe('reading jobs written by jobToDocument()', () => {
    it('reads back every task type', () => {
      const multipleChoice = new MultipleChoice(
        Cardinality.SELECT_ONE,
        List([new Option('yes', 'yes', 'Yes', 0)])
      );
      const types = Object.values(TaskType).filter(
        (type): type is TaskType => typeof type === 'number'
      );
      const tasks = types.map(
        (type, index) =>
          new Task(
            `task${type}`,
            type,
            'Prompt',
            false,
            index,
            type === TaskType.MULTIPLE_CHOICE ? multipleChoice : undefined
          )
      );
      const job = new Job(
        'job1',
        0,
        '#00ff00',
        'Trees',
        OrderedMap(tasks.map(task => [task.id, task]))
      );

      const readBack = jobDocToModel(jobToDocument(job));

      for (const task of tasks) {
        expect(readBack.tasks!.get(task.id)?.type)
          .withContext(TaskType[task.type])
          .toBe(task.type);
      }
      expect(readBack.color).toBe('#00ff00');
    });
  });

  describe('jobDocsToModel()', () => {
    it('converts each job document', () => {
      const jobs = jobDocsToModel([
        jobDoc([], { id: 'job1' }),
        jobDoc([], { id: 'job2', index: 1 }),
      ]);

      expect(jobs.map(job => job.id).toArray()).toEqual(['job1', 'job2']);
      expect(jobs).toBeInstanceOf(List);
      expect(Map.isMap(jobs.first()!.enabledIntegrations)).toBeTrue();
    });
  });
});

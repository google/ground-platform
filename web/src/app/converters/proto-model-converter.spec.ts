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

import { registry } from '@ground/lib';
import { GroundProtos } from '@ground/proto';
import { List, Map, OrderedMap } from 'immutable';

import { Job } from 'app/models/job.model';
import { Role } from 'app/models/role.model';
import {
  DataSharingType,
  Survey,
  SurveyDataVisibility,
  SurveyGeneralAccess,
  SurveyState,
} from 'app/models/survey.model';
import {
  TaskCondition,
  TaskConditionExpression,
  TaskConditionExpressionType,
  TaskConditionMatchType,
} from 'app/models/task/task-condition.model';
import { Task, TaskType } from 'app/models/task/task.model';

import {
  jobToDocument,
  roleToProtoRole,
  surveyToDocument,
} from './proto-model-converter';
import { jobDocToModel, surveyDocToModel } from './survey-data-converter';

import Pb = GroundProtos.ground.v1beta1;

const s = registry.getFieldIds(Pb.Survey);
const ai = registry.getFieldIds(Pb.AuditInfo);

describe('surveyToDocument()', () => {
  const auditInfo = new Pb.AuditInfo({
    userId: 'user1',
    emailAddress: 'user1@example.com',
    clientTimestamp: new GroundProtos.google.protobuf.Timestamp({
      seconds: 100,
    }),
  });

  it('omits audit info unless given', () => {
    const doc = surveyToDocument('survey1', { title: 'Survey' });

    expect(s['created'] in doc).toBeFalse();
    expect(s['lastModified'] in doc).toBeFalse();
  });

  it('writes the given created and lastModified audit info', () => {
    const doc = surveyToDocument(
      'survey1',
      { title: 'Survey' },
      { created: auditInfo, lastModified: auditInfo }
    );

    for (const field of [s['created'], s['lastModified']]) {
      expect(doc[field][ai['userId']]).toBe('user1');
      expect(doc[field][ai['emailAddress']]).toBe('user1@example.com');
    }
  });

  it('writes only lastModified when created is not given', () => {
    const doc = surveyToDocument(
      'survey1',
      { title: 'Survey' },
      { lastModified: auditInfo }
    );

    expect(s['created'] in doc).toBeFalse();
    expect(doc[s['lastModified']][ai['userId']]).toBe('user1');
  });
});

describe('surveyToDocument() and surveyDocToModel()', () => {
  it('round-trip every survey field', () => {
    const acl = Map<string, Role>({
      'organizer@test.it': Role.SURVEY_ORGANIZER,
      'collector@test.it': Role.DATA_COLLECTOR,
      'viewer@test.it': Role.VIEWER,
    });

    const doc = surveyToDocument('survey1', {
      title: 'Forest survey',
      description: 'Trees in the park',
      acl,
      ownerId: 'owner1',
      dataSharingTerms: { type: DataSharingType.CUSTOM, customText: 'Terms' },
      state: SurveyState.READY,
      generalAccess: SurveyGeneralAccess.PUBLIC,
      dataVisibility: SurveyDataVisibility.ALL_SURVEY_PARTICIPANTS,
    });
    const survey = surveyDocToModel('survey1', doc) as Survey;

    expect(survey.title).toBe('Forest survey');
    expect(survey.description).toBe('Trees in the park');
    expect(survey.acl.equals(acl)).toBeTrue();
    expect(survey.ownerId).toBe('owner1');
    expect(survey.dataSharingTerms).toEqual({
      type: DataSharingType.CUSTOM,
      customText: 'Terms',
    });
    expect(survey.state).toBe(SurveyState.READY);
    expect(survey.generalAccess).toBe(SurveyGeneralAccess.PUBLIC);
    expect(survey.dataVisibility).toBe(
      SurveyDataVisibility.ALL_SURVEY_PARTICIPANTS
    );
  });

  it('writes a new survey as a restricted draft with contributor-only data', () => {
    const doc = surveyToDocument('survey1', { title: 'New survey' });

    expect(doc[s['state']]).toBe(Pb.Survey.State.DRAFT);
    expect(doc[s['generalAccess']]).toBe(Pb.Survey.GeneralAccess.RESTRICTED);
    expect(doc[s['dataVisibility']]).toBe(
      Pb.Survey.DataVisibility.CONTRIBUTOR_AND_ORGANIZERS
    );
    expect(s['description'] in doc).toBeFalse();
    expect(s['acl'] in doc).toBeFalse();
  });

  it('round-trips each data sharing type', () => {
    for (const type of [
      DataSharingType.PRIVATE,
      DataSharingType.PUBLIC,
      DataSharingType.CUSTOM,
    ]) {
      const doc = surveyToDocument('survey1', {
        dataSharingTerms: { type },
      });
      const survey = surveyDocToModel('survey1', doc) as Survey;
      expect(survey.dataSharingTerms.type)
        .withContext(DataSharingType[type])
        .toBe(type);
    }
  });
});

describe('roleToProtoRole()', () => {
  it('converts each role', () => {
    expect(roleToProtoRole(Role.SURVEY_ORGANIZER)).toBe(
      Pb.Role.SURVEY_ORGANIZER
    );
    expect(roleToProtoRole(Role.DATA_COLLECTOR)).toBe(Pb.Role.DATA_COLLECTOR);
    expect(roleToProtoRole(Role.VIEWER)).toBe(Pb.Role.VIEWER);
  });

  it('stores owners as survey organizers', () => {
    expect(roleToProtoRole(Role.OWNER)).toBe(Pb.Role.SURVEY_ORGANIZER);
  });
});

describe('jobToDocument() and jobDocToModel()', () => {
  it('round-trip task conditions and the add-LOI flag', () => {
    const condition = new TaskCondition(
      TaskConditionMatchType.MATCH_ALL,
      List([
        new TaskConditionExpression(
          TaskConditionExpressionType.ONE_OF_SELECTED,
          'task1',
          List(['option1', 'option2']),
          true
        ),
      ])
    );
    const tasks = [
      new Task(
        'task0',
        TaskType.DROP_PIN,
        'Drop a pin',
        true,
        0,
        undefined,
        undefined,
        true
      ),
      new Task('task1', TaskType.TEXT, 'Notes', false, 1, undefined, condition),
    ];
    const job = new Job(
      'job1',
      0,
      '#123456',
      'Trees',
      OrderedMap(tasks.map(task => [task.id, task]))
    );

    const readBack = jobDocToModel(jobToDocument(job));

    expect(readBack.tasks!.get('task0')!.addLoiTask).toBeTrue();
    expect(readBack.tasks!.get('task0')!.required).toBeTrue();
    const expression = readBack
      .tasks!.get('task1')!
      .condition!.expressions.first()!;
    expect(expression.taskId).toBe('task1');
    expect(expression.optionIds.toArray()).toEqual(['option1', 'option2']);
    expect(expression.otherSelected).toBeTrue();
  });
});

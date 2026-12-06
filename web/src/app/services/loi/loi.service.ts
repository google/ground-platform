/**
 * Copyright 2020 The Ground Authors.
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

import { Injectable } from '@angular/core';
import { List } from 'immutable';
import { Observable, of } from 'rxjs';
import { map, shareReplay, switchMap } from 'rxjs/operators';

import { GeometryType } from 'app/models/geometry/geometry';
import { LocationOfInterest } from 'app/models/loi.model';
import {
  Survey,
  SurveyDataVisibility,
  SurveyState,
} from 'app/models/survey.model';
import { AuthService } from 'app/services/auth/auth.service';
import { DataStoreService } from 'app/services/data-store/data-store.service';
import { SurveyService } from 'app/services/survey/survey.service';

@Injectable({
  providedIn: 'root',
})
export class LocationOfInterestService {
  /**
   * Compares LOI display names. Reusing one collator is about twice as fast as
   * calling `localeCompare()` on every comparison, and gives the same order.
   */
  private static readonly displayNameCollator = new Intl.Collator();

  constructor(
    private authService: AuthService,
    private dataStore: DataStoreService,
    private surveyService: SurveyService
  ) {}

  /**
   * Sorted LOI streams, shared by everyone asking for the same survey.
   *
   * Each stream holds a Firestore listener over the whole `lois` collection,
   * and attaching one re-reads every LOI. Sharing it means a component that is
   * created while another already watches the survey (e.g. moving between jobs
   * in the survey editor) reuses the live listener instead of attaching a new
   * one. With `refCount`, the listener is still detached when nobody listens.
   */
  private readonly loisBySurvey = new Map<
    string,
    Observable<List<LocationOfInterest>>
  >();

  getLocationsOfInterest$(
    survey: Survey
  ): Observable<List<LocationOfInterest>> {
    const unsaved = !survey || survey.state === SurveyState.UNSAVED;
    if (unsaved) return of(List<LocationOfInterest>());

    const canViewAll =
      this.surveyService.canManageSurvey(survey) ||
      survey.dataVisibility === SurveyDataVisibility.ALL_SURVEY_PARTICIPANTS;
    const key = `${survey.id}:${canViewAll}`;

    let lois$ = this.loisBySurvey.get(key);
    if (!lois$) {
      lois$ = this.authService.getUser$().pipe(
        switchMap(user =>
          this.dataStore.getAccessibleLois$(survey, user.id, canViewAll)
        ),
        map(lois =>
          lois
            .map(loi => ({
              loi,
              name: LocationOfInterestService.getDisplayName(loi),
            }))
            .sort((a, b) =>
              LocationOfInterestService.displayNameCollator.compare(
                a.name,
                b.name
              )
            )
            .map(({ loi }) => loi)
        ),
        shareReplay({ bufferSize: 1, refCount: true })
      );
      this.loisBySurvey.set(key, lois$);
    }
    return lois$;
  }

  getPredefinedLoisByJobId$(
    survey: Survey,
    jobId: string
  ): Observable<List<LocationOfInterest>> {
    return this.getLocationsOfInterest$(survey).pipe(
      map(lois =>
        lois.filter(loi => loi.jobId === jobId && loi.predefined !== false)
      )
    );
  }

  /**
   * Returns true iff the current user may delete the given LOI.
   *
   * Survey organizers may delete any LOI in their survey, including field data
   * collected by others, so that deleting a job or survey can clean up after
   * itself. Otherwise an LOI added while collecting data belongs to the
   * collector who created it, and only that collector may remove it.
   *
   * Imported LOIs are never deletable by a non-organizer, not even by the user
   * who uploaded them. They are part of the survey design, and they are the
   * only LOIs that can accumulate submissions from more than one collector, so
   * deleting one takes other people's data with it. Ownership alone is not
   * enough here: `ownerId` on an imported LOI is whoever ran the GeoJSON
   * import, who may since have been demoted out of the organizer role.
   *
   * This mirrors the `delete` rule for LOIs in firestore.rules.
   */
  canDeleteLocationOfInterest(
    survey: Survey,
    loi: LocationOfInterest
  ): boolean {
    if (this.surveyService.canManageSurvey(survey)) return true;
    if (loi.predefined) return false;
    const user = this.authService.getCurrentUser();
    return !!loi.ownerId && loi.ownerId === user?.id;
  }

  /**
   * Deletes the given LOI along with the submissions the user may delete:
   * every one for organizers, only their own for data collectors.
   *
   * @param survey the survey the LOI belongs to.
   * @param loiId the id of the LOI to delete.
   */
  deleteLocationOfInterest(survey: Survey, loiId: string): Promise<void> {
    const ownerId = this.surveyService.canManageSurvey(survey)
      ? undefined
      : this.authService.getCurrentUser()?.id;
    return this.dataStore.deleteLocationOfInterest(survey.id, loiId, ownerId);
  }

  /** A label for a given geometry type. Defaults to 'Polygon'. */
  private static geometryTypeLabel(geometryType?: GeometryType): string {
    switch (geometryType) {
      case GeometryType.POINT:
        return 'Point';
      case GeometryType.MULTI_POLYGON:
      case GeometryType.POLYGON:
        return 'Area';
      default:
        return 'Geometry';
    }
  }

  static getDefaultName(loi: LocationOfInterest): string {
    const geometryType = loi.geometry?.geometryType;
    return (
      'Unnamed ' +
      LocationOfInterestService.geometryTypeLabel(
        geometryType
      ).toLocaleLowerCase()
    );
  }

  static getDisplayName(loi: LocationOfInterest): string {
    const { customId, properties } = loi;
    const name = properties?.get('name')?.toString()?.trim() || '';
    const loiId = customId?.trim() || '';
    if (name && loiId) {
      return `${name} (${loiId})`;
    } else if (name) {
      return name;
    } else if (loiId) {
      const geometryType = LocationOfInterestService.geometryTypeLabel(
        loi.geometry!.geometryType
      );
      return `${geometryType} ${loiId}`;
    } else {
      return LocationOfInterestService.getDefaultName(loi);
    }
  }

  static getLatLngBoundsFromLois(
    lois: LocationOfInterest[]
  ): google.maps.LatLngBounds | null {
    if (!lois.length) return null;

    const bounds = new google.maps.LatLngBounds();

    for (const loi of lois) {
      loi?.geometry?.extendBounds(bounds);
    }

    return bounds;
  }

  async addPoint(
    _lat: number,
    _lng: number,
    _jobId: string
  ): Promise<LocationOfInterest | null> {
    throw new Error('Adding LOIs via web app not yet supported');
  }

  async updatePoint(_loi: LocationOfInterest): Promise<void> {
    throw new Error('Editing LOIs via web app not yet supported');
  }
}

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

import {
  AfterViewInit,
  ChangeDetectorRef,
  Component,
  Input,
  NgZone,
  OnChanges,
  OnDestroy,
  ViewChild,
  input,
} from '@angular/core';
import { toObservable } from '@angular/core/rxjs-interop';
import { GoogleMap } from '@angular/google-maps';
import { Map as ImmutableMap, List } from 'immutable';
import {
  BehaviorSubject,
  Observable,
  Subscription,
  combineLatest,
  of,
} from 'rxjs';
import { filter, map, switchMap } from 'rxjs/operators';

import { numberGeometries } from 'app/components/main-page/secondary-side-panel/submission-panel/result-display';
import { Coordinate } from 'app/models/geometry/coordinate';
import { Geometry, GeometryType } from 'app/models/geometry/geometry';
import { MultiPolygon } from 'app/models/geometry/multi-polygon';
import { Point } from 'app/models/geometry/point';
import { Polygon } from 'app/models/geometry/polygon';
import { Job } from 'app/models/job.model';
import { LocationOfInterest } from 'app/models/loi.model';
import { Submission } from 'app/models/submission/submission.model';
import { Survey } from 'app/models/survey.model';
import { TaskType } from 'app/models/task/task.model';
import {
  DrawingToolsService,
  EditMode,
} from 'app/services/drawing-tools/drawing-tools.service';
import { GroundPinService } from 'app/services/ground-pin/ground-pin.service';
import { LocationOfInterestService } from 'app/services/loi/loi.service';
import { NavigationService } from 'app/services/navigation/navigation.service';
import { SubmissionService } from 'app/services/submission/submission.service';
import { createClusterBubbleElement } from './cluster-bubble';
import {
  CLUSTERING_ZOOM_THRESHOLD,
  Extent,
  LoiBubble,
  LoiClusterIndex,
  expandExtent,
  isClusterMode,
} from './loi-cluster-index';

// To make ESLint happy:
/*global google*/

/**
 * Zoom level LOIs are brought to when selected. It is the first level at which
 * LOIs are drawn as themselves rather than as bubbles, so the selected LOI is
 * never hidden inside one.
 */
const zoomedInLevel = CLUSTERING_ZOOM_THRESHOLD;
/** What is shown while the map has not told its viewport yet. */
const WORLD: Extent = { west: -180, south: -90, east: 180, north: 90 };
/** Bubbles slightly outside the viewport are drawn too, as they reach into it. */
const BUBBLE_VIEWPORT_PADDING = 0.1;
/**
 * LOIs are drawn when they come within this share of the viewport size of it,
 * and dropped only when they are farther than `KEEP_PADDING`. The gap keeps a
 * LOI from being created and removed again as the map is nudged back and forth.
 */
const DRAW_PADDING = 0.5;
const KEEP_PADDING = 1.5;
/** Space between the viewport and the LOIs of a bubble when zooming to them. */
const BUBBLE_FIT_PADDING_PX = 50;
// Same as ground-android: 2dp outline, doubled when selected, at every zoom.
const normalPolygonStrokeWeight = 2;
const enlargedPolygonStrokeWeight = 4;

@Component({
  selector: 'ground-map',
  templateUrl: './map.component.html',
  styleUrls: ['./map.component.scss'],
  standalone: false,
})
export class MapComponent implements AfterViewInit, OnChanges, OnDestroy {
  private subscription: Subscription = new Subscription();
  activeSurvey = input<Survey>();
  lois = input<List<LocationOfInterest>>(List());
  private selectedJob$: BehaviorSubject<Job | undefined> = new BehaviorSubject<
    Job | undefined
  >(undefined);
  lois$: Observable<List<LocationOfInterest>>;
  loisMap: ImmutableMap<string, LocationOfInterest> = ImmutableMap();
  private survey?: Survey;
  /** Groups LOIs into bubbles while zoomed out. */
  private clusterIndex = new LoiClusterIndex();
  private bubbleMarkers = new Map<
    string,
    google.maps.marker.AdvancedMarkerElement
  >();
  /**
   * Ids of the LOIs that currently have a marker or polygon on the map. LOIs
   * are drawn only while zoomed in and in view, so this is a small part of them.
   */
  private loiObjectIds = new Set<string>();
  private editModeActive = false;
  activeSurvey$: Observable<Survey>;
  private initialMapOptions: google.maps.MapOptions = {
    center: new google.maps.LatLng(40.767716, -73.971714),
    zoom: 3,
    fullscreenControl: false,
    mapTypeControl: true,
    streetViewControl: false,
    mapTypeId: google.maps.MapTypeId.HYBRID,
    mapId: 'ground-map', // Need to set to use AdvancedMarkerElement
  };
  private selectedLocationOfInterestId: string | null = null;
  private selectedSubmissionTaskId: string | null = null;
  markers: Map<string, google.maps.marker.AdvancedMarkerElement> = new Map<
    string,
    google.maps.marker.AdvancedMarkerElement
  >();
  polygons: Map<string, google.maps.Polygon[]> = new Map<
    string,
    google.maps.Polygon[]
  >();
  private crosshairCursorMapOptions: google.maps.MapOptions = {
    draggableCursor: 'crosshair',
  };
  private defaultCursorMapOptions: google.maps.MapOptions = {
    draggableCursor: '',
  };
  mapOptions: google.maps.MapOptions = this.initialMapOptions;
  showRepositionConfirmDialog = false;
  newLocationOfInterestToReposition?: LocationOfInterest;
  oldLatLng?: google.maps.LatLng;
  newLatLng?: google.maps.LatLng;
  markerToReposition?: google.maps.marker.AdvancedMarkerElement;
  disableMapClicks = false;
  lastFitSurveyId = '';
  lastFitJobId = '';
  submission: Submission | null = null;
  showSubmissionGeometry = false;

  readonly DEFAULT_MARKER_COLOR = '#000000';

  @ViewChild(GoogleMap) map!: GoogleMap;

  @Input() shouldEnableDrawingTools = false;
  @Input() showPredefinedLoisOnly = false;
  @Input() selectedJob: Job | undefined = undefined;

  constructor(
    private drawingToolsService: DrawingToolsService,
    private loiService: LocationOfInterestService,
    private navigationService: NavigationService,
    private groundPinService: GroundPinService,
    private submissionService: SubmissionService,
    private zone: NgZone,
    private changeDetectorRef: ChangeDetectorRef
  ) {
    this.lois$ = toObservable(this.lois);
    this.activeSurvey$ = toObservable(this.activeSurvey).pipe(
      filter(s => !!s),
      map(s => s as Survey)
    );
  }

  ngOnChanges() {
    this.selectedJob$.next(this.selectedJob);
  }

  ngAfterViewInit() {
    this.subscription.add(
      combineLatest([
        this.activeSurvey$,
        this.lois$,
        this.navigationService.getLocationOfInterestId$(),
        this.navigationService.getTaskId$(),
        this.selectedJob$,
      ]).subscribe(
        ([survey, lois, locationOfInterestId, taskId, selectedJob]) => {
          const loisMap = this.getLoiMap(lois, selectedJob);
          const loiIdsToRemove = this.getLoiIdsToRemove(loisMap);
          const loisToAdd = this.getLoiIdsToAdd(loisMap);
          const surveyChanged = this.survey !== survey;
          this.survey = survey;
          this.loisMap = loisMap;

          this.removeDeletedLocationsOfInterest(new Set(loiIdsToRemove));
          if (loiIdsToRemove.size || loisToAdd.size || surveyChanged) {
            this.reloadClusterIndex(survey);
          }
          if (
            this.lastFitSurveyId !== survey.id ||
            this.lastFitJobId !== (selectedJob?.id ?? '')
          ) {
            this.fitMapToLocationsOfInterest(List(this.loisMap.values()));
            this.lastFitSurveyId = survey.id;
            this.lastFitJobId = selectedJob?.id ?? '';
          }
          this.ensureLoiObjects(survey, locationOfInterestId);
          this.selectLocationOfInterest(locationOfInterestId);
          this.selectSubmissionTask(taskId);
          this.render();
        }
      )
    );

    // Redraw whenever the map comes to rest after a pan or zoom.
    this.subscription.add(this.map.idle.subscribe(() => this.render()));

    if (this.shouldEnableDrawingTools) {
      this.subscription.add(
        this.drawingToolsService
          .getEditMode$()
          .subscribe(editMode => this.onEditModeChange(editMode))
      );
    }

    this.subscription.add(
      combineLatest([
        this.activeSurvey$,
        this.lois$,
        this.navigationService.getLocationOfInterestId$(),
        this.navigationService.getSubmissionId$(),
      ])
        .pipe(
          switchMap(([survey, lois, loiId, submissionId]) => {
            const loi = lois?.find(l => l.id === loiId);
            if (survey && loi && submissionId) {
              return this.submissionService.getSubmission$(
                survey,
                loi,
                submissionId
              );
            }
            return of(null);
          })
        )
        .subscribe(submission => {
          this.showSubmissionGeometry = !!submission;
          if (submission instanceof Submission) {
            this.submission = submission;
            this.removeSubmissionResultsOnMap();
            if (this.showSubmissionGeometry) {
              this.addSubmissionResultsOnMap();
            }
          }
          this.cancelReposition();
        })
    );
  }

  /**
   * Gets map of LOIs for the selected job
   * @param lois List of all locations of interest
   * @param selectedJob Currently selected Job
   * @returns Map of loi ids to loi objects
   */
  private getLoiMap(
    lois: List<LocationOfInterest>,
    selectedJob: Job | undefined
  ): ImmutableMap<string, LocationOfInterest> {
    return ImmutableMap(
      lois
        .filter(loi => (this.showPredefinedLoisOnly ? loi.predefined : true))
        .filter(
          loi => selectedJob === undefined || loi.jobId === selectedJob.id
        )
        .map(loi => [loi.id, loi])
    );
  }

  /**
   * Gets list of loi ids to remove from the map
   * @param loisMap Map of loi ids to loi objects
   * @returns List of loi ids to remove
   */
  private getLoiIdsToRemove(
    loisMap: ImmutableMap<string, LocationOfInterest>
  ): List<string> {
    return this.loisMap
      .filter(
        (value, key) =>
          !(
            loisMap.has(key) &&
            this.isLocationOfInterestEqual(loisMap.get(key)!, value)
          )
      )
      .keySeq()
      .toList();
  }

  /**
   * Gets list of loi ids to add to the map
   * @param loisMap Map of loi ids to loi objects
   * @returns List of loi ids to add
   */
  private getLoiIdsToAdd(loisMap: ImmutableMap<string, LocationOfInterest>) {
    return loisMap
      .filter(
        (value, key) =>
          !(
            this.loisMap.has(key) &&
            this.isLocationOfInterestEqual(this.loisMap.get(key)!, value)
          )
      )
      .toList();
  }

  /**
   * Add submission geometry based task results to existing map
   */
  addSubmissionResultsOnMap() {
    if (!this.submission) return;
    const geometryNumbers = numberGeometries(this.submission);
    this.submission.job?.tasks?.forEach(task => {
      if (
        task.type === TaskType.DRAW_AREA ||
        task.type === TaskType.DROP_PIN ||
        task.type === TaskType.CAPTURE_LOCATION
      ) {
        const taskResult = this.submission?.data.get(task.id);
        const geometryType = (taskResult?.value as Geometry)?.geometryType;
        if (geometryType === GeometryType.POINT) {
          const marker = this.addSubmissionMarkerToMap(
            this.submission!.loiId!,
            this.submission!.id!,
            task.id,
            taskResult!.value as Point,
            this.submission?.job?.color,
            geometryNumbers.get(task.id)?.toString()
          );
          this.markers.set(task.id, marker);
        } else if (geometryType === GeometryType.POLYGON) {
          const polygon = this.addSubmissionPolygonToMap(
            this.submission!.loiId!,
            this.submission!.id!,
            task.id,
            taskResult!.value as Polygon,
            this.submission?.job?.color
          );
          this.polygons.set(task.id, [polygon]);
        }
      }
    });
  }

  /**
   * Remove submission geometry based task results from existing map
   */
  removeSubmissionResultsOnMap() {
    const idsToRemove = new Set<string>();
    this.submission?.job?.tasks?.forEach(task => {
      if (
        task.type === TaskType.DRAW_AREA ||
        task.type === TaskType.DROP_PIN ||
        task.type === TaskType.CAPTURE_LOCATION
      ) {
        idsToRemove.add(task.id);
      }
    });
    this.removeDeletedLocationsOfInterest(idsToRemove);
  }

  ngOnDestroy() {
    this.subscription.unsubscribe();
  }

  async onMapClick(
    event: google.maps.MapMouseEvent | google.maps.IconMouseEvent
  ) {
    if (this.disableMapClicks) {
      return;
    }
    const editMode = this.shouldEnableDrawingTools
      ? this.drawingToolsService.getEditMode$().getValue()
      : EditMode.None;
    const selectedJobId = this.drawingToolsService.getSelectedJobId();
    switch (editMode) {
      case EditMode.AddPoint: {
        if (!selectedJobId) {
          return;
        }
        this.drawingToolsService.setEditMode(EditMode.None);
        const newLocationOfInterest = await this.loiService.addPoint(
          event.latLng!.lat(),
          event.latLng!.lng(),
          selectedJobId
        );
        if (newLocationOfInterest) {
          this.navigationService.selectLocationOfInterest(
            this.lastFitSurveyId,
            newLocationOfInterest.id
          );
        }
        return;
      }
      case EditMode.AddPolygon:
        // TODO: Implement adding polygon.
        return;
      case EditMode.None:
      default:
        this.navigationService.clearLocationOfInterestId();
        return;
    }
  }

  private isLocationOfInterestEqual(
    a: LocationOfInterest,
    b: LocationOfInterest
  ): boolean {
    return a.equals(b);
  }

  /**
   * Remove deleted lois to map. The LOIs that were displayed on
   * the map but not in the `newLocationsOfInterest` are considered as deleted.
   */
  private removeDeletedLocationsOfInterest(idsToRemove: ReadonlySet<string>) {
    this.removeDeletedMarkers(idsToRemove);
    this.removeDeletedPolygons(idsToRemove);
    idsToRemove.forEach(id => this.loiObjectIds.delete(id));
  }

  private removeDeletedMarkers(idsToRemove: ReadonlySet<string>) {
    for (const id of this.markers.keys()) {
      if (idsToRemove.has(id)) {
        this.markers.get(id)!.map = null;
        this.markers.delete(id);
      }
    }
  }

  private removeDeletedPolygons(idsToRemove: ReadonlySet<string>) {
    for (const id of this.polygons.keys()) {
      if (idsToRemove.has(id)) {
        for (const polygon of this.polygons.get(id)!) {
          polygon.setMap(null);
        }
        this.polygons.delete(id);
      }
    }
  }

  /**
   * Returns false for LOIs that are not shown on the map: those whose job has
   * been removed.
   */
  private isDrawable(survey: Survey, loi: LocationOfInterest): boolean {
    return this.showPredefinedLoisOnly || !!survey.getJob(loi.jobId);
  }

  /**
   * Draws the LOI as a marker or as polygons, with the color of its job.
   */
  private createLoiObjects(survey: Survey, loi: LocationOfInterest) {
    if (!this.isDrawable(survey, loi)) {
      // Ignore lois whose job has been removed.
      console.debug(`Ignoring loi ${loi.id} with missing job ${loi.jobId}`);
      return;
    }
    const color = this.showPredefinedLoisOnly
      ? this.selectedJob?.color
      : survey.getJob(loi.jobId)?.color;
    const jobName = this.showPredefinedLoisOnly
      ? this.selectedJob?.name
      : survey.getJob(loi.jobId)?.name;

    if (loi.geometry instanceof Point) {
      const { id, jobId, geometry } = loi;
      const marker = this.addLocationOfInterestMarkerToMap(
        id,
        jobId,
        geometry,
        color
      );
      this.markers.set(id, marker);
    }
    if (loi.geometry instanceof Polygon) {
      const polygon = this.addLocationOfInterestPolygonToMap(
        loi.id,
        jobName,
        loi.geometry,
        color
      );
      this.polygons.set(loi.id, [polygon]);
    }
    if (loi.geometry instanceof MultiPolygon) {
      const geometry: MultiPolygon = loi.geometry;
      const polygons: google.maps.Polygon[] = [];
      for (const polygon of geometry.polygons) {
        polygons.push(
          this.addLocationOfInterestPolygonToMap(
            loi.id,
            jobName,
            polygon,
            color
          )
        );
      }
      this.polygons.set(loi.id, polygons);
    }
    this.loiObjectIds.add(loi.id);
  }

  /** Draws the LOI if it is not yet, e.g. because it is out of view. */
  private ensureLoiObjects(survey: Survey, loiId: string | null) {
    if (!loiId || this.loiObjectIds.has(loiId)) return;
    const loi = this.loisMap.get(loiId);
    if (loi) this.createLoiObjects(survey, loi);
  }

  /** Indexes the LOIs for clustering, and drops the bubbles of the old ones. */
  private reloadClusterIndex(survey: Survey) {
    this.clusterIndex.load(
      this.loisMap.valueSeq().filter(loi => this.isDrawable(survey, loi))
    );
    this.removeBubbles();
  }

  /**
   * Draws what the zoom level and the viewport call for. Zoomed out, LOIs are
   * bubbles, each standing for a group of them. Zoomed in, they are drawn as
   * themselves, but only the ones in view: creating a map object for every LOI
   * is what makes surveys with thousands of them slow.
   *
   * The selected LOI is drawn at any zoom level.
   */
  render() {
    const googleMap = this.map?.googleMap;
    const survey = this.survey;
    const zoom = googleMap?.getZoom();
    if (!googleMap || !survey || zoom === undefined) return;
    const viewport = this.getViewport();
    if (isClusterMode(zoom)) {
      this.renderBubbles(viewport ?? WORLD, zoom);
      this.removeLoiObjectsExceptSelected();
    } else {
      this.removeBubbles();
      // Until the map reports its viewport, nothing is known to be in view.
      if (viewport) this.renderLoiObjects(survey, viewport);
    }
  }

  private getViewport(): Extent | null {
    const bounds = this.map.googleMap?.getBounds();
    if (!bounds) return null;
    const { west, south, east, north } = bounds.toJSON();
    return { west, south, east, north };
  }

  private renderBubbles(viewport: Extent, zoom: number) {
    const bubbles = this.clusterIndex.getBubbles(
      expandExtent(viewport, BUBBLE_VIEWPORT_PADDING),
      zoom
    );
    const keys = new Set(bubbles.map(bubble => bubble.key));
    for (const [key, marker] of this.bubbleMarkers) {
      if (!keys.has(key)) {
        marker.map = null;
        this.bubbleMarkers.delete(key);
      }
    }
    for (const bubble of bubbles) {
      if (!this.bubbleMarkers.has(bubble.key)) {
        this.bubbleMarkers.set(bubble.key, this.addBubbleToMap(bubble));
      }
    }
  }

  private removeBubbles() {
    for (const marker of this.bubbleMarkers.values()) marker.map = null;
    this.bubbleMarkers.clear();
  }

  private addBubbleToMap(
    bubble: LoiBubble
  ): google.maps.marker.AdvancedMarkerElement {
    const marker = new google.maps.marker.AdvancedMarkerElement({
      map: this.map.googleMap,
      position: { lat: bubble.lat, lng: bubble.lng },
      content: createClusterBubbleElement(bubble.withData, bubble.total),
      gmpClickable: this.areBubblesClickable(),
    });
    marker.addEventListener('gmp-click', () => this.onBubbleClick(bubble));
    return marker;
  }

  /**
   * Bubbles can't be clicked while a drawing tool is in use or a marker is
   * being repositioned, as with the markers of single LOIs: a click on the map
   * is meant for the tool, not for the bubble underneath.
   */
  private areBubblesClickable(): boolean {
    return !this.disableMapClicks && !this.editModeActive;
  }

  /** Zooms to the LOIs of the bubble. */
  private onBubbleClick(bubble: LoiBubble) {
    const googleMap = this.map.googleMap;
    const extent = this.clusterIndex.getBubbleExtent(bubble);
    if (!googleMap || !extent) return;
    const { west, south, east, north } = extent;
    if (west === east && south === north) {
      // A lone point: fitting the map to it would zoom in as far as it goes.
      googleMap.panTo({ lat: south, lng: west });
      googleMap.setZoom(zoomedInLevel);
      return;
    }
    googleMap.fitBounds(extent, BUBBLE_FIT_PADDING_PX);
  }

  private renderLoiObjects(survey: Survey, viewport: Extent) {
    const keep = new Set(
      this.clusterIndex.getLoiIdsIntersecting(
        expandExtent(viewport, KEEP_PADDING)
      )
    );
    if (this.selectedLocationOfInterestId) {
      keep.add(this.selectedLocationOfInterestId);
    }
    this.removeLoiObjects(id => !keep.has(id));

    const ids = this.clusterIndex.getLoiIdsIntersecting(
      expandExtent(viewport, DRAW_PADDING)
    );
    for (const id of ids) {
      if (this.loiObjectIds.has(id)) continue;
      const loi = this.loisMap.get(id);
      if (loi) this.createLoiObjects(survey, loi);
    }
  }

  private removeLoiObjectsExceptSelected() {
    this.removeLoiObjects(id => id !== this.selectedLocationOfInterestId);
  }

  /** Removes the map objects of the drawn LOIs that match `shouldRemove`. */
  private removeLoiObjects(shouldRemove: (id: string) => boolean) {
    const ids = new Set<string>();
    for (const id of this.loiObjectIds) {
      if (shouldRemove(id)) ids.add(id);
    }
    if (ids.size) this.removeDeletedLocationsOfInterest(ids);
  }

  private fitMapToLocationsOfInterest(lois: List<LocationOfInterest>) {
    const bounds = LocationOfInterestService.getLatLngBoundsFromLois(
      lois.toArray()
    );
    if (bounds) {
      this.map.fitBounds(bounds);
    }
  }

  /**
   * Adds new marker to existing map
   */
  private addMarkerToMap(
    id: string,
    geometry: Point,
    color: string | undefined = this.DEFAULT_MARKER_COLOR,
    markerText?: string | undefined
  ): google.maps.marker.AdvancedMarkerElement {
    const { y: latitude, x: longitude } = geometry.coord;

    const options: google.maps.marker.AdvancedMarkerElementOptions = {
      map: this.map.googleMap,
      position: new google.maps.LatLng(latitude, longitude),
      content: this.groundPinService.createPinElement(color, markerText),
      title: id,
      gmpClickable: !this.disableMapClicks && !this.editModeActive,
    };

    return new google.maps.marker.AdvancedMarkerElement(options);
  }

  /**
   * Adds new marker that represents a location of interest to existing map
   */
  private addLocationOfInterestMarkerToMap(
    loiId: string,
    jobId: string,
    geometry: Point,
    color: string | undefined
  ): google.maps.marker.AdvancedMarkerElement {
    const marker = this.addMarkerToMap(loiId, geometry, color);
    marker.addEventListener('gmp-click', () =>
      this.onLocationOfInterestMarkerClick(loiId)
    );
    if (this.shouldEnableDrawingTools) {
      marker.addEventListener('gmp-dragstart', () =>
        this.onMarkerDragStart(marker)
      );
      marker.addEventListener('gmp-dragend', () =>
        this.onMarkerDragEnd(marker, loiId, jobId)
      );
    }
    return marker;
  }

  /**
   * Adds new marker that represents a geometry based task submission to existing map
   */
  private addSubmissionMarkerToMap(
    loiId: string,
    submissionId: string,
    taskId: string,
    geometry: Point,
    color: string | undefined,
    markerText: string | undefined
  ): google.maps.marker.AdvancedMarkerElement {
    const marker = this.addMarkerToMap(taskId, geometry, color, markerText);
    marker.addEventListener('gmp-click', () =>
      this.onSubmissionGeometryClick(loiId, submissionId, taskId)
    );
    return marker;
  }

  private onLocationOfInterestMarkerClick(loiId: string) {
    if (this.disableMapClicks) {
      return;
    }
    this.navigationService.selectLocationOfInterest(
      this.lastFitSurveyId,
      loiId
    );
  }

  private onSubmissionGeometryClick(
    loiId: string,
    submissionId: string,
    taskId: string
  ) {
    if (this.disableMapClicks) {
      return;
    }
    this.navigationService.showSubmissionDetailWithHighlightedTask(
      this.lastFitSurveyId,
      loiId,
      submissionId,
      taskId
    );
  }

  /**
   * Returns the position of a marker, or undefined if it has none. The 'gmp-'
   * drag events carry no coordinates: the marker moves itself, so its position
   * is read from it.
   */
  private getMarkerLatLng(
    marker: google.maps.marker.AdvancedMarkerElement
  ): google.maps.LatLng | undefined {
    const position = marker.position as
      | google.maps.LatLng
      | google.maps.LatLngLiteral
      | null
      | undefined;
    if (!position) return undefined;
    const lat =
      typeof position.lat === 'function' ? position.lat() : position.lat;
    const lng =
      typeof position.lng === 'function' ? position.lng() : position.lng;
    return new google.maps.LatLng(lat, lng);
  }

  private onMarkerDragStart(marker: google.maps.marker.AdvancedMarkerElement) {
    // TODO: Show confirm dialog and disable other components when entering reposition state.
    // Currently we are figuring out how should the UI trigger this state.
    this.showRepositionConfirmDialog = true;
    this.disableMapClicks = true;
    this.drawingToolsService.setDisabled(true);
    this.markerToReposition = marker;
    this.oldLatLng = this.getMarkerLatLng(marker);
    this.changeDetectorRef.detectChanges();
  }

  private onMarkerDragEnd(
    marker: google.maps.marker.AdvancedMarkerElement,
    id: string,
    jobId: string
  ) {
    const newLatLng = this.getMarkerLatLng(marker);
    if (!newLatLng) {
      // Nothing to save: close the reposition instead of leaving it half done.
      this.resetReposition();
      return;
    }
    this.newLatLng = newLatLng;

    this.newLocationOfInterestToReposition = new LocationOfInterest(
      id,
      jobId,
      new Point(new Coordinate(newLatLng.lng(), newLatLng.lat())),
      ImmutableMap<string, string | number>()
    );
  }
  private panAndZoom(
    position:
      | google.maps.LatLng
      | google.maps.LatLngLiteral
      | google.maps.LatLngAltitudeLiteral
      | null
      | undefined
  ) {
    if (!position) {
      return;
    }
    this.map.panTo(position);
    if (this.map.getZoom()! < zoomedInLevel) {
      this.map.googleMap?.setZoom(zoomedInLevel);
    }
  }

  private onEditModeChange(editMode: EditMode) {
    this.editModeActive = editMode !== EditMode.None;
    if (editMode !== EditMode.None) {
      this.navigationService.clearLocationOfInterestId();
      for (const marker of this.markers) {
        marker[1].gmpClickable = false;
      }
    } else {
      for (const marker of this.markers) {
        marker[1].gmpClickable = true;
      }
    }
    for (const bubble of this.bubbleMarkers.values()) {
      bubble.gmpClickable = this.areBubblesClickable();
    }
    this.mapOptions =
      editMode === EditMode.AddPoint
        ? this.crosshairCursorMapOptions
        : this.defaultCursorMapOptions;
  }

  /**
   * Selecting LOI enlarges the marker or border of the polygon(s),
   * pans and zooms to the marker/polygon(s). Selecting null is considered
   * as deselecting which will change the selected back to normal size.
   */
  private selectLocationOfInterest(locationOfInterestId: string | null) {
    if (locationOfInterestId === this.selectedLocationOfInterestId) {
      return;
    }
    this.unselectMarker();
    this.selectMarker(locationOfInterestId);
    this.unselectPolygons();
    this.selectPolygons(locationOfInterestId);
    this.selectedLocationOfInterestId = locationOfInterestId;
  }

  private selectSubmissionTask(taskId: string | null) {
    if (!taskId) return;

    if (taskId === this.selectedSubmissionTaskId) {
      return;
    }
    this.selectedSubmissionTaskId = taskId;

    // Pan to submission marker on the map if selected
    const marker = this.markers.get(taskId!);
    if (!marker) return;
    this.panAndZoom(marker.position);
  }

  private selectMarker(locationOfInterestId: string | null) {
    if (!locationOfInterestId) return;

    const marker = this.markers.get(locationOfInterestId);

    if (!marker) return;

    marker.gmpDraggable = this.shouldEnableDrawingTools;

    this.panAndZoom(marker.position);
  }

  private unselectMarker() {
    if (!this.selectedLocationOfInterestId) return;

    const selectedMarker = this.markers.get(this.selectedLocationOfInterestId);

    if (!selectedMarker) return;

    selectedMarker.gmpDraggable = false;
  }

  private selectPolygons(locationOfInterestId: string | null) {
    if (!locationOfInterestId) return;

    const polygons = this.polygons.get(locationOfInterestId);

    polygons?.forEach(polygon =>
      polygon.setOptions({ strokeWeight: enlargedPolygonStrokeWeight })
    );

    this.fitMapToLocationsOfInterest(
      this.getLoisByIds(List([locationOfInterestId]))
    );
  }

  private unselectPolygons() {
    if (!this.selectedLocationOfInterestId) return;

    const selectedPolygons = this.polygons.get(
      this.selectedLocationOfInterestId
    );

    selectedPolygons?.forEach(polygon =>
      polygon.setOptions({
        strokeWeight: normalPolygonStrokeWeight,
      })
    );
  }

  /**
   * Adds new polygon to existing map
   */
  private addPolygonToMap(
    polygonModel: Polygon,
    color: string | undefined
  ): google.maps.Polygon {
    const linearRings = [polygonModel.shell, ...polygonModel.holes];
    const paths = linearRings.map(linearRing =>
      linearRing.points
        .map(
          ({ x, y }: { x: number; y: number }) => new google.maps.LatLng(y, x)
        )
        .toArray()
    );
    return new google.maps.Polygon({
      paths: paths,
      clickable: true,
      strokeColor: color,
      strokeOpacity: 1,
      strokeWeight: normalPolygonStrokeWeight,
      fillOpacity: 0,
      map: this.map.googleMap,
    });
  }

  /**
   * Adds new polygon that represents a location of interest to existing map
   */
  private addLocationOfInterestPolygonToMap(
    loiId: string,
    jobName: string | undefined,
    polygonModel: Polygon,
    color: string | undefined
  ): google.maps.Polygon {
    const polygon = this.addPolygonToMap(polygonModel, color);
    polygon.set('id', loiId);
    polygon.set('color', color);
    polygon.set('jobName', jobName);
    polygon.addListener('click', (event: google.maps.PolyMouseEvent) => {
      this.onLocationOfInterestPolygonClick(event);
    });
    return polygon;
  }

  /**
   * Adds new polygon that represents a geometry based task submission to existing map
   */
  private addSubmissionPolygonToMap(
    loiId: string,
    submissionId: string,
    taskId: string,
    polygonModel: Polygon,
    color: string | undefined
  ): google.maps.Polygon {
    const polygon = this.addPolygonToMap(polygonModel, color);
    polygon.set('id', taskId);
    polygon.set('color', color);
    polygon.addListener('click', () =>
      this.onSubmissionGeometryClick(loiId, submissionId, taskId)
    );
    return polygon;
  }

  private getIntersectingPolygons(
    latLng: google.maps.LatLng
  ): List<google.maps.Polygon> {
    return ImmutableMap(this.polygons)
      .toList()
      .flatMap((polygons: google.maps.Polygon[]) =>
        polygons.filter(p =>
          google.maps.geometry.poly.containsLocation(latLng, p)
        )
      );
  }

  private getLoisByIds(ids: List<string>): List<LocationOfInterest> {
    return ids.map(id => this.loisMap.get(id)!);
  }

  private onLocationOfInterestPolygonClick(event: google.maps.PolyMouseEvent) {
    if (this.disableMapClicks) {
      return;
    }

    const candidatePolygonsIds = this.getIntersectingPolygons(
      event.latLng!
    ).map(p => p.get('id'));

    const candidateLois = this.getLoisByIds(candidatePolygonsIds);

    const loi = LocationOfInterest.getSmallestByArea(candidateLois);

    this.zone.run(() => {
      if (loi)
        this.navigationService.selectLocationOfInterest(
          this.lastFitSurveyId,
          loi.id
        );
    });
  }

  onSaveRepositionClick() {
    this.markerToReposition!.position = this.newLatLng!;
    this.loiService.updatePoint(this.newLocationOfInterestToReposition!);
    this.resetReposition();
  }

  onCancelRepositionClick() {
    if (this.oldLatLng) this.markerToReposition!.position = this.oldLatLng;
    this.resetReposition();
  }

  private resetReposition() {
    this.showRepositionConfirmDialog = false;
    this.newLocationOfInterestToReposition = undefined;
    this.oldLatLng = undefined;
    this.newLatLng = undefined;
    this.markerToReposition = undefined;
    this.disableMapClicks = false;
    this.drawingToolsService.setDisabled(false);
  }

  private cancelReposition() {
    if (this.showRepositionConfirmDialog) {
      this.onCancelRepositionClick();
    }
  }
}

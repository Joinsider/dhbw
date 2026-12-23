// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { Component, computed, signal } from '@angular/core';
import {
  CHANGE_KINDS,
  ChangeKind,
  CHANGED_LECTURE,
  FIRST_HOUR,
  HOURS,
  Lecture,
  WEEK,
} from './week';

interface PlacedLecture extends Lecture {
  readonly column: number;
  readonly top: string;
  readonly height: string;
  readonly changed: boolean;
  readonly cancelled: boolean;
}

/** A small timetable that shows what the app reports when a lecture changes. */
@Component({
  selector: 'app-changes',
  templateUrl: './changes.html',
  styleUrl: './changes.scss',
})
export class Changes {
  protected readonly kinds = CHANGE_KINDS;
  protected readonly hours = Array.from({ length: HOURS }, (_, index) => FIRST_HOUR + index);
  protected readonly days = [
    $localize`:@@changes.mon:Mon`,
    $localize`:@@changes.tue:Tue`,
    $localize`:@@changes.wed:Wed`,
    $localize`:@@changes.thu:Thu`,
    $localize`:@@changes.fri:Fri`,
  ];

  protected readonly selected = signal<ChangeKind>(CHANGE_KINDS[0]);

  protected readonly lectures = computed<PlacedLecture[]>(() =>
    WEEK.map((lecture) => {
      const changed = lecture.id === CHANGED_LECTURE;
      const current = changed ? { ...lecture, ...this.selected().effect } : lecture;
      return {
        ...current,
        column: current.day,
        top: `${((current.start - FIRST_HOUR) / HOURS) * 100}%`,
        height: `${(1.5 / HOURS) * 100}%`,
        changed,
        cancelled: changed && this.selected().id === 'cancelled',
      };
    }),
  );
}

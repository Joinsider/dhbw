// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

export interface Lecture {
  readonly id: number;
  readonly name: string;
  readonly room: string;
  /** 0 is Monday. */
  readonly day: number;
  /** In hours, so 9.75 is 09:45. Every lecture lasts an hour and a half. */
  readonly start: number;
}

export interface ChangeKind {
  readonly id: 'moved' | 'room' | 'cancelled';
  readonly label: string;
  readonly effect: Partial<Pick<Lecture, 'day' | 'start' | 'room'>>;
  /** Worded like LectureNotificationTexts in the app. */
  readonly title: string;
  readonly body: string;
}

export const FIRST_HOUR = 8;
export const HOURS = 8;
export const CHANGED_LECTURE = 7;

export const WEEK: readonly Lecture[] = [
  { id: 1, name: 'PROG1', room: 'A1.01', day: 0, start: 8 },
  { id: 2, name: 'DBIS', room: 'C3.12', day: 0, start: 11.5 },
  { id: 3, name: 'SWENG', room: 'A2.15', day: 1, start: 8 },
  { id: 4, name: 'THEO', room: 'B1.03', day: 1, start: 13.5 },
  { id: 5, name: 'ALGO', room: 'C2.20', day: 2, start: 10 },
  { id: 6, name: 'NETZ', room: 'D2.11', day: 3, start: 8 },
  { id: CHANGED_LECTURE, name: 'MATH1', room: 'B2.05', day: 3, start: 9.75 },
  { id: 8, name: 'WEB', room: 'D1.08', day: 4, start: 8 },
];

export const CHANGE_KINDS: readonly [ChangeKind, ...ChangeKind[]] = [
  {
    id: 'moved',
    label: $localize`:@@changes.movedLabel:Moved`,
    effect: { day: 4, start: 13.5 },
    title: $localize`:@@changes.movedTitle:Moved: Mathematics 1`,
    body: $localize`:@@changes.movedBody:From 14/01, 09:45 to 15/01, 13:30`,
  },
  {
    id: 'room',
    label: $localize`:@@changes.roomLabel:New room`,
    effect: { room: 'A1.15' },
    title: $localize`:@@changes.roomTitle:Room change: Mathematics 1`,
    body: $localize`:@@changes.roomBody:14/01, 09:45: B2.05 → A1.15`,
  },
  {
    id: 'cancelled',
    label: $localize`:@@changes.cancelledLabel:Cancelled`,
    effect: {},
    title: $localize`:@@changes.cancelledTitle:Cancelled: Mathematics 1`,
    body: $localize`:@@changes.cancelledBody:On 14/01, 09:45`,
  },
];

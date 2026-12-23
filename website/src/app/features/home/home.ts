// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { Component, inject } from '@angular/core';
import { Seo } from '../../core/seo';
import { Changes } from './changes/changes';
import { Devices } from './devices/devices';
import { Downloads } from './downloads/downloads';
import { Hero } from './hero/hero';
import { Privacy } from './privacy/privacy';
import { Screens } from './screens/screens';

@Component({
  selector: 'app-home',
  imports: [Hero, Changes, Screens, Devices, Privacy, Downloads],
  template: `
    <app-hero />
    <app-changes />
    <app-screens />
    <app-devices />
    <app-privacy />
    <app-downloads />
  `,
})
export class Home {
  constructor() {
    inject(Seo).describeHome(
      $localize`:@@meta.title:Horb Studenten App: timetable, grades and canteen in one app`,
      $localize`:@@meta.description:Free, open source app for students in Horb. Timetable, grades and documents from Dualis plus the canteen menu, for Android, iPhone, iPad, Mac, Windows and Linux.`,
    );
  }
}

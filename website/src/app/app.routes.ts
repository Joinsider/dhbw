// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    title: $localize`:@@meta.title:Horb Studenten App: timetable, grades and canteen in one app`,
    loadComponent: () => import('./features/home/home').then((m) => m.Home),
  },
  {
    // Netlify serves the prerendered `404` page for every unknown address.
    path: '**',
    title: $localize`:@@notFound.title:Page not found`,
    loadComponent: () => import('./features/not-found/not-found').then((m) => m.NotFound),
  },
];

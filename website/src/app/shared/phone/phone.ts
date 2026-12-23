// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { NgOptimizedImage } from '@angular/common';
import { Component, computed, inject, input } from '@angular/core';
import { LanguageService } from '../../core/language';

export type Screen = 'timetable' | 'grades' | 'mensa' | 'documents';

/** A phone showing one screenshot of the app, in the language of the page. */
@Component({
  selector: 'app-phone',
  imports: [NgOptimizedImage],
  template: `
    <img
      [ngSrc]="source()"
      [alt]="alt()"
      [priority]="priority()"
      width="640"
      height="1428"
      disableOptimizedSrcset
    />
  `,
  styleUrl: './phone.scss',
})
export class Phone {
  private readonly language = inject(LanguageService);

  readonly screen = input.required<Screen>();
  readonly alt = input.required<string>();
  readonly priority = input(false);

  protected readonly source = computed(
    () => `screens/${this.language.current}/${this.screen()}.webp`,
  );
}

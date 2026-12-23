// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { Component, inject } from '@angular/core';
import { LanguageService } from '../../core/language';
import { Seo } from '../../core/seo';

@Component({
  selector: 'app-not-found',
  template: `
    <section class="wrap">
      <h1 class="headline">
        <span i18n="@@notFound.headline1">This page</span>
        <span i18n="@@notFound.headline2">is cancelled.</span>
      </h1>
      <p class="lead" i18n="@@notFound.text">There is nothing at this address.</p>
      <a class="button button-primary" [href]="home" i18n="@@notFound.home">Go to the start page</a>
    </section>
  `,
  styles: `
    section {
      padding-block: 6rem;
    }
    .lead {
      margin-block: 2rem;
    }
  `,
})
export class NotFound {
  private readonly language = inject(LanguageService);
  protected readonly home = this.language.pathOf(this.language.current);

  constructor() {
    inject(Seo).hideFromSearch();
  }
}

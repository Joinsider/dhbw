// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { DOCUMENT } from '@angular/common';
import { inject, Injectable } from '@angular/core';
import { Meta } from '@angular/platform-browser';
import { Language, LanguageService } from './language';

const ORIGIN = 'https://dhbw.joinside.de';

/** Writes the tags search engines and link previews read. Runs while prerendering. */
@Injectable({ providedIn: 'root' })
export class Seo {
  private readonly document = inject(DOCUMENT);
  private readonly meta = inject(Meta);
  private readonly language = inject(LanguageService);

  describeHome(title: string, description: string): void {
    const url = this.urlOf(this.language.current);
    this.meta.updateTag({ name: 'description', content: description });
    this.meta.updateTag({ property: 'og:type', content: 'website' });
    this.meta.updateTag({ property: 'og:title', content: title });
    this.meta.updateTag({ property: 'og:description', content: description });
    this.meta.updateTag({ property: 'og:url', content: url });
    this.meta.updateTag({
      property: 'og:image',
      content: `${ORIGIN}/og-${this.language.current}.png`,
    });
    this.meta.updateTag({ name: 'twitter:card', content: 'summary_large_image' });

    this.link('canonical', url);
    this.link('alternate', this.urlOf('en'), 'en');
    this.link('alternate', this.urlOf('de'), 'de');
    this.link('alternate', this.urlOf('en'), 'x-default');
  }

  hideFromSearch(): void {
    this.meta.updateTag({ name: 'robots', content: 'noindex' });
  }

  private urlOf(language: Language): string {
    return ORIGIN + this.language.pathOf(language);
  }

  private link(rel: string, href: string, hreflang?: string): void {
    const selector = `link[rel="${rel}"]` + (hreflang ? `[hreflang="${hreflang}"]` : '');
    const element =
      this.document.head.querySelector<HTMLLinkElement>(selector) ??
      this.document.head.appendChild(this.document.createElement('link'));
    element.setAttribute('rel', rel);
    element.setAttribute('href', href);
    if (hreflang) element.setAttribute('hreflang', hreflang);
  }
}

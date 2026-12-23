// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { DOCUMENT } from '@angular/common';
import { inject, Injectable, LOCALE_ID } from '@angular/core';

export type Language = 'en' | 'de';

/**
 * Each language is a build of its own: English at `/`, German at `/de/`. Changing the language
 * therefore loads another page rather than swapping strings.
 */
@Injectable({ providedIn: 'root' })
export class LanguageService {
  private readonly document = inject(DOCUMENT);

  readonly current: Language = inject(LOCALE_ID).startsWith('de') ? 'de' : 'en';

  pathOf(language: Language): string {
    return language === 'de' ? '/de/' : '/';
  }

  /** Tells Netlify to stop redirecting by browser language; see `netlify.toml`. */
  remember(language: Language): void {
    this.document.cookie = `nf_lang=${language}; Path=/; Max-Age=31536000; SameSite=Lax; Secure`;
  }
}

// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { TestBed } from '@angular/core/testing';
import { RELEASE } from '../../../core/release';
import { Downloads } from './downloads';

describe('Downloads', () => {
  it('links every store and every file of the release', async () => {
    const fixture = TestBed.createComponent(Downloads);
    await fixture.whenStable();
    const links = [...(fixture.nativeElement as HTMLElement).querySelectorAll('a')].map(
      (link) => link.href,
    );

    for (const file of Object.values(RELEASE.files)) expect(links).toContain(file);
    for (const host of [
      'play.google.com',
      'apt.izzysoft.de',
      'apps.apple.com',
      'apps.microsoft.com',
      'aur.archlinux.org',
    ]) {
      expect(links.some((link) => new URL(link).host === host)).toBe(true);
    }
  });
});

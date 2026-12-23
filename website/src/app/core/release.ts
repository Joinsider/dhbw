// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import data from './release.json';

export interface Release {
  readonly version: string;
  readonly publishedAt: string;
  readonly files: Readonly<Record<'apk' | 'dmg' | 'msi' | 'deb', string>>;
}

/** The release the page was built for; `npm run release:update` refreshes it before a build. */
export const RELEASE: Release = data;

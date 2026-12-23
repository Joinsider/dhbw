// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

const REPOSITORY = 'https://github.com/Joinsider/dhbw';

export const LINKS = {
  repository: REPOSITORY,
  issues: `${REPOSITORY}/issues`,
  releases: `${REPOSITORY}/releases`,
  security: `${REPOSITORY}/blob/main/SECURITY.md`,
  verification: `${REPOSITORY}/blob/main/documentation/release-verification.md`,
  license: `${REPOSITORY}/blob/main/LICENSE`,
  privacy: 'https://www.datenschutz.dhbw.joinside.de',
  googlePlay: 'https://play.google.com/store/apps/details?id=de.fampopprol.dhbwhorb',
  izzyOnDroid: 'https://apt.izzysoft.de/fdroid/index/apk/de.fampopprol.dhbwhorb',
  appStore: 'https://apps.apple.com/de/app/id6775451278',
  microsoftStore: 'https://apps.microsoft.com/detail/9pl3rffqhmqb',
  aur: 'https://aur.archlinux.org/packages/horb-studenten-app-git',
} as const;

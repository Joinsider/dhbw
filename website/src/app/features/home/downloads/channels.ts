// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { LINKS } from '../../../core/links';
import { RELEASE } from '../../../core/release';
import { IconName } from '../../../shared/icon/icon-paths';

export interface Channel {
  readonly label: string;
  readonly href: string;
}

export interface CommandBlock {
  readonly intro: string;
  readonly text: string;
}

export interface PlatformDownloads {
  readonly id: string;
  readonly name: string;
  readonly icon: IconName;
  readonly requirement: string;
  /** The recommended one comes first. */
  readonly channels: readonly [Channel, ...Channel[]];
  readonly commands?: readonly CommandBlock[];
  readonly note?: string;
}

const APT_REPOSITORY = 'https://joinsider.github.io/dhbw';
const APT_KEYRING = '/usr/share/keyrings/horb-studenten-app.gpg';

export const PLATFORM_DOWNLOADS: readonly PlatformDownloads[] = [
  {
    id: 'android',
    name: 'Android',
    icon: 'android',
    requirement: $localize`:@@downloads.androidNeeds:Android 7 or later`,
    channels: [
      { label: 'Google Play', href: LINKS.googlePlay },
      { label: 'IzzyOnDroid', href: LINKS.izzyOnDroid },
      { label: 'APK', href: RELEASE.files.apk },
    ],
  },
  {
    id: 'ios',
    name: $localize`:@@downloads.iosName:iPhone and iPad`,
    icon: 'apple',
    requirement: $localize`:@@downloads.iosNeeds:iOS or iPadOS 26 or later`,
    channels: [{ label: 'App Store', href: LINKS.appStore }],
  },
  {
    id: 'mac',
    name: 'Mac',
    icon: 'apple',
    requirement: $localize`:@@downloads.macNeeds:macOS 15.6 or later, Apple Silicon`,
    channels: [
      { label: 'Mac App Store', href: LINKS.appStore },
      { label: 'DMG', href: RELEASE.files.dmg },
    ],
    commands: [
      {
        intro: $localize`:@@downloads.brew:With Homebrew`,
        text: 'brew install --cask joinsider/apps/horb-studenten-app',
      },
    ],
  },
  {
    id: 'windows',
    name: 'Windows',
    icon: 'windows',
    requirement: $localize`:@@downloads.windowsNeeds:Windows 10 or later, 64-bit`,
    channels: [
      { label: 'Microsoft Store', href: LINKS.microsoftStore },
      { label: 'MSI', href: RELEASE.files.msi },
    ],
    note: $localize`:@@downloads.windowsNote:We recommend the Store version: only there does Windows keep other apps away from your stored password.`,
  },
  {
    id: 'debian',
    name: $localize`:@@downloads.debianName:Debian and Ubuntu`,
    icon: 'debian',
    requirement: $localize`:@@downloads.debianNeeds:Debian 13, Ubuntu 24.04 or later, amd64`,
    channels: [{ label: 'DEB', href: RELEASE.files.deb }],
    commands: [
      {
        intro: $localize`:@@downloads.apt:From the APT repository, updated together with your system`,
        text: [
          `wget -O- ${APT_REPOSITORY}/pubkey.gpg | sudo gpg --dearmor -o ${APT_KEYRING}`,
          `echo "deb [arch=amd64 signed-by=${APT_KEYRING}] ${APT_REPOSITORY} stable main" | sudo tee /etc/apt/sources.list.d/horb-studenten-app.list`,
          'sudo apt update && sudo apt install horb-studenten-app',
        ].join('\n'),
      },
    ],
  },
  {
    id: 'arch',
    name: 'Arch Linux',
    icon: 'arch',
    requirement: $localize`:@@downloads.archNeeds:Builds the current source, needs JDK 21`,
    channels: [{ label: 'AUR', href: LINKS.aur }],
    commands: [
      {
        intro: $localize`:@@downloads.aur:From the AUR`,
        text: 'yay -S horb-studenten-app-git',
      },
      {
        intro: $localize`:@@downloads.pkgbuild:Without the AUR, from the PKGBUILD in the repository`,
        text: 'git clone https://github.com/Joinsider/dhbw.git\ncd dhbw/packaging/aur && makepkg -si',
      },
    ],
  },
];

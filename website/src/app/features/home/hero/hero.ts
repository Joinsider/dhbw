// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { DatePipe } from '@angular/common';
import { afterNextRender, Component, computed, inject, signal } from '@angular/core';
import { LanguageService } from '../../../core/language';
import { LINKS } from '../../../core/links';
import { detectPlatform, DevicePlatform } from '../../../core/platform';
import { RELEASE } from '../../../core/release';
import { Icon } from '../../../shared/icon/icon';
import { Phone } from '../../../shared/phone/phone';

interface PrimaryDownload {
  readonly label: string;
  readonly href: string;
}

@Component({
  selector: 'app-hero',
  imports: [DatePipe, Icon, Phone],
  templateUrl: './hero.html',
  styleUrl: './hero.scss',
})
export class Hero {
  private readonly language = inject(LanguageService);
  private readonly platform = signal<DevicePlatform | null>(null);
  private readonly downloads = `${this.language.pathOf(this.language.current)}#download`;

  protected readonly links = LINKS;
  protected readonly release = RELEASE;
  protected readonly primary = computed(() => this.downloadFor(this.platform()));

  constructor() {
    // The prerendered page cannot know the device, so the button starts out neutral.
    afterNextRender(() =>
      this.platform.set(detectPlatform(navigator.userAgent, navigator.maxTouchPoints)),
    );
  }

  private downloadFor(platform: DevicePlatform | null): PrimaryDownload {
    switch (platform) {
      case 'android':
        return { label: $localize`:@@hero.android:Get it for Android`, href: LINKS.googlePlay };
      case 'ios':
        return { label: $localize`:@@hero.ios:Get it for iPhone and iPad`, href: LINKS.appStore };
      case 'mac':
        return { label: $localize`:@@hero.mac:Get it for Mac`, href: LINKS.appStore };
      case 'windows':
        return { label: $localize`:@@hero.windows:Get it for Windows`, href: LINKS.microsoftStore };
      case 'linux':
        return { label: $localize`:@@hero.linux:Install on Linux`, href: this.downloads };
      default:
        return { label: $localize`:@@hero.any:Get the app`, href: this.downloads };
    }
  }
}

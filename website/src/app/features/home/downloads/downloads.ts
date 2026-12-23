// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { Component } from '@angular/core';
import { RELEASE } from '../../../core/release';
import { LINKS } from '../../../core/links';
import { Command } from '../../../shared/command/command';
import { Icon } from '../../../shared/icon/icon';
import { PLATFORM_DOWNLOADS } from './channels';

@Component({
  selector: 'app-downloads',
  imports: [Command, Icon],
  templateUrl: './downloads.html',
  styleUrl: './downloads.scss',
})
export class Downloads {
  protected readonly platforms = PLATFORM_DOWNLOADS;
  protected readonly release = RELEASE;
  protected readonly links = LINKS;
}

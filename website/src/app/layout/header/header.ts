// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { Component, inject } from '@angular/core';
import { Language, LanguageService } from '../../core/language';
import { LINKS } from '../../core/links';
import { Icon } from '../../shared/icon/icon';

@Component({
  selector: 'app-header',
  imports: [Icon],
  templateUrl: './header.html',
  styleUrl: './header.scss',
})
export class Header {
  protected readonly links = LINKS;
  protected readonly language = inject(LanguageService);
  protected readonly other: Language = this.language.current === 'de' ? 'en' : 'de';
  protected readonly home = this.language.pathOf(this.language.current);
}

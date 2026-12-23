// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { DOCUMENT } from '@angular/common';
import { Component, inject, input, signal } from '@angular/core';

/** Shell commands with a copy button. */
@Component({
  selector: 'app-command',
  template: `
    <pre tabindex="0"><code>{{ text() }}</code></pre>
    <button type="button" (click)="copy()">
      @if (copied()) {
        <ng-container i18n="@@command.copied">Copied</ng-container>
      } @else {
        <ng-container i18n="@@command.copy">Copy</ng-container>
      }
    </button>
    <span class="visually-hidden" role="status">
      @if (copied()) {
        <ng-container i18n="@@command.copied">Copied</ng-container>
      }
    </span>
  `,
  styleUrl: './command.scss',
})
export class Command {
  private readonly clipboard = inject(DOCUMENT).defaultView?.navigator?.clipboard;
  private resetTimer?: ReturnType<typeof setTimeout>;

  readonly text = input.required<string>();
  protected readonly copied = signal(false);

  protected async copy(): Promise<void> {
    try {
      await this.clipboard?.writeText(this.text());
    } catch {
      return; // Permission denied: the text stays selectable.
    }
    this.copied.set(this.clipboard !== undefined);
    clearTimeout(this.resetTimer);
    this.resetTimer = setTimeout(() => this.copied.set(false), 2000);
  }
}

// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Changes } from './changes';

describe('Changes', () => {
  let fixture: ComponentFixture<Changes>;
  let page: HTMLElement;

  beforeEach(async () => {
    fixture = TestBed.createComponent(Changes);
    page = fixture.nativeElement;
    await fixture.whenStable();
  });

  async function choose(label: string): Promise<void> {
    const button = [...page.querySelectorAll('button')].find(
      (candidate) => candidate.textContent?.trim() === label,
    );
    button?.click();
    await fixture.whenStable();
  }

  it('starts with the moved lecture', () => {
    expect(page.querySelector('[role=status]')?.textContent).toContain('Moved: Mathematics 1');
    expect(page.querySelector<HTMLElement>('.changed')?.style.left).toBe('80%');
  });

  it('keeps the slot and swaps the room when the room changes', async () => {
    await choose('New room');
    const lecture = page.querySelector<HTMLElement>('.changed');
    expect(lecture?.style.left).toBe('60%');
    expect(lecture?.textContent).toContain('A1.15');
    expect(page.querySelector('[role=status]')?.textContent).toContain('Room change');
  });

  it('strikes out a cancelled lecture', async () => {
    await choose('Cancelled');
    expect(page.querySelector('.cancelled')?.textContent).toContain('MATH1');
  });
});

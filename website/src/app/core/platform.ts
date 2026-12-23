// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

export type DevicePlatform = 'android' | 'ios' | 'mac' | 'windows' | 'linux';

/** Best guess from the user agent; `null` when it says nothing useful. */
export function detectPlatform(userAgent: string, maxTouchPoints: number): DevicePlatform | null {
  if (/android/i.test(userAgent)) return 'android';
  if (/iphone|ipad|ipod/i.test(userAgent)) return 'ios';
  // iPadOS introduces itself as a Mac, but no Mac has a touch screen.
  if (/macintosh/i.test(userAgent)) return maxTouchPoints > 1 ? 'ios' : 'mac';
  if (/windows/i.test(userAgent)) return 'windows';
  if (/linux|x11/i.test(userAgent) && !/cros/i.test(userAgent)) return 'linux';
  return null;
}

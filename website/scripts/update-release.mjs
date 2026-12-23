// SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
// SPDX-License-Identifier: AGPL-3.0-or-later

/**
 * Writes the latest published GitHub release into src/app/core/release.json, so the page can
 * link versioned files without the visitor's browser ever calling the GitHub API.
 *
 * If GitHub cannot be reached, the committed file stays as it is and the build goes on: links to
 * an older release still work. A release that lacks a file we link to fails the build.
 */
import { writeFile } from 'node:fs/promises';

const TARGET = new URL('../src/app/core/release.json', import.meta.url);
const URL_LATEST = 'https://api.github.com/repos/Joinsider/dhbw/releases/latest';
const EXTENSIONS = ['apk', 'dmg', 'msi', 'deb'];

async function fetchLatest() {
  const headers = { Accept: 'application/vnd.github+json' };
  if (process.env.GITHUB_TOKEN) headers.Authorization = `Bearer ${process.env.GITHUB_TOKEN}`;
  const response = await fetch(URL_LATEST, { headers, signal: AbortSignal.timeout(15_000) });
  if (!response.ok) throw new Error(`GitHub answered ${response.status}`);
  return response.json();
}

let latest;
try {
  latest = await fetchLatest();
} catch (error) {
  console.warn(`Keeping the committed release.json: ${error.message}`);
  process.exit(0);
}

const files = Object.fromEntries(
  EXTENSIONS.map((extension) => {
    const asset = latest.assets.find(({ name }) => name.endsWith(`.${extension}`));
    if (!asset) throw new Error(`Release ${latest.tag_name} has no .${extension} file`);
    return [extension, asset.browser_download_url];
  }),
);

const release = {
  version: latest.tag_name.replace(/^v/, ''),
  publishedAt: latest.published_at,
  files,
};
await writeFile(TARGET, `${JSON.stringify(release, null, 2)}\n`);
console.log(`release.json now points to ${release.version}`);

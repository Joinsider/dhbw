# Website

The landing page of the Horb Studenten App, https://dhbw.joinside.de. Angular, fully prerendered,
hosted on Netlify. No cookies except the language choice, no tracking, no requests to third parties.

## Commands

Needs Node 24.15 or later.

```bash
npm ci
npm start                 # English, http://localhost:4200
npm run start:de          # German, http://localhost:4200/de/
npm run lint
npm test
npm run build             # both languages, into dist/website/browser
npm run release:update    # point src/app/core/release.json to the latest GitHub release
```

## Structure

```
src/app/core/       release data, links, language, platform detection, meta tags
src/app/layout/     header and footer
src/app/shared/     icon, phone frame, command box with copy button
src/app/features/   the start page, one folder per section, and the 404 page
src/locale/         messages.de.json (German), messages.json (extracted English source)
public/screens/     screenshots per language, taken in the demo account
```

All install methods are in `src/app/features/home/downloads/channels.ts`.

## Changing texts

English lives in the templates, German in `src/locale/messages.de.json` under the same id. After
adding or changing a text, run `npm run i18n:extract` to see the id and add the German version. A
missing translation fails the build.

## Hosting on Netlify

1. Add the GitHub repository as a site with the **base directory** `website`. Everything else is in
   `netlify.toml`: build command, redirects by browser language, 404 pages and security headers.
2. Domain management: add `dhbw.joinside.de`. Its DNS record is a CNAME to `dhbw-landing.netlify.app`,
   so either name the site `dhbw-landing` or change the record.
3. Build & deploy → Build hooks: create a hook for `main` and store its URL as the repository secret
   `NETLIFY_BUILD_HOOK`. The `Rebuild Website` workflow calls it after each release, which updates the
   version and the download links.

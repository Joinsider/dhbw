# Windows packaging

## MSI (GitHub release)

Built by the release workflow (`:composeApp:packageMsi`). It installs to
`C:\Program Files\horb-studenten-app\` (up to 3.0.7: `dhbw-horb-student-app`). The
`upgradeUuid` in `composeApp/build.gradle.kts` is the UpgradeCode the 3.0.7 MSI carries,
`{B819702F-FFB2-3218-9B81-F241F8F4683D}`, so a new MSI replaces an installed old one instead of
installing next to it. Never change it.

## MSIX (Microsoft Store)

Made by hand with the MSIX Packaging Tool from the release MSI, using
[`msix-template.xml`](msix-template.xml): replace `VERSION` and the `C:\path\to\` placeholders.

Before uploading, compare the manifest the tool generated with
[`AppxManifest.xml`](AppxManifest.xml). Since the rename three values need a manual fix in the tool's manifest
editor, because the tool derives them from the renamed executable:

| Element | Must be | The tool would write |
|---|---|---|
| `Application/@Id` | `DHBWHORBSTUDENTAPP` | `HORBSTUDENTENAPP` |
| `uap:VisualElements/@DisplayName` and `@Description` | `Horb Studenten App` | `horb-studenten-app` |

The Id is part of the app's user model ID; a new one breaks pinned Start and taskbar entries
and resets notification settings. `Identity/@Name` (`joinside.DHBWHorbStudentenApp`) is the
Partner Center identity and stays as it is: users never see it, and a new one would be a new
Store product. `Properties/DisplayName` must be one of the names reserved in Partner Center
(now `Horb Studenten App`).

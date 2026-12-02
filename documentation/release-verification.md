<!--
SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
SPDX-License-Identifier: AGPL-3.0-or-later
-->

# Verifying a release

Every release on GitHub carries, next to the packages:

| File | What it is |
|---|---|
| `SHA256SUMS` | SHA-256 of every file in the release |
| `SHA256SUMS.sigstore.json` | Sigstore bundle: a keyless cosign signature of `SHA256SUMS`, made by the release workflow and recorded in the public Rekor log |
| `horb-studenten-app-v<version>-android.cdx.json` | CycloneDX SBOM of the APK and AAB |
| `horb-studenten-app-v<version>-desktop.cdx.json` | CycloneDX SBOM of the DEB and MSI |
| `horb-studenten-app-v<version>-macos.cdx.json` | CycloneDX SBOM of `Shared.framework`, the Kotlin part of the DMG |

GitHub also stores, for every file, a **build provenance attestation** (which repository, workflow,
commit and run built it) and, for every package, an **SBOM attestation** that binds the SBOM to it.

The release workflow runs all of the checks below before it uploads anything. Here is how to repeat
them yourself, in the directory you downloaded the files to.

## 1. Checksums

```bash
sha256sum --ignore-missing -c SHA256SUMS
```

On macOS: `shasum -a 256 --ignore-missing -c SHA256SUMS`.

## 2. Signature of the checksums ([cosign](https://docs.sigstore.dev/cosign/system_config/installation/))

```bash
cosign verify-blob SHA256SUMS \
  --bundle SHA256SUMS.sigstore.json \
  --certificate-identity "https://github.com/Joinsider/dhbw/.github/workflows/build-release.yml@refs/heads/main" \
  --certificate-oidc-issuer https://token.actions.githubusercontent.com
```

This proves `SHA256SUMS` was signed by this repository's release workflow on `main`, so together with
step 1 every file is the one that workflow produced.

## 3. Provenance and SBOM ([GitHub CLI](https://cli.github.com/))

```bash
gh attestation verify horb-studenten-app-release-v<version>.apk --repo Joinsider/dhbw
gh attestation verify horb-studenten-app-release-v<version>.apk --repo Joinsider/dhbw \
  --predicate-type https://cyclonedx.org/bom
```

Works for every package; the second command shows the SBOM attestation.

## 4. Platform signatures

- **Android:** `apksigner verify --print-certs horb-studenten-app-release-v<version>.apk`. The APK is
  also built reproducibly; IzzyOnDroid rebuilds it from the tag and compares.
- **macOS:** the DMG and the app are signed with Developer ID and notarized:
  `spctl --assess --type open --context context:primary-signature -v horb-studenten-app-v<version>.dmg`.
- **DEB:** packages from the APT repository are covered by its signed `Release` file.

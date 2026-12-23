<div align="center">

<img src="composeApp/icon.png" alt="" width="96">

# Horb Studenten App

Timetable, grades, documents and canteen menu for students at Campus Horb, in one app.<br>
For Android, iPhone, iPad, Mac, Windows and Linux.

**[dhbw.joinside.de](https://dhbw.joinside.de)**

[<img height="50" alt="Get it on Google Play" src="https://github.com/user-attachments/assets/0731327c-7867-4b7e-b981-e07f38071304">](https://play.google.com/store/apps/details?id=de.fampopprol.dhbwhorb)
[<img height="50" alt="Get it at IzzyOnDroid" src="documentation/assets/izzyOnDroid.png">](https://apt.izzysoft.de/fdroid/index/apk/de.fampopprol.dhbwhorb)
[<img height="50" alt="Download on the App Store" src="https://github.com/user-attachments/assets/84694c28-2d4d-43c8-9dd7-caaf0e562a83">](https://apps.apple.com/de/app/id6775451278)
[<img height="50" alt="Get it from Microsoft" src="https://get.microsoft.com/images/en-us%20dark.svg">](https://apps.microsoft.com/detail/9pl3rffqhmqb)

</div>

This is a private project. It is not developed, run or supported by DHBW or Dualis. You need a Dualis
account of DHBW Stuttgart, Campus Horb.

## Installation

| Platform | Get it from | Needs |
|---|---|---|
| Android | [Google Play](https://play.google.com/store/apps/details?id=de.fampopprol.dhbwhorb), [IzzyOnDroid](https://apt.izzysoft.de/fdroid/index/apk/de.fampopprol.dhbwhorb) or [APK](https://github.com/Joinsider/dhbw/releases/latest) | Android 7 |
| iPhone, iPad | [App Store](https://apps.apple.com/de/app/id6775451278) | iOS / iPadOS 26 |
| Mac | [Mac App Store](https://apps.apple.com/de/app/id6775451278), [Homebrew](#homebrew) or [DMG](https://github.com/Joinsider/dhbw/releases/latest) | macOS 15.6, Apple Silicon |
| Windows | [Microsoft Store](https://apps.microsoft.com/detail/9pl3rffqhmqb) (recommended) or [MSI](https://github.com/Joinsider/dhbw/releases/latest) | Windows 10, 64-bit |
| Debian, Ubuntu | [APT repository](#debian-and-ubuntu) or [DEB](https://github.com/Joinsider/dhbw/releases/latest) | Debian 13 / Ubuntu 24.04, amd64 |
| Arch Linux | [AUR](#arch-linux) | JDK 21 (build) |

[![Reproducible build status at IzzyOnDroid](https://shields.rbtlog.dev/simple/de.fampopprol.dhbwhorb)](https://shields.rbtlog.dev/de.fampopprol.dhbwhorb)

> [!WARNING]
> The desktop versions keep your password in the keyring of the operating system. On Windows, only the
> Microsoft Store version protects it from other apps, which can read the keyring entry of the MSI
> version.

### Homebrew

```shell
brew install --cask joinsider/apps/horb-studenten-app
```

### Debian and Ubuntu

```shell
wget -O- https://joinsider.github.io/dhbw/pubkey.gpg | sudo gpg --dearmor -o /usr/share/keyrings/horb-studenten-app.gpg
echo "deb [arch=amd64 signed-by=/usr/share/keyrings/horb-studenten-app.gpg] https://joinsider.github.io/dhbw stable main" | sudo tee /etc/apt/sources.list.d/horb-studenten-app.list
sudo apt update && sudo apt install horb-studenten-app
```

After that, updates arrive with `apt upgrade`.

### Arch Linux

From the AUR, as [`horb-studenten-app-git`](https://aur.archlinux.org/packages/horb-studenten-app-git):

```shell
yay -S horb-studenten-app-git
```

The package is built from the current source, so updates need `yay -Syu --devel`.

Without the AUR, build it from the PKGBUILD in this repository:

```shell
git clone https://github.com/Joinsider/dhbw.git
cd dhbw/packaging/aur && makepkg -si
```

## Releases

All versions are under [Releases](https://github.com/Joinsider/dhbw/releases). Each one has signed
checksums, SBOMs and build attestations;
[documentation/release-verification.md](documentation/release-verification.md) explains how to check
them.

## Development

A Kotlin Multiplatform project. Android and the desktop app for Windows and Linux share a Compose UI,
iOS and macOS are one native SwiftUI app.

| Directory | Contents | Build |
|---|---|---|
| `androidApp/` | Android app | `./gradlew :androidApp:assembleDebug` |
| `composeApp/` | Compose UI and desktop app | `./gradlew :composeApp:run` |
| `iosApp/` | SwiftUI app for iOS and macOS | open `iosApp/iosApp.xcodeproj` in Xcode |
| `website/` | [dhbw.joinside.de](https://dhbw.joinside.de) | see [website/README.md](website/README.md) |

[AGENTS.md](AGENTS.md) describes the modules, the architecture and all test commands.
[documentation/macOS](documentation/macOS/README.md) covers the Mac distribution.

Found a bug? [Open an issue](https://github.com/Joinsider/dhbw/issues). For security problems, see
[SECURITY.md](SECURITY.md).

## License

[AGPL-3.0-or-later](LICENSE)

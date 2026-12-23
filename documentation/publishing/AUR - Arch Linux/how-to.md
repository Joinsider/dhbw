# Publishing to the AUR

There are two AUR packages, and both are maintained in this repository:

| AUR package | Files | Purpose |
|---|---|---|
| `horb-studenten-app-git` | `packaging/aur/` | The app, built from the current source |
| `dhbw-next-git` | `packaging/aur/dhbw-next-git/` | Empty; moves installations of the old name over |

## Why the old package stays

The app was called `dhbw-next-git` up to 3.0.7. `yay` and `paru` look up every installed AUR package by
its name and ignore `replaces`, so a new package alone never reaches the users of the old one. The old
package therefore gets one last version that contains nothing and depends on `horb-studenten-app-git`.
The next `yay -Syu` installs the new app and removes the files of the old one.

Do not request a deletion or a merge of `dhbw-next-git` while there may be users who have not upgraded:
once the name is gone from the AUR, they are no longer moved over. For the same reason
`horb-studenten-app-git` must not list `dhbw-next` in `conflicts` or `replaces`.

## Publishing

This needs an AUR account with your SSH key. Arch Linux is not needed as long as the committed
`.SRCINFO` files match the PKGBUILDs. **Push the new package first**, because the old one depends on it.

Run from the root of this repository, on an up-to-date `main`:

```bash
REPO="$PWD"

git clone ssh://aur@aur.archlinux.org/horb-studenten-app-git.git /tmp/aur-new
cp "$REPO"/packaging/aur/{PKGBUILD,.SRCINFO} /tmp/aur-new/
cd /tmp/aur-new
git add PKGBUILD .SRCINFO
git commit -m "Initial import, renamed from dhbw-next-git"
git push origin HEAD:master

git clone ssh://aur@aur.archlinux.org/dhbw-next-git.git /tmp/aur-old
cp "$REPO"/packaging/aur/dhbw-next-git/{PKGBUILD,.SRCINFO,dhbw-next-git.install} /tmp/aur-old/
cd /tmp/aur-old
git add PKGBUILD .SRCINFO dhbw-next-git.install
git commit -m "Renamed to horb-studenten-app-git, now a transitional package"
git push origin HEAD:master
```

The first clone warns about an empty repository. That is expected: the push creates the package.

## Later changes

New commits or releases of the app need no push. `pkgver()` works out the version during the build, and
users get it with `yay -Syu --devel`. Push only when the PKGBUILD itself changes: raise `pkgrel`,
regenerate `.SRCINFO` and copy both files again. On a machine without Arch:

```bash
cd packaging/aur
podman run --rm --platform linux/amd64 -v "$PWD:/pkg:ro" docker.io/library/archlinux:base-devel \
  bash -c 'useradd -m b && cp /pkg/PKGBUILD /home/b && su - b -c "makepkg --printsrcinfo"' \
  > /tmp/SRCINFO && mv /tmp/SRCINFO .SRCINFO
```

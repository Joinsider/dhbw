#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
# SPDX-License-Identifier: AGPL-3.0-or-later
"""Merge Gradle dependency-verification files written on different hosts.

Each host adds the artifacts only it resolves (Kotlin/Native toolchains, Skiko runtimes, ...)
to the same committed file. This takes the union: every component, every artifact, every
checksum. Nothing is ever dropped, so a merge can only add trust, never remove it.

Usage: merge-verification-metadata.py OUT BASE OTHER [OTHER ...]
The result is valid input for Gradle; run any `--write-verification-metadata` once to get
Gradle's own formatting back.
"""
import sys
import xml.etree.ElementTree as ET

NS = "https://schema.gradle.org/dependency-verification"
ET.register_namespace("", NS)


def q(tag):
    return f"{{{NS}}}{tag}"


def key(el):
    return tuple(el.get(a, "") for a in ("group", "name", "version"))


def merge_artifact(dst, src):
    have = {(c.tag, c.get("value")) for c in dst}
    for checksum in src:
        if (checksum.tag, checksum.get("value")) not in have:
            dst.append(checksum)
            have.add((checksum.tag, checksum.get("value")))


def main(out, base, *others):
    tree = ET.parse(base)
    components = tree.getroot().find(q("components"))
    by_key = {key(c): c for c in components.findall(q("component"))}
    for path in others:
        for comp in ET.parse(path).getroot().find(q("components")).findall(q("component")):
            mine = by_key.get(key(comp))
            if mine is None:
                components.append(comp)
                by_key[key(comp)] = comp
                continue
            artifacts = {a.get("name"): a for a in mine.findall(q("artifact"))}
            for art in comp.findall(q("artifact")):
                if art.get("name") in artifacts:
                    merge_artifact(artifacts[art.get("name")], art)
                else:
                    mine.append(art)
                    artifacts[art.get("name")] = art
    components[:] = sorted(components, key=key)
    for comp in components:
        comp[:] = sorted(comp, key=lambda a: a.get("name", ""))
    ET.indent(tree, space="   ")
    tree.write(out, encoding="UTF-8", xml_declaration=True)


if __name__ == "__main__":
    if len(sys.argv) < 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])

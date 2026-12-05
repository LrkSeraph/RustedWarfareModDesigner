#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Build the deterministic unit-kit resource archive.

The designer renders units from the assets shipped in
``rw_unit_preview_kit_v1.15.tar``.  The desktop application cannot read a tar
directly from Compose resources, so this script repacks only the runtime
assets into a small zip that lives under ``composeResources/files``.

Included:
    units/**       unit ini files + body/turret/debris textures + shared/
    effects/**     built-in effect atlases
    background/**  20 px terrain tiles
    shaders/**     reference shaders (documentation / future GPU tinting)
    maps/**        offline pre-rendered map scene + anchor manifest

Excluded: docs, tools, examples, INVENTORY.json and generated previews.

Usage:
    python3 tools/package_unit_kit.py \
        --tar ../rw_unit_preview_kit_v1.15.tar \
        --apk ../base.apk \
        --out composeApp/src/commonMain/composeResources/files/unit-kit.zip

The game APK is used only for the missing terrain tile atlas
(``assets/tilesets/bitmaps/shallowwater.png``); the kit tar remains the source
for units and effects.
"""

from __future__ import annotations

import argparse
import hashlib
import io
import json
import os
import sys
import tarfile
import zipfile
from pathlib import Path

KIT_NAME = "rw_unit_preview_kit"
KIT_VERSION = "1.15"

INCLUDED_ROOTS = ("units/", "effects/", "background/", "shaders/")
# Fixed timestamp keeps the committed zip reproducible.
FIXED_DATE = (2026, 1, 1, 0, 0, 0)


def _normalize(name: str) -> str | None:
    name = name.replace("\\", "/")
    while name.startswith("./"):
        name = name[2:]
    if name.startswith("rw_unit_preview_kit/assets/"):
        name = name[len("rw_unit_preview_kit/assets/"):]
    elif "/assets/" in name:
        name = name.split("/assets/", 1)[1]
    elif name.startswith("assets/"):
        name = name[len("assets/"):]
    else:
        return None
    if not name or name.startswith("/") or ".." in name.split("/"):
        return None
    if not name.startswith(INCLUDED_ROOTS):
        return None
    # Runtime units never need the resolver inventory or generated previews.
    if name == "INVENTORY.json":
        return None
    return name


def collect_from_tar(path: Path) -> dict[str, bytes]:
    files: dict[str, bytes] = {}
    with tarfile.open(path, "r:*") as tar:
        for member in tar:
            if not member.isfile():
                continue
            name = _normalize(member.name)
            if name is None:
                continue
            handle = tar.extractfile(member)
            if handle is None:
                continue
            files[name] = handle.read()
    return files


def collect_from_dir(root: Path) -> dict[str, bytes]:
    assets = root / "assets" if (root / "assets").is_dir() else root
    files: dict[str, bytes] = {}
    for path in sorted(assets.rglob("*")):
        if not path.is_file():
            continue
        name = _normalize("assets/" + path.relative_to(assets).as_posix())
        if name is None:
            continue
        files[name] = path.read_bytes()
    return files


def collect_water_from_apk(path: Path) -> dict[str, bytes]:
    """Pull the game's shallow-water tile atlas out of base.apk."""
    with zipfile.ZipFile(path) as zf:
        source = "assets/tilesets/bitmaps/shallowwater.png"
        if source not in zf.namelist():
            raise KeyError(source)
        return {"background/shallowwater.png": zf.read(source)}


def collect_water_tile(path: Path) -> dict[str, bytes]:
    """Read the checked-in shallow-water tile extracted from the APK."""
    return {"background/shallowwater.png": path.read_bytes()}


def collect_maps(root: Path) -> dict[str, bytes]:
    """Collect only the runtime map scene, not debug renders."""
    files: dict[str, bytes] = {}
    if not root.is_dir():
        return files
    for path in sorted(root.rglob("*")):
        if not path.is_file():
            continue
        if path.name not in {"terrain.png", "map.json"}:
            continue
        relative = path.relative_to(root).as_posix()
        files[f"maps/{relative}"] = path.read_bytes()
    return files


def build(files: dict[str, bytes], tar_name: str) -> bytes:
    roots = list(INCLUDED_ROOTS)
    if any(name.startswith("maps/") for name in files):
        roots.append("maps/")
    manifest = {
        "schema": 1,
        "kit": KIT_NAME,
        "version": KIT_VERSION,
        "source": tar_name,
        "roots": roots,
        "maps": sorted(
            name.removeprefix("maps/").rsplit("/", 1)[0]
            for name in files
            if name.startswith("maps/") and name.endswith("/map.json")
        ),
        "files": len(files),
    }
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        # Manifest first: cheap validation without unpacking the archive.
        info = zipfile.ZipInfo("manifest.json", FIXED_DATE)
        info.external_attr = 0o644 << 16
        zf.writestr(info, json.dumps(manifest, ensure_ascii=False, indent=2) + "\n")
        for name in sorted(files):
            info = zipfile.ZipInfo(name, FIXED_DATE)
            info.external_attr = 0o644 << 16
            info.compress_type = zipfile.ZIP_DEFLATED
            zf.writestr(info, files[name])
    return buffer.getvalue()


def main() -> int:
    here = Path(__file__).resolve().parent
    project = here.parent
    parser = argparse.ArgumentParser(description=__doc__)
    source = parser.add_mutually_exclusive_group(required=False)
    source.add_argument("--tar", type=Path, default=None, help="kit tar archive")
    source.add_argument("--assets", type=Path, default=None, help="extracted assets directory")
    parser.add_argument(
        "--apk",
        type=Path,
        default=None,
        help="game APK to pull the shallow-water tile atlas from",
    )
    parser.add_argument(
        "--maps",
        type=Path,
        default=here / "maps",
        help="offline pre-rendered map directory (default: tools/maps)",
    )
    parser.add_argument(
        "--no-maps",
        action="store_true",
        help="build a kit without the optional map scene",
    )
    parser.add_argument(
        "--out",
        type=Path,
        default=project / "composeApp/src/commonMain/composeResources/files/unit-kit.zip",
    )
    args = parser.parse_args()

    if args.tar is not None:
        tar_path = args.tar
        files = collect_from_tar(tar_path)
        source_name = tar_path.name
    else:
        assets = args.assets
        if assets is None:
            for candidate in (project.parent / "rw_unit_preview_kit_v1.15.tar",
                              project.parent / "rw_unit_preview_kit.tar"):
                if candidate.is_file():
                    assets = candidate
                    break
        if assets is None:
            parser.error("no kit source found; pass --tar or --assets")
        if assets.is_file():
            files = collect_from_tar(assets)
            source_name = assets.name
        else:
            files = collect_from_dir(assets)
            source_name = assets.name

    water_tile = here / "water" / "shallowwater.png"
    if args.apk is not None:
        try:
            files.update(collect_water_from_apk(args.apk))
        except (OSError, KeyError) as error:
            print(f"error: cannot read shallowwater.png from {args.apk}: {error}", file=sys.stderr)
            return 4
    elif water_tile.is_file():
        files.update(collect_water_tile(water_tile))

    if not args.no_maps:
        files.update(collect_maps(args.maps))

    if not files:
        print("error: no runtime assets found", file=sys.stderr)
        return 2
    required = ("units/tanks/tank.ini", "units/tanks/tank.png", "effects/light_50.png",
                "background/longgrass.png", "background/shallowwater.png")
    if not args.no_maps:
        required += ("maps/big-island/terrain.png", "maps/big-island/map.json")
    missing = [name for name in required if name not in files]
    if missing:
        print("error: missing required assets: " + ", ".join(missing), file=sys.stderr)
        return 3

    payload = build(files, source_name)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_bytes(payload)
    digest = hashlib.sha256(payload).hexdigest()[:16]
    print(
        "wrote %s: %d files, %d bytes, sha256:%s"
        % (args.out, len(files) + 1, len(payload), digest)
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

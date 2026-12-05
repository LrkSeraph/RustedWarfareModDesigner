#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Pre-render a vanilla Rusted Warfare map and pick unit anchors.

The game ships Tiled ``.tmx`` maps plus a separate tileset directory.  This
tool reads both straight out of ``base.apk`` (no extraction step), renders the
Ground layer into a PNG, and searches the tile grid for a compact shoreline
scene with verified positions for:

* land units   - a clear 7x7 land area near the shore,
* air units    - a scenic point above the shoreline,
* water units  - a clear 7x7 water area (fits a battleship),
* submarines   - the clearest nearby water (the vanilla map has no deep water
                 layer, so this falls back to the same water body).

Only the cropped scene and a small JSON manifest are packaged into the app;
the source TMX/TSX and full map are not needed at runtime.

Usage (from the repository root):

    python3 RustedWarfareModDesigner/tools/render_map.py \
        --apk base.apk \
        --map "assets/maps/skirmish/[p2]Big Island (2p).tmx" \
        --out RustedWarfareModDesigner/tools/maps/big-island

The default map is a 2-player 180x180 map.  The script is deterministic: the
same APK and arguments produce the same PNG and JSON.
"""

from __future__ import annotations

import argparse
import base64
import gzip
import io
import json
import math
import os
import struct
import sys
import zipfile
import zlib
from dataclasses import dataclass, field
from pathlib import Path
from typing import Iterable

try:
    from PIL import Image, ImageDraw
except ImportError:  # pragma: no cover - environment guidance
    sys.exit("Pillow is required: python3 -m pip install pillow")

import xml.etree.ElementTree as ET

TILE_SIZE = 20
DEFAULT_MAP = "assets/maps/skirmish/[p2]Big Island (2p).tmx"
DEFAULT_OUT = Path(__file__).resolve().parent / "maps" / "big-island"
FLIP_MASK = 0x0FFFFFFF
BLOCKING_PROPERTIES = {
    "cliff",
    "cliff-soft",
    "tree",
    "trees",
    "large-rock",
    "small-rock",
    "rock",
}
GRASS_NAMES = ("long grass", "longgrass", "dirt", "sand", "snow", "ice", "stone")


def _normalize(name: str) -> str:
    return name.replace("\\", "/").lstrip("/")


class Assets:
    """Read-only view over the APK zip."""

    def __init__(self, apk: Path):
        self.apk = apk
        self._zip = zipfile.ZipFile(apk)
        self._names = set(self._zip.namelist())

    def has(self, name: str) -> bool:
        return _normalize(name) in self._names

    def read(self, name: str) -> bytes:
        return self._zip.read(_normalize(name))

    def resolve_tsx(self, source: str) -> str:
        source = _normalize(source)
        candidates = [
            "assets/tilesets/" + source,
            source,
            "assets/tilesets/terrain/" + os.path.basename(source),
            "assets/tilesets/ridges/" + os.path.basename(source),
        ]
        for candidate in candidates:
            if candidate in self._names:
                return candidate
        base = os.path.basename(source)
        for name in self._names:
            if name.startswith("assets/tilesets/") and name.endswith(base):
                return name
        raise KeyError(f"tileset not found: {source}")

    def resolve_image(self, source: str, tsx_name: str) -> str:
        source = _normalize(source)
        tsx_dir = os.path.dirname(tsx_name)
        candidates = [
            "assets/tilesets/" + source,
            f"{tsx_dir}/{source}",
            "assets/tilesets/bitmaps/" + os.path.basename(source),
        ]
        for candidate in candidates:
            if candidate in self._names:
                return candidate
        base = os.path.basename(source)
        for name in self._names:
            if name.startswith("assets/tilesets/bitmaps/") and name.endswith(base):
                return name
        raise KeyError(f"tileset image not found: {source} (from {tsx_name})")


@dataclass
class Tileset:
    firstgid: int
    name: str
    tile_width: int
    tile_height: int
    columns: int
    margin: int
    spacing: int
    image_path: str
    image: Image.Image
    tile_count: int = 0
    properties: dict[int, dict[str, str]] = field(default_factory=dict)

    def tile(self, gid: int) -> tuple[Image.Image, dict[str, str], str] | None:
        tile_id = gid - self.firstgid
        if tile_id < 0:
            return None
        if self.tile_count and tile_id >= self.tile_count:
            return None
        if self.columns <= 0:
            return None
        column = tile_id % self.columns
        row = tile_id // self.columns
        x = self.margin + column * (self.tile_width + self.spacing)
        y = self.margin + row * (self.tile_height + self.spacing)
        if x + self.tile_width > self.image.width or y + self.tile_height > self.image.height:
            return None
        return (
            self.image.crop((x, y, x + self.tile_width, y + self.tile_height)),
            self.properties.get(tile_id, {}),
            self.name,
        )


class TmxMap:
    def __init__(self, assets: Assets, tmx_name: str):
        self.assets = assets
        self.tmx_name = _normalize(tmx_name)
        root = ET.fromstring(assets.read(self.tmx_name))
        self.name = os.path.basename(self.tmx_name).removesuffix(".tmx")
        self.width = int(root.get("width", "0"))
        self.height = int(root.get("height", "0"))
        self.tile_width = int(root.get("tilewidth", str(TILE_SIZE)))
        self.tile_height = int(root.get("tileheight", str(TILE_SIZE)))
        self.tilesets: list[Tileset] = []
        for element in root.findall("tileset"):
            self.tilesets.append(self._read_tileset(element))
        self.tilesets.sort(key=lambda tileset: tileset.firstgid)
        self.layers: dict[str, list[int]] = {}
        for layer in root.findall("layer"):
            data = layer.find("data")
            if data is None:
                continue
            self.layers[layer.get("name", "")] = self._decode_layer(data)
        self._tile_cache: dict[int, tuple[Image.Image, dict[str, str], str] | None] = {}

    def _read_tileset(self, element: ET.Element) -> Tileset:
        firstgid = int(element.get("firstgid", "1"))
        if element.get("source"):
            tsx_name = self.assets.resolve_tsx(element.get("source", ""))
            root = ET.fromstring(self.assets.read(tsx_name))
            image_name = self.assets.resolve_image(
                root.find("image").get("source", ""),
                tsx_name,
            )
            tileset = Tileset(
                firstgid=firstgid,
                name=root.get("name", ""),
                tile_width=int(root.get("tilewidth", str(TILE_SIZE))),
                tile_height=int(root.get("tileheight", str(TILE_SIZE))),
                columns=int(root.get("columns", "0")),
                margin=int(root.get("margin", "0")),
                spacing=int(root.get("spacing", "0")),
                image_path=image_name,
                image=Image.open(io.BytesIO(self.assets.read(image_name))).convert("RGBA"),
                tile_count=int(root.get("tilecount", "0")),
            )
            tile_elements = root.findall("tile")
        else:
            image_name = self.assets.resolve_image(
                element.find("image").get("source", ""),
                self.tmx_name,
            )
            tileset = Tileset(
                firstgid=firstgid,
                name=element.get("name", ""),
                tile_width=int(element.get("tilewidth", str(TILE_SIZE))),
                tile_height=int(element.get("tileheight", str(TILE_SIZE))),
                columns=int(element.get("columns", "0")),
                margin=int(element.get("margin", "0")),
                spacing=int(element.get("spacing", "0")),
                image_path=image_name,
                image=Image.open(io.BytesIO(self.assets.read(image_name))).convert("RGBA"),
                tile_count=int(element.get("tilecount", "0")),
            )
            tile_elements = element.findall("tile")
        if tileset.columns <= 0:
            tileset.columns = max(1, tileset.image.width // tileset.tile_width)
        for tile in tile_elements:
            tile_id = int(tile.get("id", "0"))
            tileset.properties[tile_id] = {
                prop.get("name", ""): prop.get("value", "")
                for prop in tile.findall("./properties/property")
            }
        return tileset

    def _decode_layer(self, data: ET.Element) -> list[int]:
        encoding = data.get("encoding", "")
        compression = data.get("compression", "")
        payload = (data.text or "").strip()
        if encoding == "base64":
            raw = base64.b64decode(payload)
            if compression == "gzip":
                raw = gzip.decompress(raw)
            elif compression == "zlib":
                raw = zlib.decompress(raw)
            elif compression:
                raise ValueError(f"unsupported layer compression: {compression}")
            return list(struct.unpack("<%dI" % (len(raw) // 4), raw))
        if encoding == "csv":
            return [int(value) for value in payload.replace("\n", "").split(",") if value.strip()]
        return [int(tile.get("gid", "0")) for tile in data.findall("tile")]

    def tile_info(self, gid: int) -> tuple[Image.Image, dict[str, str], str] | None:
        gid &= FLIP_MASK
        if gid == 0:
            return None
        if gid in self._tile_cache:
            return self._tile_cache[gid]
        result = None
        for tileset in reversed(self.tilesets):
            if gid >= tileset.firstgid:
                result = tileset.tile(gid)
                break
        self._tile_cache[gid] = result
        return result

    def render(self, layer_names: Iterable[str] = ("Ground",)) -> Image.Image:
        canvas = Image.new(
            "RGBA",
            (self.width * self.tile_width, self.height * self.tile_height),
            (0, 0, 0, 0),
        )
        for layer_name in layer_names:
            gids = self.layers.get(layer_name)
            if not gids:
                continue
            for index, gid in enumerate(gids):
                info = self.tile_info(gid)
                if info is None:
                    continue
                image, _, _ = info
                x = (index % self.width) * self.tile_width
                y = (index // self.width) * self.tile_height
                canvas.alpha_composite(image, (x, y))
        return canvas


@dataclass
class Terrain:
    water: set[int]
    blocked: set[int]
    grass: set[int]
    deep: set[int]
    names: dict[int, str]


def classify(map_: TmxMap) -> Terrain:
    width = map_.width
    water: set[int] = set()
    blocked: set[int] = set()
    grass: set[int] = set()
    deep: set[int] = set()
    names: dict[int, str] = {}
    for index, gid in enumerate(map_.layers.get("Ground", [])):
        info = map_.tile_info(gid)
        if info is None:
            continue
        _, properties, tileset_name = info
        names[index] = tileset_name
        keys = {key.lower() for key in properties}
        lowered = tileset_name.lower()
        if "water" in keys or "water" in lowered:
            water.add(index)
        if keys & BLOCKING_PROPERTIES:
            blocked.add(index)
        if lowered == "mountain" or "mountain - ridge" in lowered or "mountain - hill" in lowered:
            blocked.add(index)
        if "deep water" in lowered or "deepwater" in lowered:
            deep.add(index)
        if any(word in lowered for word in GRASS_NAMES) and "water" not in lowered:
            grass.add(index)
    return Terrain(water=water, blocked=blocked, grass=grass, deep=deep, names=names)


def _clear_area(width: int, height: int, index: int, radius: int, allowed: set[int]) -> bool:
    x = index % width
    y = index // width
    if x < radius or y < radius or x + radius >= width or y + radius >= height:
        return False
    for dy in range(-radius, radius + 1):
        row = (y + dy) * width
        for dx in range(-radius, radius + 1):
            if row + x + dx not in allowed:
                return False
    return True


def _score_land(
    map_: TmxMap,
    terrain: Terrain,
    index: int,
    water_anchor: int,
) -> float:
    width = map_.width
    x = index % width
    y = index // width
    distance = math.hypot(
        (x - water_anchor % width),
        (y - water_anchor // width),
    )
    center_x = map_.width / 2
    center_y = map_.height / 2
    score = 0.0
    score -= (abs(x - center_x) + abs(y - center_y)) / max(map_.width, map_.height) * 12.0
    score += 2.0 if index in terrain.grass else 0.0
    score += 1.5 if terrain.names.get(index, "").lower() == "long grass" else 0.0
    score -= abs(distance - 3.8) * 2.0
    return score


def find_shore_anchor(map_: TmxMap, terrain: Terrain) -> tuple[int, int, int]:
    """Return (land_index, water_index, land_clearance, water_clearance)."""
    width, height = map_.width, map_.height
    walkable = set(range(width * height)) - terrain.water - terrain.blocked
    water = terrain.water - terrain.blocked
    best: tuple[float, int, int] | None = None

    margin = 7
    for y in range(margin, height - margin):
        for x in range(margin, width - margin):
            index = y * width + x
            if index not in walkable:
                continue
            if not _clear_area(width, height, index, 3, walkable):
                continue
            selected_water = None
            for distance in range(4, 10):
                for angle in range(0, 360, 10):
                    wx = x + round(math.cos(math.radians(angle)) * distance)
                    wy = y + round(math.sin(math.radians(angle)) * distance)
                    if not (0 <= wx < width and 0 <= wy < height):
                        continue
                    water_index = wy * width + wx
                    if water_index not in water:
                        continue
                    if _clear_area(width, height, water_index, 1, water):
                        selected_water = water_index
                        break
                if selected_water is not None:
                    break
            if selected_water is None:
                continue
            score = _score_land(map_, terrain, index, selected_water)
            if best is None or score > best[0]:
                best = (score, index, selected_water)
    if best is None:
        raise SystemExit("no shoreline with a 9x9 land and 7x7 water area was found")

    _, land_index, water_index = best
    # Move the air anchor a couple of tiles from the land toward the water so
    # the camera shows both surfaces behind an aircraft.
    land_x, land_y = land_index % width, land_index // width
    water_x, water_y = water_index % width, water_index // width
    air_x = round(land_x + (water_x - land_x) * 0.55)
    air_y = round(land_y + (water_y - land_y) * 0.55)
    return land_index, water_index, air_y * width + air_x


def find_ship_water(map_: TmxMap, terrain: Terrain, near_index: int) -> int:
    """Find a 7x7 clear water area, preferring one near the shore scene."""
    width, height = map_.width, map_.height
    near_x, near_y = near_index % width, near_index // width
    best: tuple[float, int] | None = None
    open_water = terrain.water - terrain.blocked
    for index in open_water:
        if not _clear_area(width, height, index, 3, open_water):
            continue
        x, y = index % width, index // width
        depth = 1 if index in terrain.deep else 0
        score = depth * 80.0 - math.hypot(x - near_x, y - near_y) * 0.4
        if best is None or score > best[0]:
            best = (score, index)
    if best is None:
        return near_index
    return best[1]


def _deepest_water(map_: TmxMap, terrain: Terrain, near_index: int) -> int:
    width, height = map_.width, map_.height
    near_x, near_y = near_index % width, near_index // width
    best: tuple[float, int] | None = None
    open_water = terrain.water - terrain.blocked
    for index in open_water:
        if not _clear_area(width, height, index, 3, open_water):
            continue
        x, y = index % width, index // width
        depth = 1 if index in terrain.deep else 0
        score = depth * 100.0 - math.hypot(x - near_x, y - near_y) * 0.5
        if best is None or score > best[0]:
            best = (score, index)
    if best is None:
        return near_index
    return best[1]


def _validate_anchors(
    map_: TmxMap,
    terrain: Terrain,
    anchors: dict[str, int],
    crop: tuple[int, int, int, int],
) -> None:
    width, height = map_.width, map_.height
    walkable = set(range(width * height)) - terrain.water - terrain.blocked
    if not _clear_area(width, height, anchors["land"], 3, walkable):
        raise SystemExit("land anchor is not a clear 7x7 land area")
    open_water = terrain.water - terrain.blocked
    if not _clear_area(width, height, anchors["water"], 3, open_water):
        raise SystemExit("water anchor is not a clear 7x7 water area")
    if not _clear_area(width, height, anchors["underwater"], 3, open_water):
        raise SystemExit("underwater anchor is not a clear 7x7 water area")
    crop_x, crop_y, crop_w, crop_h = crop
    for name, index in anchors.items():
        pixel_x = (index % width) * map_.tile_width + map_.tile_width // 2
        pixel_y = (index // width) * map_.tile_height + map_.tile_height // 2
        if not (crop_x + 64 <= pixel_x <= crop_x + crop_w - 64):
            raise SystemExit(f"{name} anchor is too close to the crop edge")
        if not (crop_y + 64 <= pixel_y <= crop_y + crop_h - 64):
            raise SystemExit(f"{name} anchor is too close to the crop edge")


def _anchor_payload(
    map_: TmxMap,
    index: int,
    clearance: int,
    crop_x: int,
    crop_y: int,
) -> dict[str, float | int]:
    pixel_x = (index % map_.width) * map_.tile_width + map_.tile_width // 2 - crop_x
    pixel_y = (index // map_.width) * map_.tile_height + map_.tile_height // 2 - crop_y
    return {
        "x": pixel_x,
        "y": pixel_y,
        "tileX": index % map_.width,
        "tileY": index // map_.width,
        "clearance": clearance,
    }


def _crop_for(
    map_: TmxMap,
    anchors: dict[str, int],
    requested_size: int,
) -> tuple[int, int, int, int]:
    pixels = [
        ((index % map_.width) * map_.tile_width + map_.tile_width // 2,
         (index // map_.width) * map_.tile_height + map_.tile_height // 2)
        for index in anchors.values()
    ]
    center_x = sum(x for x, _ in pixels) / len(pixels)
    center_y = sum(y for _, y in pixels) / len(pixels)
    half = max(max(abs(x - center_x), abs(y - center_y)) for x, y in pixels) + 180
    size = max(requested_size, math.ceil(half * 2 / map_.tile_width) * map_.tile_width)
    size = min(size, map_.width * map_.tile_width, map_.height * map_.tile_height)
    crop_x = round(center_x - size / 2)
    crop_y = round(center_y - size / 2)
    crop_x = max(0, min(map_.width * map_.tile_width - size, crop_x))
    crop_y = max(0, min(map_.height * map_.tile_height - size, crop_y))
    return crop_x, crop_y, size, size


def _debug_image(
    image: Image.Image,
    anchors: dict[str, dict[str, float | int]],
) -> Image.Image:
    debug = image.copy().convert("RGBA")
    draw = ImageDraw.Draw(debug)
    colors = {
        "land": (255, 230, 0, 255),
        "air": (0, 255, 255, 255),
        "water": (255, 80, 220, 255),
        "underwater": (80, 160, 255, 255),
    }
    for name, anchor in anchors.items():
        x = float(anchor["x"])
        y = float(anchor["y"])
        color = colors.get(name, (255, 255, 255, 255))
        radius = 14
        draw.ellipse((x - radius, y - radius, x + radius, y + radius), outline=color, width=3)
        draw.line((x - 20, y, x + 20, y), fill=color, width=2)
        draw.line((x, y - 20, x, y + 20), fill=color, width=2)
        draw.text((x + 18, y - 24), name, fill=color)
    return debug


def build(args: argparse.Namespace) -> int:
    apk = Path(args.apk).resolve()
    if not apk.is_file():
        print(f"error: APK not found: {apk}", file=sys.stderr)
        return 2
    out = Path(args.out).resolve()
    out.mkdir(parents=True, exist_ok=True)
    assets = Assets(apk)
    map_ = TmxMap(assets, args.map)
    terrain = classify(map_)
    land, scenic_water, air = find_shore_anchor(map_, terrain)
    water = find_ship_water(map_, terrain, scenic_water)
    underwater = _deepest_water(map_, terrain, scenic_water)
    anchors = {
        "land": land,
        "air": air,
        "water": water,
        "underwater": underwater,
    }
    crop_x, crop_y, crop_w, crop_h = _crop_for(map_, anchors, args.crop_size)
    _validate_anchors(map_, terrain, anchors, (crop_x, crop_y, crop_w, crop_h))
    full = map_.render(("Ground",))
    crop = full.crop((crop_x, crop_y, crop_x + crop_w, crop_y + crop_h))
    terrain_path = out / "terrain.png"
    crop.save(terrain_path, optimize=True)

    payload_anchors = {
        "land": _anchor_payload(map_, land, 3, crop_x, crop_y),
        "air": _anchor_payload(map_, air, 0, crop_x, crop_y),
        "water": _anchor_payload(map_, water, 3, crop_x, crop_y),
        "underwater": _anchor_payload(map_, underwater, 3, crop_x, crop_y),
    }
    # Shift the camera, not the unit, so a land unit still stands on its clear
    # 7x7 grass area while the shoreline enters the viewport.
    land_px = ((land % map_.width) * map_.tile_width + map_.tile_width // 2,
               (land // map_.width) * map_.tile_height + map_.tile_height // 2)
    scenic_px = ((scenic_water % map_.width) * map_.tile_width + map_.tile_width // 2,
                 (scenic_water // map_.width) * map_.tile_height + map_.tile_height // 2)
    dx = scenic_px[0] - land_px[0]
    dy = scenic_px[1] - land_px[1]
    length = math.hypot(dx, dy) or 1.0
    payload_anchors["land"]["cameraX"] = payload_anchors["land"]["x"] + dx / length * 40
    payload_anchors["land"]["cameraY"] = payload_anchors["land"]["y"] + dy / length * 40
    payload_anchors["air"]["cameraX"] = payload_anchors["air"]["x"]
    payload_anchors["air"]["cameraY"] = payload_anchors["air"]["y"]
    payload_anchors["water"]["cameraX"] = payload_anchors["water"]["x"]
    payload_anchors["water"]["cameraY"] = payload_anchors["water"]["y"]
    payload_anchors["underwater"]["cameraX"] = payload_anchors["underwater"]["x"]
    payload_anchors["underwater"]["cameraY"] = payload_anchors["underwater"]["y"]
    manifest = {
        "schema": 1,
        "map": map_.name,
        "source": map_.tmx_name,
        "tileSize": map_.tile_width,
        "mapWidth": map_.width,
        "mapHeight": map_.height,
        "crop": {"x": crop_x, "y": crop_y, "width": crop_w, "height": crop_h},
        "anchors": payload_anchors,
        "verification": {
            "landClearance": 3,
            "waterClearance": 3,
            "layers": ["Ground"],
        },
    }
    manifest_path = out / "map.json"
    manifest_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    if args.debug:
        _debug_image(crop, payload_anchors).save(out / "anchors.png", optimize=True)
    if args.overview:
        overview = full.copy()
        overview.thumbnail((800, 800), Image.Resampling.NEAREST)
        overview.save(out / "overview.png", optimize=True)

    size_kib = terrain_path.stat().st_size / 1024
    print(f"map: {map_.name} ({map_.width}x{map_.height} tiles, {full.width}x{full.height} px)")
    print(f"tilesets: {len(map_.tilesets)}; ground tiles: {len(map_.layers.get('Ground', []))}")
    print(
        "anchors (tile): "
        + ", ".join(f"{name}=({index % map_.width},{index // map_.width})" for name, index in anchors.items())
    )
    print(f"crop: {crop_w}x{crop_h} at ({crop_x},{crop_y})")
    print(f"wrote {terrain_path} ({size_kib:.1f} KiB) and {manifest_path}")
    if args.debug:
        print(f"wrote {out / 'anchors.png'}")
    if args.overview:
        print(f"wrote {out / 'overview.png'}")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", default="base.apk", help="game APK (default: base.apk)")
    parser.add_argument("--map", default=DEFAULT_MAP, help="TMX path inside the APK")
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT, help="output directory")
    parser.add_argument("--crop-size", type=int, default=1200, help="minimum crop edge in pixels")
    parser.add_argument("--debug", action="store_true", help="write anchors.png")
    parser.add_argument("--overview", action="store_true", help="write a downscaled full map")
    return build(parser.parse_args())


if __name__ == "__main__":
    raise SystemExit(main())

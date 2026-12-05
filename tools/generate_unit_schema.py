#!/usr/bin/env python3
"""Generate the conservative property-type table used by UnitPropertyLinter.

The source of truth is docs/Mod/RustedWarfareModdingReference.yaml. Only keys
with one unambiguous scalar type (or a numeric widening) are emitted; mixed,
list, enum, reference and resource fields are left out on purpose. Resource
fields are recognised separately by key pattern, so they do not need a type
here.

The same pass records `version_added` for every exact key. The editor uses that
table for a conservative target-version check; ambiguous or malformed entries
are skipped rather than guessed.

Run from anywhere:

    python3 RustedWarfareModDesigner/tools/generate_unit_schema.py

The generated file is committed so a normal build does not depend on PyYAML.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

try:
    import yaml
except ImportError:
    sys.exit("PyYAML is required: python3 -m pip install pyyaml")

ROOT = Path(__file__).resolve().parents[2]
REFERENCE = ROOT / "docs" / "Mod" / "RustedWarfareModdingReference.yaml"
OUTPUT = (
    ROOT
    / "RustedWarfareModDesigner"
    / "ModCore"
    / "src"
    / "commonMain"
    / "kotlin"
    / "lrk"
    / "lib"
    / "mod_core"
    / "lint"
    / "UnitPropertySchema.kt"
)

# Values observed in real projects that the reference types loosely.
OVERRIDES = {
    "life": "NUMBER",
    "directDamage": "NUMBER",
    "areaDamage": "NUMBER",
    "maxHp": "INT",
    "mass": "INT",
    "radius": "INT",
    "price": "PRICE",
    "buildSpeed": "NUMBER",
    "shootDelay": "NUMBER",
    "maxAttackRange": "NUMBER",
    "turretSize": "NUMBER",
    "turretTurnSpeed": "NUMBER",
    "x": "NUMBER",
    "y": "NUMBER",
    "height": "NUMBER",
    "size": "NUMBER",
}

KEY = re.compile(r"^[A-Za-z_][A-Za-z0-9_]*$")
VERSION = re.compile(r"(\d+)\.(\d+)(?:\.(\d+)|p(\d+))?")

# The reference has a few fields whose type differs between sections or whose
# example uses an enum/boolean even though one table says int/float. Checking
# them would only produce false positives.
EXCLUDE_KEYS = {
    "copyFrom",
    "drawType",
    "animateFramePingPong",
    "energyNeedsToRechargeToFull",
    "frameIndexRandom",
    "landOnGround",
}


def normalize(raw: str) -> str | None:
    kind = (raw or "").strip().lower()
    if not kind:
        return None
    # A field that accepts two families cannot be checked without guessing.
    if ("int" in kind or "float" in kind) and "bool" in kind:
        return None
    if "logicboolean" in kind or "logic boolean" in kind or kind in {
        "bool",
        "boolean",
        "bool -?",
    }:
        return "BOOL"
    if kind in {"price", "int / price", "float / price"}:
        return "PRICE"
    if "price" in kind:
        # price(s), customPrice and other list-shaped fields are not scalar.
        return None
    if "color" in kind or "colour" in kind:
        return "COLOR"
    if "image" in kind:
        return "IMAGE"
    if "sound" in kind or "audio" in kind:
        return "AUDIO"
    if kind in {"int", "int / 1.16: dynamic"}:
        return "INT"
    if kind in {
        "float",
        "float / s",
        "float/time",
        "time",
        "time (seconds)",
        "degrees",
    }:
        return "NUMBER"
    return None


def parse_version(raw: str) -> tuple[int, int, int, int] | None:
    """Parse `1.13`, `1.13.3`, `1.15p9`; reject ranges and notes."""
    match = VERSION.fullmatch(raw.strip())
    if match is None:
        return None
    major, minor = int(match.group(1)), int(match.group(2))
    patch = int(match.group(3) or 0)
    prerelease = int(match.group(4) or 0)
    return major, minor, patch, prerelease


def main() -> None:
    document = yaml.safe_load(REFERENCE.read_text(encoding="utf-8"))
    unit = document["file_types"]["unit_ini"]
    collected: dict[str, set[str]] = {}
    versions: dict[str, list[str | None]] = {}

    for section in unit.get("sections", []):
        for field in section.get("fields", []):
            name = (field.get("field") or "").strip()
            if not KEY.match(name):
                continue
            raw_version = field.get("version_added")
            versions.setdefault(name, []).append(
                raw_version.strip() if isinstance(raw_version, str) else None
            )
            kind = normalize(field.get("type") or "")
            if kind is None:
                continue
            collected.setdefault(name, set()).add(kind)

    resolved: dict[str, str] = {}
    for name, kinds in collected.items():
        if kinds <= {"INT", "NUMBER"}:
            resolved[name] = "NUMBER" if "NUMBER" in kinds else "INT"
        elif len(kinds) == 1:
            resolved[name] = next(iter(kinds))

    resolved.update(OVERRIDES)
    resolved = {
        name: kind
        for name, kind in resolved.items()
        if kind in {"INT", "NUMBER", "BOOL", "COLOR", "PRICE"}
        and name not in EXCLUDE_KEYS
    }

    added: dict[str, str] = {}
    for name, raw_versions in versions.items():
        # A key that also appears without a version is treated as old/unknown:
        # guessing would create false warnings on existing projects.
        if any(raw is None for raw in raw_versions):
            continue
        parsed = [parse_version(raw) for raw in raw_versions if raw is not None]
        if not parsed or any(version is None for version in parsed):
            continue
        earliest = min(version for version in parsed if version is not None)
        raw = min(
            (value for value in raw_versions if value is not None),
            key=parse_version,
        )
        assert parse_version(raw) == earliest
        added[name] = raw

    lines = [
        "// Generated by RustedWarfareModDesigner/tools/generate_unit_schema.py.",
        "// Source: docs/Mod/RustedWarfareModdingReference.yaml.",
        "// Do not edit by hand; update the reference or the generator overrides.",
        "package lrk.lib.mod_core.lint",
        "",
        "internal object UnitPropertySchema {",
        "    val types: Map<String, UnitValueType> = mapOf(",
    ]
    for name in sorted(resolved):
        lines.append(f'        "{name}" to UnitValueType.{resolved[name]},')
    lines.extend(
        [
            "    )",
            "",
            "    /** First version in which an exact key was documented. */",
            "    val addedIn: Map<String, String> = mapOf(",
        ]
    )
    for name in sorted(added):
        lines.append(f'        "{name}" to "{added[name]}",')
    lines.extend(
        [
            "    )",
            "}",
            "",
        ]
    )
    OUTPUT.write_text("\n".join(lines), encoding="utf-8")
    print(f"wrote {OUTPUT} with {len(resolved)} typed keys and {len(added)} versioned keys")


if __name__ == "__main__":
    main()

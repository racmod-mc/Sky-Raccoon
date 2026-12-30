#!/usr/bin/env python3
"""Build the bundled NotEnoughUpdates (NEU) drop item table used by Sky Raccoon.

Skyblocker resolves rare drop names to NEU item ids and loads the matching item
from the NEU repository. Sky Raccoon embeds the same kind of data so drops that
are missing from the official Hypixel items API (enchanted books, runes, Wisp's
Ice-Flavored Water potion, Ray of Helios, ...) still get their real name, icon
and texture.

The script downloads the public NEU repository archive once, reads every
``items/*.json`` entry and writes one line per unique drop name:

    <drop name>\t<id>\t<material>\t<data>\t<skinHash>\t<itemModel>

Besides the normal display name, two chat-only names are added:
  * runes: the leading "◆ " symbol is removed ("Pestilence Rune I");
  * enchanted books: "Enchanted Book (<enchantment>)" from the lore title
    ("Enchanted Book (Duplex I)").

Ambiguous display names (several different NEU items with the same name, such as
the generic "Enchanted Book") are skipped. The output uses the same TSV format
as the official item snapshot and is read by SkyblockItemsCodec.

Usage:
    python tools/update_skyblock_drops.py
    python tools/update_skyblock_drops.py --zip NotEnoughUpdates-REPO-master.zip
"""

from __future__ import annotations

import argparse
import base64
import gzip
import io
import json
import re
import sys
import time
import urllib.request
import zipfile
from pathlib import Path

ZIP_URL = "https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/archive/refs/heads/master.zip"
PROJECT_ROOT = Path(__file__).resolve().parent.parent
DEFAULT_OUTPUT = PROJECT_ROOT / "src/main/resources/assets/raccoonmod/skyblock_drops.tsv.gz"

HEADERS = {"User-Agent": "raccoonmod/1.0 (+skyblock drop catalog)"}
SECTION_CODE = re.compile("\u00a7.")
LEGACY_COLOR_TOKEN = re.compile("%%[A-Za-z0-9_]+%%")
WHITESPACE = re.compile(r"\s+")
HEX_HASH = re.compile(r"^[0-9a-fA-F]{8,128}$")
VALUE_PATTERN = re.compile(r'Value:"([A-Za-z0-9+/=]{40,})"')
ITEM_MODEL_PATTERN = re.compile(r'ItemModel:"([a-z0-9_.-]+:[a-z0-9_./-]+)"')
ROMAN_LEVEL = re.compile(r"(?:\s+(?:I|II|III|IV|V|VI|VII|VIII|IX|X))$")

# NEU uses modern minecraft:<item> ids. Legacy names that need translation back
# to the material + data format handled by LegacyItemIds are mapped here; every
# other minecraft:<id> is kept as-is (LegacyItemIds resolves it as an Identifier).
LEGACY_MATERIALS = {
    "skull": "SKULL_ITEM",
    "potion": "POTION",
    "dye": "INK_SACK",
    "fish": "RAW_FISH",
    "wool": "WOOL",
    "trapdoor": "TRAP_DOOR",
    "carpet": "CARPET",
}


def fetch(url: str) -> bytes:
    request = urllib.request.Request(url, headers=HEADERS)
    with urllib.request.urlopen(request, timeout=180) as response:
        return response.read()


def strip_formatting(text: str) -> str:
    text = SECTION_CODE.sub("", text or "")
    text = LEGACY_COLOR_TOKEN.sub("", text)
    text = text.replace("\u00a0", " ")
    return WHITESPACE.sub(" ", text).strip()


def clean_name(text: str) -> str:
    """Strip colour codes, decorative leading symbols (◆, custom glyphs...) and stray whitespace."""
    name = strip_formatting(text)
    start = 0
    while start < len(name) and not name[start].isalnum():
        start += 1
    return name[start:].strip()


def extract_skin_hash(nbttag: str) -> str:
    if not isinstance(nbttag, str):
        return ""
    for encoded in VALUE_PATTERN.findall(nbttag):
        try:
            padding = (4 - len(encoded) % 4) % 4
            payload = json.loads(base64.b64decode(encoded + "=" * padding).decode("utf-8"))
            url = payload["textures"]["SKIN"]["url"]
        except (ValueError, KeyError, TypeError):
            continue
        candidate = url.strip().rstrip("/").rsplit("/", 1)[-1]
        if HEX_HASH.match(candidate):
            return candidate
    return ""


def extract_item_model(nbttag: str) -> str:
    if not isinstance(nbttag, str):
        return ""
    match = ITEM_MODEL_PATTERN.search(nbttag)
    return match.group(1) if match else ""


def convert_material(itemid: str, damage: int) -> tuple[str, int]:
    itemid = (itemid or "").strip().lower()
    path = itemid[len("minecraft:"):] if itemid.startswith("minecraft:") else itemid
    if not path:
        return "", damage
    legacy = LEGACY_MATERIALS.get(path)
    if legacy:
        if legacy == "SKULL_ITEM" and not (0 <= damage < 16):
            damage = 3
        return legacy, damage
    return "minecraft:" + path, damage


def book_title(lore: list[str]) -> str | None:
    """Display title of an enchanted book lore, e.g. "Smite VI" or "Duplex I"."""
    cleaned = [strip_formatting(line) for line in lore if isinstance(line, str)]
    for line in cleaned[1:]:
        if not line or line.lower() == "combinable in anvil":
            continue
        if len(line) <= 40 and ROMAN_LEVEL.search(line) and ":" not in line:
            return line
        return None
    return None


def normalized_key(name: str) -> str:
    return clean_name(name).lower()


def build_rows(items: dict[str, dict]) -> tuple[list[tuple[str, str, str, int, str, str]], int]:
    entries: dict[str, tuple[str, tuple[str, str, int, str, str]]] = {}
    conflicts: set[str] = set()

    def add(name: str, row: tuple[str, str, int, str, str]) -> None:
        name = clean_name(name)
        key = name.lower()
        if not name or not key or "\t" in name or len(name) > 120:
            return
        existing = entries.get(key)
        if existing is not None:
            if existing[1] != row:
                conflicts.add(key)
            return
        entries[key] = (name, row)

    for filename, data in items.items():
        if not isinstance(data, dict):
            continue
        item_id = data.get("internalname") or filename.rsplit("/", 1)[-1].removesuffix(".json")
        if not isinstance(item_id, str) or not item_id.strip():
            continue
        item_id = item_id.strip()
        display_name = data.get("displayname")
        if not isinstance(display_name, str):
            continue
        nbttag = data.get("nbttag", "")
        damage_raw = data.get("damage", 0)
        damage = damage_raw if isinstance(damage_raw, int) and not isinstance(damage_raw, bool) else 0
        material, damage = convert_material(data.get("itemid", ""), damage)
        if not material:
            continue
        skin_hash = extract_skin_hash(nbttag)
        item_model = extract_item_model(nbttag)
        # NEU sets ItemModel:"minecraft:player_head" on every head. Keep it empty when the head has a
        # skin so ItemIcons builds the real textured head instead of returning an untextured head.
        if skin_hash and item_model in ("minecraft:player_head", "minecraft:skull"):
            item_model = ""
        row = (
            item_id,
            material,
            damage,
            skin_hash,
            item_model,
        )
        cleaned_display = clean_name(display_name)
        add(cleaned_display, row)
        if cleaned_display == "Enchanted Book":
            lore = data.get("lore")
            if isinstance(lore, list):
                title = book_title(lore)
                if title:
                    add(f"Enchanted Book ({title})", row)

    for key in conflicts:
        entries.pop(key, None)
    rows = sorted(((name, *row) for name, row in entries.values()), key=lambda row: (row[0].lower(), row[0]))
    return rows, len(conflicts)


def load_items(args: argparse.Namespace) -> dict[str, dict]:
    if args.zip:
        archive_bytes = Path(args.zip).read_bytes()
    else:
        print("Downloading NEU repository archive...")
        archive_bytes = fetch(ZIP_URL)
        print(f"Downloaded {len(archive_bytes) / (1024 * 1024):.1f} MB")
    items: dict[str, dict] = {}
    with zipfile.ZipFile(io.BytesIO(archive_bytes)) as archive:
        for member in archive.namelist():
            if "/items/" not in member or not member.endswith(".json"):
                continue
            try:
                items[member] = json.loads(archive.read(member).decode("utf-8"))
            except (ValueError, UnicodeDecodeError):
                continue
    return items


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--zip", help="local NEU repository archive (.zip) instead of downloading")
    parser.add_argument("--output", default=str(DEFAULT_OUTPUT), help="output .tsv.gz path")
    args = parser.parse_args()

    items = load_items(args)
    if not items:
        print("No NEU items found in the archive", file=sys.stderr)
        return 1
    rows, conflicts = build_rows(items)
    if not rows:
        print("No usable NEU drop rows were built", file=sys.stderr)
        return 1

    fetched = int(time.time() * 1000)
    header = [
        "# raccoonmod-skyblock-drops v1",
        "# source=https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO",
        f"# fetched={fetched}",
        f"# count={len(rows)}",
    ]
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    with gzip.open(output, "wt", encoding="utf-8", newline="\n", compresslevel=9) as handle:
        handle.write("\n".join(header + ["\t".join([name, *[str(value) for value in row]]) for name, *row in rows]) + "\n")

    with_skin = sum(1 for row in rows if row[4])
    with_model = sum(1 for row in rows if row[5])
    print(f"Read {len(items)} NEU items, skipped {conflicts} ambiguous names")
    print(f"Wrote {len(rows)} drop names ({with_skin} player-head skins, {with_model} item models) to {output}")
    print(f"Compressed size: {output.stat().st_size} bytes")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

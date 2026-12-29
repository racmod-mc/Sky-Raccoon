#!/usr/bin/env python3
"""Build the bundled Hypixel SkyBlock item snapshot used by Raccoon Rare Drops.

The mod embeds the resulting ``skyblock_items.tsv.gz`` so it can show the real icon of
every SkyBlock drop (custom player heads, resource-pack item models, vanilla materials)
without shipping a manual name -> icon table. At runtime the mod refreshes its own copy
from the same public API, so adding new SkyBlock items does not require a mod update.

Usage:
    python tools/update_skyblock_items.py                      # fetch the public API
    python tools/update_skyblock_items.py --input items.json   # use a local API dump
    python tools/update_skyblock_items.py --output somewhere.tsv.gz
"""

from __future__ import annotations

import argparse
import base64
import gzip
import json
import re
import sys
import time
import urllib.request
from pathlib import Path

API_URL = "https://api.hypixel.net/v2/resources/skyblock/items"
PROJECT_ROOT = Path(__file__).resolve().parent.parent
DEFAULT_OUTPUT = PROJECT_ROOT / "src/main/resources/assets/raccoonmod/skyblock_items.tsv.gz"

SECTION_CODE = re.compile("\u00a7.")
LEGACY_COLOR_TOKEN = re.compile("%%[A-Za-z0-9_]+%%")
WHITESPACE = re.compile(r"\s+")
HEX_HASH = re.compile(r"[0-9a-fA-F]{8,128}")


def sanitize_name(name: str) -> str:
    """Remove chat formatting tokens and normalise whitespace."""
    text = SECTION_CODE.sub("", name or "")
    text = LEGACY_COLOR_TOKEN.sub("", text)
    text = WHITESPACE.sub(" ", text)
    return text.strip()


def extract_skin_hash(item: dict) -> str:
    """Return the textures.minecraft.net hash of a player-head skin, or ''."""
    skin = item.get("skin")
    if not isinstance(skin, dict):
        return ""
    value = skin.get("value")
    if not isinstance(value, str) or not value:
        return ""
    try:
        padded = value + "=" * (-len(value) % 4)
        decoded = base64.b64decode(padded).decode("utf-8")
        payload = json.loads(decoded)
        url = payload["textures"]["SKIN"]["url"]
        texture_hash = url.rstrip("/").rsplit("/", 1)[-1]
    except Exception:
        return ""
    return texture_hash if HEX_HASH.fullmatch(texture_hash) else ""


def to_rows(payload: dict) -> list[str]:
    rows = []
    for item in payload.get("items", []):
        if not isinstance(item, dict):
            continue
        raw_name = item.get("name")
        item_id = item.get("id")
        material = item.get("material")
        if not isinstance(raw_name, str) or not isinstance(material, str):
            continue
        name = sanitize_name(raw_name)
        if not name or "\t" in name:
            continue
        durability = item.get("durability")
        data_field = str(durability) if isinstance(durability, int) else ""
        skin_hash = extract_skin_hash(item)
        item_model = item.get("item_model")
        model_field = item_model if isinstance(item_model, str) else ""
        id_field = item_id if isinstance(item_id, str) else ""
        npc_raw = item.get("npc_sell_price")
        npc_field = ""
        if isinstance(npc_raw, (int, float)) and not isinstance(npc_raw, bool) and npc_raw > 0:
            npc_field = str(int(round(npc_raw)))
        rows.append("\t".join([name, id_field, material, data_field, skin_hash, model_field, npc_field]))
    rows.sort(key=lambda row: (row.split("\t", 1)[0].lower(), row))
    return rows


def build_payload(args: argparse.Namespace) -> dict:
    if args.input:
        with open(args.input, "r", encoding="utf-8") as handle:
            return json.load(handle)
    request = urllib.request.Request(API_URL, headers={"User-Agent": "raccoonmod/1.0 (+skyblock items snapshot)"})
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.loads(response.read().decode("utf-8"))


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--input", help="local JSON dump of the Hypixel items API (skips the download)")
    parser.add_argument("--output", default=str(DEFAULT_OUTPUT), help="output .tsv.gz path")
    args = parser.parse_args()

    payload = build_payload(args)
    if not payload.get("success", True):
        print("Hypixel API returned success=false", file=sys.stderr)
        return 1
    rows = to_rows(payload)
    if not rows:
        print("No items found in the API payload", file=sys.stderr)
        return 1

    updated = payload.get("lastUpdated", 0)
    fetched = int(time.time() * 1000)
    header = [
        "# raccoonmod-skyblock-items v1",
        f"# updated={updated}",
        f"# fetched={fetched}",
        f"# count={len(rows)}",
    ]
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    with gzip.open(output, "wt", encoding="utf-8", newline="\n", compresslevel=9) as handle:
        handle.write("\n".join(header + rows) + "\n")

    skins = sum(1 for row in rows if row.split("\t")[4])
    models = sum(1 for row in rows if row.split("\t")[5])
    npc_prices = sum(1 for row in rows if row.split("\t")[6])
    print(f"Wrote {len(rows)} items ({skins} player-head skins, {models} item models, {npc_prices} NPC sell prices) to {output}")
    print(f"Compressed size: {output.stat().st_size} bytes")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

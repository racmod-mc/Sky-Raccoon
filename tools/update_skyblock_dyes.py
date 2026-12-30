"""Build the bundled Hypixel SkyBlock dye head texture table used by Sky Raccoon.

SkyBlock dyes are custom player heads (not vanilla dye items), so this script
reads the public NotEnoughUpdates item repository and writes one line per dye:

    <display name>\\t<skin texture hash>

The skin hash points at https://textures.minecraft.net/texture/<hash> and is
used to render the dye as a player head in the drop animation.

Usage:
    python tools/update_skyblock_dyes.py
"""
from __future__ import annotations

import base64
import json
import re
import sys
import urllib.parse
import urllib.request

TREE_URL = "https://api.github.com/repos/NotEnoughUpdates/NotEnoughUpdates-REPO/git/trees/master?recursive=1"
RAW_ITEM_URL = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/"
OUTPUT = "src/main/resources/assets/raccoonmod/skyblock_dyes.tsv"

HEADERS = {"User-Agent": "raccoonmod/1.0 (+skyblock dye heads)"}
SECTION_CODE = re.compile("\u00a7.")
VALUE_PATTERN = re.compile(r'Value:"([A-Za-z0-9+/=]{40,})"')
HEX_HASH = re.compile(r"^[0-9a-fA-F]{8,128}$")


def fetch(url: str) -> bytes:
    request = urllib.request.Request(url, headers=HEADERS)
    with urllib.request.urlopen(request, timeout=60) as response:
        return response.read()


def skin_hash(raw_file: str) -> str | None:
    try:
        data = json.loads(raw_file)
    except ValueError:
        return None
    nbttag = data.get("nbttag")
    if not isinstance(nbttag, str):
        return None
    for encoded in VALUE_PATTERN.findall(nbttag):
        try:
            padding = (4 - len(encoded) % 4) % 4
            payload = json.loads(base64.b64decode(encoded + "=" * padding).decode("utf-8"))
            url = payload["textures"]["SKIN"]["url"]
        except (ValueError, KeyError, TypeError):
            continue
        trimmed = url.strip().rstrip("/")
        candidate = trimmed.rsplit("/", 1)[-1]
        if HEX_HASH.match(candidate):
            return candidate
    return None


def clean_name(display_name: str) -> str:
    return SECTION_CODE.sub("", display_name).strip()


def main() -> int:
    print("Fetching NEU tree...")
    tree = json.loads(fetch(TREE_URL).decode("utf-8"))
    dye_ids = []
    for entry in tree.get("tree", []):
        path = entry.get("path", "")
        if path.startswith("items/DYE_") and path.endswith(".json"):
            dye_ids.append(path[len("items/"):-len(".json")])
    dye_ids.sort()

    rows: dict[str, tuple[str, str]] = {}
    missing: list[str] = []
    for item_id in dye_ids:
        raw = fetch(RAW_ITEM_URL + urllib.parse.quote(f"items/{item_id}.json")).decode("utf-8")
        data = json.loads(raw)
        display_name = clean_name(data.get("displayname", ""))
        texture = skin_hash(raw)
        if not display_name or texture is None:
            missing.append(item_id)
            continue
        rows[display_name.lower()] = (display_name, texture)
        print(f"  {display_name} <- {item_id} ({texture[:12]}...)")

    lines = ["# raccoonmod-skyblock-dyes v1", "# name\tskinHash"]
    for key in sorted(rows):
        name, texture = rows[key]
        lines.append(f"{name}\t{texture}")
    with open(OUTPUT, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("\n".join(lines) + "\n")
    print(f"Wrote {len(rows)} dyes to {OUTPUT}")
    if missing:
        print("Missing: " + ", ".join(missing))
    return 0


if __name__ == "__main__":
    sys.exit(main())

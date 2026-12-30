#!/usr/bin/env python3
"""Génère la feuille d'emojis de chat et la police bitmap Minecraft.

Les images viennent du jeu d'emojis 3D Microsoft Fluent Emoji (licence MIT,
https://github.com/microsoft/fluentui-emoji). Le script les télécharge (mises en cache dans
build/tmp/emoji_sources), les réduit en 32 x 32 pixels et écrit la feuille de sprites et la
police bitmap. Aucune dépendance externe : PNG lu/écrit à la main avec zlib.

Lancer depuis la racine du projet :  python tools/generate_emojis.py

Produit :
  src/main/resources/assets/raccoonmod/textures/font/emoji.png   (grille de 8 colonnes, 32 x 32 par emoji)
  src/main/resources/assets/raccoonmod/font/emoji.json           (police bitmap raccoonmod:emoji)
  src/main/resources/assets/raccoonmod/emojis.txt                (noms des emojis, dans l'ordre)
  build/tmp/emoji_preview.png                                    (aperçu, si RACCOON_PREVIEW != "0")

Pour ajouter un emoji : ajouter une entrée (nom, "Dossier/3D/fichier.png") à la fin de la liste
EMOJIS ci-dessous (le chemin est celui du dossier assets/ du dépôt Fluent Emoji), puis relancer ce
script et reconstruire le mod. Rien d'autre à modifier : la classe Java Emojis lit la liste des noms
dans emojis.txt.

L'ordre de la liste EMOJIS est important : chaque emoji occupe le point de code
U+E000 + son index (zone privée Unicode).
"""

from __future__ import annotations

import json
import os
import struct
import urllib.parse
import urllib.request
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "raccoonmod")
TEXTURE_OUT = os.path.join(ASSETS, "textures", "font", "emoji.png")
FONT_OUT = os.path.join(ASSETS, "font", "emoji.json")
NAMES_OUT = os.path.join(ASSETS, "emojis.txt")
PREVIEW_OUT = os.path.join(ROOT, "build", "tmp", "emoji_preview.png")
CACHE_DIR = os.path.join(ROOT, "build", "tmp", "emoji_sources")

RAW_BASE = "https://raw.githubusercontent.com/microsoft/fluentui-emoji/main/assets/"

CELL = 32
GRID_COLS = 8
FONT_HEIGHT = 9
FONT_ASCENT = 8
BASE_CODEPOINT = 0xE000

# (nom du jeton, chemin de l'image 3D dans le dépôt Fluent Emoji) — l'ordre définit U+E000 + index.
EMOJIS = [
    ("smile", "Slightly smiling face/3D/slightly_smiling_face_3d.png"),
    ("grin", "Grinning face/3D/grinning_face_3d.png"),
    ("joy", "Face with tears of joy/3D/face_with_tears_of_joy_3d.png"),
    ("wink", "Winking face/3D/winking_face_3d.png"),
    ("love", "Smiling face with heart-eyes/3D/smiling_face_with_heart-eyes_3d.png"),
    ("cool", "Smiling face with sunglasses/3D/smiling_face_with_sunglasses_3d.png"),
    ("think", "Thinking face/3D/thinking_face_3d.png"),
    ("sad", "Slightly frowning face/3D/slightly_frowning_face_3d.png"),
    ("cry", "Loudly crying face/3D/loudly_crying_face_3d.png"),
    ("angry", "Angry face/3D/angry_face_3d.png"),
    ("shock", "Astonished face/3D/astonished_face_3d.png"),
    ("dead", "Dizzy/3D/dizzy_3d.png"),
    ("heart", "Red heart/3D/red_heart_3d.png"),
    ("broken_heart", "Broken heart/3D/broken_heart_3d.png"),
    ("fire", "Fire/3D/fire_3d.png"),
    ("star", "Star/3D/star_3d.png"),
    ("check", "Check mark button/3D/check_mark_button_3d.png"),
    ("cross", "Cross mark/3D/cross_mark_3d.png"),
    ("warning", "Warning/3D/warning_3d.png"),
    ("skull", "Skull/3D/skull_3d.png"),
    ("coin", "Coin/3D/coin_3d.png"),
    ("gem", "Gem stone/3D/gem_stone_3d.png"),
    ("sword", "Crossed swords/3D/crossed_swords_3d.png"),
    ("pickaxe", "Pick/3D/pick_3d.png"),
    ("crown", "Crown/3D/crown_3d.png"),
    ("trash", "Wastebasket/3D/wastebasket_3d.png"),
    ("raccoon", "Raccoon/3D/raccoon_3d.png"),
    ("eyes", "Eyes/3D/eyes_3d.png"),
    ("thumbsup", "Thumbs up/Default/3D/thumbs_up_3d_default.png"),
    ("thumbsdown", "Thumbs down/Default/3D/thumbs_down_3d_default.png"),
    ("wave", "Waving hand/Default/3D/waving_hand_3d_default.png"),
    ("gift", "Wrapped gift/3D/wrapped_gift_3d.png"),
    ("rose", "Rose/3D/rose_3d.png"),
    ("wilted_rose", "Wilted flower/3D/wilted_flower_3d.png"),
    ("sunflower", "Sunflower/3D/sunflower_3d.png"),
    ("clover", "Four leaf clover/3D/four_leaf_clover_3d.png"),
    ("potion", "Alembic/3D/alembic_3d.png"),
    ("book", "Closed book/3D/closed_book_3d.png"),
    ("apple", "Red apple/3D/red_apple_3d.png"),
    ("package", "Package/3D/package_3d.png"),
    ("key", "Key/3D/key_3d.png"),
    ("shield", "Shield/3D/shield_3d.png"),
    ("ghost", "Ghost/3D/ghost_3d.png"),
    ("sparkles", "Sparkles/3D/sparkles_3d.png"),
    ("bell", "Bell/3D/bell_3d.png"),
    ("moon", "Crescent moon/3D/crescent_moon_3d.png"),
    ("sun", "Sun/3D/sun_3d.png"),
    ("trophy", "Trophy/3D/trophy_3d.png"),
]


def validate():
    names = set()
    for name, asset in EMOJIS:
        if not name or not all(c.islower() or c.isdigit() or c == "_" for c in name):
            raise ValueError(f"invalid emoji name: {name!r}")
        if name in names:
            raise ValueError(f"duplicate emoji name: {name}")
        if not asset.endswith(".png"):
            raise ValueError(f"{name}: unexpected asset path {asset!r}")
        names.add(name)


def fetch_asset(name, rel_path):
    crc = zlib.crc32(rel_path.encode("utf-8")) & 0xFFFFFFFF
    cached = os.path.join(CACHE_DIR, f"{name}-{crc:08x}.png")
    if os.path.isfile(cached) and os.path.getsize(cached) > 0:
        return cached
    url = RAW_BASE + urllib.parse.quote(rel_path)
    os.makedirs(CACHE_DIR, exist_ok=True)
    try:
        with urllib.request.urlopen(url, timeout=60) as response:
            data = response.read()
    except OSError as exc:
        raise SystemExit(f"{name}: cannot download {url} ({exc})") from exc
    if not data.startswith(b"\x89PNG\r\n\x1a\n"):
        raise SystemExit(f"{name}: {url} did not return a PNG")
    with open(cached, "wb") as f:
        f.write(data)
    return cached


def read_png(path):
    """Lit un PNG 8 bits RGB/RGBA non entrelacé ; renvoie (largeur, hauteur, canaux, lignes)."""
    with open(path, "rb") as f:
        data = f.read()
    if not data.startswith(b"\x89PNG\r\n\x1a\n"):
        raise ValueError(f"{path}: not a PNG")
    pos = 8
    width = height = bpp = None
    idat = bytearray()
    while pos + 8 <= len(data):
        length = struct.unpack(">I", data[pos:pos + 4])[0]
        tag = data[pos + 4:pos + 8]
        chunk = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if tag == b"IHDR":
            width, height, depth, color_type, _, _, interlace = struct.unpack(">IIBBBBB", chunk)
            if depth != 8 or interlace != 0 or color_type not in (2, 6):
                raise ValueError(f"{path}: unsupported PNG format (depth {depth}, type {color_type}, interlace {interlace})")
            bpp = 4 if color_type == 6 else 3
        elif tag == b"IDAT":
            idat.extend(chunk)
        elif tag == b"IEND":
            break
    if width is None or height is None or bpp is None:
        raise ValueError(f"{path}: missing IHDR")
    raw = zlib.decompress(bytes(idat))
    stride = width * bpp
    rows = []
    prev = bytearray(stride)
    p = 0
    for _ in range(height):
        filter_type = raw[p]
        p += 1
        line = bytearray(raw[p:p + stride])
        p += stride
        if filter_type == 1:
            for i in range(bpp, stride):
                line[i] = (line[i] + line[i - bpp]) & 0xFF
        elif filter_type == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif filter_type == 3:
            for i in range(stride):
                left = line[i - bpp] if i >= bpp else 0
                line[i] = (line[i] + ((left + prev[i]) >> 1)) & 0xFF
        elif filter_type == 4:
            for i in range(stride):
                left = line[i - bpp] if i >= bpp else 0
                up = prev[i]
                up_left = prev[i - bpp] if i >= bpp else 0
                pa = abs(up - up_left)
                pb = abs(left - up_left)
                pc = abs(left + up - 2 * up_left)
                predictor = left if (pa <= pb and pa <= pc) else (up if pb <= pc else up_left)
                line[i] = (line[i] + predictor) & 0xFF
        elif filter_type != 0:
            raise ValueError(f"{path}: unknown PNG filter {filter_type}")
        rows.append(line)
        prev = line
    return width, height, bpp, rows


def scale_down(width, height, bpp, rows):
    """Réduit l'image en CELL x CELL par moyenne de surface (prémultipliée par l'alpha)."""
    out = []
    for ty in range(CELL):
        y0 = ty * height // CELL
        y1 = max(y0 + 1, (ty + 1) * height // CELL)
        line = []
        for tx in range(CELL):
            x0 = tx * width // CELL
            x1 = max(x0 + 1, (tx + 1) * width // CELL)
            red = green = blue = alpha = 0
            for y in range(y0, y1):
                row = rows[y]
                for x in range(x0, x1):
                    i = x * bpp
                    a = row[i + 3] if bpp == 4 else 255
                    if a:
                        red += row[i] * a
                        green += row[i + 1] * a
                        blue += row[i + 2] * a
                        alpha += a
            count = (x1 - x0) * (y1 - y0)
            if alpha == 0:
                line.append((0, 0, 0, 0))
            else:
                line.append((
                    round(red / alpha),
                    round(green / alpha),
                    round(blue / alpha),
                    round(alpha / count),
                ))
        out.append(line)
    return out


def write_png(path, width, height, pixels):
    """pixels: liste de lignes, chaque ligne une liste de tuples RGBA."""
    raw = bytearray()
    for row in pixels:
        raw.append(0)
        for px in row:
            raw.extend(px)

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    data = (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
        + chunk(b"IDAT", zlib.compress(bytes(raw), 9))
        + chunk(b"IEND", b"")
    )
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(data)


def build_sheet():
    cols = GRID_COLS
    grid_rows = (len(EMOJIS) + cols - 1) // cols
    width = cols * CELL
    height = grid_rows * CELL
    sheet = [[(0, 0, 0, 0)] * width for _ in range(height)]
    for index, (name, asset) in enumerate(EMOJIS):
        path = fetch_asset(name, asset)
        w, h, bpp, rows = read_png(path)
        sprite = scale_down(w, h, bpp, rows)
        ox = (index % cols) * CELL
        oy = (index // cols) * CELL
        for y in range(CELL):
            for x in range(CELL):
                sheet[oy + y][ox + x] = sprite[y][x]
    return width, height, grid_rows, sheet


def build_preview(sheet, grid_rows):
    scale = 3
    gap = 6
    cols = GRID_COLS
    cell = CELL * scale
    out_w = cols * cell + (cols + 1) * gap
    out_h = grid_rows * cell + (grid_rows + 1) * gap
    bg = (24, 24, 30, 255)
    grid = [[bg] * out_w for _ in range(out_h)]
    for index in range(len(EMOJIS)):
        col = index % GRID_COLS
        row = index // GRID_COLS
        ox = gap + col * (cell + gap)
        oy = gap + row * (cell + gap)
        sx = col * CELL
        sy = row * CELL
        for y in range(cell):
            for x in range(cell):
                px = sheet[sy + y // scale][sx + x // scale]
                if px[3] == 0:
                    px = (40, 40, 48, 255) if ((x // scale + y // scale) % 2 == 0) else (32, 32, 40, 255)
                elif px[3] < 255:
                    px = (
                        (px[0] * px[3] + 32 * (255 - px[3])) // 255,
                        (px[1] * px[3] + 32 * (255 - px[3])) // 255,
                        (px[2] * px[3] + 40 * (255 - px[3])) // 255,
                        255,
                    )
                grid[oy + y][ox + x] = px
    return out_w, out_h, grid


def build_font_json(grid_rows):
    lines = []
    for row in range(grid_rows):
        cps = [BASE_CODEPOINT + row * GRID_COLS + col for col in range(GRID_COLS)]
        lines.append("".join(chr(cp) for cp in cps))
    document = {
        "providers": [
            {
                "type": "bitmap",
                "file": "raccoonmod:font/emoji.png",
                "height": FONT_HEIGHT,
                "ascent": FONT_ASCENT,
                "chars": lines,
            }
        ]
    }
    return json.dumps(document, ensure_ascii=True, indent=2) + "\n"


def main():
    validate()
    width, height, grid_rows, sheet = build_sheet()
    write_png(TEXTURE_OUT, width, height, sheet)
    print("wrote", os.path.relpath(TEXTURE_OUT, ROOT), f"{width}x{height}", f"({len(EMOJIS)} emojis)")
    os.makedirs(os.path.dirname(FONT_OUT), exist_ok=True)
    with open(FONT_OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write(build_font_json(grid_rows))
    print("wrote", os.path.relpath(FONT_OUT, ROOT))
    with open(NAMES_OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(name for name, _ in EMOJIS) + "\n")
    print("wrote", os.path.relpath(NAMES_OUT, ROOT))
    if os.environ.get("RACCOON_PREVIEW", "1") == "1":
        pw, ph, preview = build_preview(sheet, grid_rows)
        write_png(PREVIEW_OUT, pw, ph, preview)
        print("preview", os.path.relpath(PREVIEW_OUT, ROOT))


if __name__ == "__main__":
    main()

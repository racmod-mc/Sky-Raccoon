#!/usr/bin/env python3
"""Génère la feuille d'emojis de chat et la police bitmap Minecraft.

Les images viennent du jeu d'emojis 3D Microsoft Fluent Emoji (licence MIT,
https://github.com/microsoft/fluentui-emoji). Le script les télécharge (mises en cache dans
build/tmp/emoji_sources), les réduit en 32 x 32 pixels et écrit la feuille de sprites et la
police bitmap. Aucune dépendance externe : PNG lu/écrit à la main avec zlib.

Tous les emojis Fluent Emoji qui ont une image 3D sont inclus : la liste complète des fichiers du
dépôt GitHub est lue automatiquement (mise en cache elle aussi dans build/tmp/emoji_sources). Pour
les emojis qui existent en plusieurs couleurs / carnations, seule la variante « Default » est
utilisée : chaque emoji n'apparaît qu'une fois.

Lancer depuis la racine du projet :  python tools/generate_emojis.py

Produit :
  src/main/resources/assets/raccoonmod/textures/font/emoji.png   (grille de 32 colonnes, 32 x 32 par emoji)
  src/main/resources/assets/raccoonmod/font/emoji.json           (police bitmap raccoonmod:emoji)
  src/main/resources/assets/raccoonmod/emojis.txt                (noms des emojis, dans l'ordre)
  src/main/resources/assets/raccoonmod/emojis_categories.txt     (catégorie de chaque emoji, même ordre)
  build/tmp/emoji_preview.png                                    (aperçu, si RACCOON_PREVIEW != "0")

Les catégories sont les groupes officiels Unicode (Smileys & Emotion, People & Body,
Animals & Nature, Food & Drink, Travel & Places, Activities, Objects, Symbols, Flags), lus
dans emoji-test.txt (https://www.unicode.org/Public/emoji/latest/emoji-test.txt) et associés
au nom du dossier Fluent Emoji. Le fichier emoji-test.txt est mis en cache dans
build/tmp/emoji_sources. Les dossiers absents du fichier Unicode sont listés dans
CATEGORY_OVERRIDES.

Pour changer le nom court d'un emoji ou en placer un en premier : ajouter ou modifier une entrée
(nom, "Dossier/3D/fichier.png") dans la liste EMOJIS ci-dessous (le chemin est celui du dossier
assets/ du dépôt Fluent Emoji). Les autres emojis Fluent sont ajoutés automatiquement après, triés
par nom. Relancer ce script puis reconstruire le mod. Rien d'autre à modifier : la classe Java
Emojis lit la liste des noms dans emojis.txt.

Pour voir un nouvel emoji ajouté au dépôt Fluent Emoji, lancer avec RACCOON_REFRESH_LIST=1 (ou
supprimer build/tmp/emoji_sources/fluent_tree.json).

L'ordre de la liste finale est important : chaque emoji occupe le point de code
U+E000 + son index (zone privée Unicode).
"""

from __future__ import annotations

import concurrent.futures
import json
import os
import re
import struct
import unicodedata
import urllib.parse
import urllib.request
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "raccoonmod")
TEXTURE_OUT = os.path.join(ASSETS, "textures", "font", "emoji.png")
FONT_OUT = os.path.join(ASSETS, "font", "emoji.json")
NAMES_OUT = os.path.join(ASSETS, "emojis.txt")
CATEGORIES_OUT = os.path.join(ASSETS, "emojis_categories.txt")
PREVIEW_OUT = os.path.join(ROOT, "build", "tmp", "emoji_preview.png")
CACHE_DIR = os.path.join(ROOT, "build", "tmp", "emoji_sources")

RAW_BASE = "https://raw.githubusercontent.com/microsoft/fluentui-emoji/main/assets/"
TREE_URL = "https://api.github.com/repos/microsoft/fluentui-emoji/git/trees/main?recursive=1"
EMOJI_TEST_URL = "https://www.unicode.org/Public/emoji/latest/emoji-test.txt"

CELL = 32
GRID_COLS = 32
FONT_HEIGHT = 9
FONT_ASCENT = 8
BASE_CODEPOINT = 0xE000

# Catégories affichées dans le sélecteur d'emojis, dans leur ordre d'affichage (onglets).
CATEGORY_ORDER = ["smileys", "people", "animals", "food", "travel", "activities", "objects", "symbols", "flags"]
# Groupes du fichier emoji-test.txt d'Unicode -> identifiant de catégorie.
GROUP_TO_CATEGORY = {
    "Smileys & Emotion": "smileys",
    "People & Body": "people",
    "Animals & Nature": "animals",
    "Food & Drink": "food",
    "Travel & Places": "travel",
    "Activities": "activities",
    "Objects": "objects",
    "Symbols": "symbols",
    "Flags": "flags",
}
# Dossiers Fluent Emoji dont le nom ne correspond à aucun nom officiel du fichier emoji-test.txt.
# Clé : nom du dossier normalisé (minuscules, espaces), valeur : identifiant de catégorie.
CATEGORY_OVERRIDES = {
    "blackbird": "animals",
    "hugging face": "smileys",
    "keycap asterisk": "symbols",
    "keycap hashtag": "symbols",
    "knocked out face": "smileys",
    "phoenix bird": "animals",
    "pouting face": "smileys",
    "red triangle": "symbols",
    "man blonde hair": "people",
    "woman blonde hair": "people",
    "person blonde hair": "people",
    "man deaf": "people",
    "woman deaf": "people",
    "person deaf": "people",
    "man merpeople": "people",
    "woman merpeople": "people",
    "person merpeople": "people",
    "man with bunny ears": "people",
    "woman with bunny ears": "people",
    "person with bunny ears": "people",
    "man wrestling": "people",
    "woman wrestling": "people",
    "person wrestling": "people",
    "person elf": "people",
    "person fairy": "people",
    "person genie": "people",
    "person mage": "people",
    "person superhero": "people",
    "person supervillain": "people",
    "person vampire": "people",
    "person zombie": "people",
}

# Noms courts historiques (gardés tels quels en tête de liste, donc aux mêmes codepoints).
# Tous les autres emojis Fluent Emoji 3D sont ajoutés automatiquement après, triés par nom.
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


def validate(emojis):
    names = set()
    for name, asset in emojis:
        if not name or not all(c.islower() or c.isdigit() or c == "_" for c in name):
            raise ValueError(f"invalid emoji name: {name!r}")
        if name in names:
            raise ValueError(f"duplicate emoji name: {name}")
        if not asset.endswith(".png"):
            raise ValueError(f"{name}: unexpected asset path {asset!r}")
        names.add(name)
    if len(emojis) > 0x10000 - BASE_CODEPOINT:
        raise ValueError(f"too many emojis for the private-use area: {len(emojis)}")


def asset_key(rel_path):
    return zlib.crc32(rel_path.encode("utf-8")) & 0xFFFFFFFF


def fetch_asset(name, rel_path):
    crc = asset_key(rel_path)
    cached = os.path.join(CACHE_DIR, f"{crc:08x}.png")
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


def prefetch(emojis):
    """Télécharge en parallèle les images manquantes dans le cache."""
    pending = [
        (name, asset)
        for name, asset in emojis
        if not os.path.isfile(os.path.join(CACHE_DIR, f"{asset_key(asset):08x}.png"))
    ]
    if not pending:
        return
    print(f"downloading {len(pending)} emoji images...")
    with concurrent.futures.ThreadPoolExecutor(max_workers=12) as pool:
        futures = [pool.submit(fetch_asset, name, asset) for name, asset in pending]
        for done, future in enumerate(concurrent.futures.as_completed(futures), 1):
            future.result()
            if done % 200 == 0 or done == len(pending):
                print(f"  {done}/{len(pending)}")


def fetch_tree():
    """Chemins des fichiers du dépôt Fluent Emoji (liste mise en cache dans build/tmp/emoji_sources)."""
    cache = os.path.join(CACHE_DIR, "fluent_tree.json")
    doc = None
    refresh = os.environ.get("RACCOON_REFRESH_LIST") == "1"
    if not refresh and os.path.isfile(cache) and os.path.getsize(cache) > 0:
        with open(cache, encoding="utf-8") as f:
            doc = json.load(f)
    if doc is None:
        request = urllib.request.Request(TREE_URL, headers={"User-Agent": "sky-raccoon-emojis"})
        try:
            with urllib.request.urlopen(request, timeout=120) as response:
                data = response.read()
        except OSError as exc:
            raise SystemExit(f"cannot list the Fluent Emoji repository ({exc})") from exc
        doc = json.loads(data.decode("utf-8"))
        os.makedirs(CACHE_DIR, exist_ok=True)
        with open(cache, "w", encoding="utf-8", newline="\n") as f:
            f.write(json.dumps(doc))
    if doc.get("truncated"):
        raise SystemExit("the Fluent Emoji file list is truncated")
    return [entry["path"] for entry in doc.get("tree", []) if entry.get("type") == "blob"]


def slugify(text):
    """Nom de jeton : minuscules ASCII, chiffres et tirets bas ("Thumbs up" -> thumbs_up)."""
    ascii_text = unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode("ascii")
    return re.sub(r"[^a-z0-9]+", "_", ascii_text.lower()).strip("_")


def discover_emojis():
    """Tous les emojis Fluent Emoji qui ont une image 3D : le fichier principal du dossier, ou la
    variante « Default » pour les emojis qui existent en plusieurs couleurs / carnations."""
    by_emoji = {}
    for path in fetch_tree():
        parts = path.split("/")
        if len(parts) == 4 and parts[0] == "assets" and parts[2] == "3D" and parts[3].endswith(".png"):
            by_emoji.setdefault(parts[1], path[len("assets/"):])
        elif (
            len(parts) == 5
            and parts[0] == "assets"
            and parts[2] == "Default"
            and parts[3] == "3D"
            and parts[4].endswith(".png")
        ):
            by_emoji.setdefault(parts[1], path[len("assets/"):])
    result = []
    for folder, asset in by_emoji.items():
        slug = slugify(folder)
        if slug:
            result.append((slug, asset))
    result.sort(key=lambda item: item[0])
    return result


def normalize_name(text):
    """Nom comparable : minuscules ASCII, chiffres et espaces simples."""
    ascii_text = unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode("ascii").lower()
    return re.sub(r"[^a-z0-9]+", " ", ascii_text).strip()


def fetch_emoji_groups():
    """Catégorie de chaque nom officiel d'emoji, d'après les groupes de emoji-test.txt (Unicode)."""
    cache = os.path.join(CACHE_DIR, "emoji-test.txt")
    refresh = os.environ.get("RACCOON_REFRESH_LIST") == "1"
    text = None
    if not refresh and os.path.isfile(cache) and os.path.getsize(cache) > 0:
        with open(cache, encoding="utf-8") as f:
            text = f.read()
    if text is None:
        request = urllib.request.Request(EMOJI_TEST_URL, headers={"User-Agent": "sky-raccoon-emojis"})
        try:
            with urllib.request.urlopen(request, timeout=60) as response:
                text = response.read().decode("utf-8")
        except OSError as exc:
            raise SystemExit(f"cannot download {EMOJI_TEST_URL} ({exc})") from exc
        os.makedirs(CACHE_DIR, exist_ok=True)
        with open(cache, "w", encoding="utf-8", newline="\n") as f:
            f.write(text)
    groups = {}
    category = None
    for line in text.splitlines():
        line = line.strip()
        if line.startswith("# group:"):
            category = GROUP_TO_CATEGORY.get(line.split(":", 1)[1].strip())
            continue
        if category is None:
            continue
        match = re.match(r"^[0-9A-F ]+;\s*(?:fully-qualified|minimally-qualified|unqualified)\s*#\s*\S+\s+(.+)$", line)
        if match:
            name = re.sub(r"^E\d+(?:\.\d+)?\s+", "", match.group(1).strip())
            groups.setdefault(normalize_name(name), category)
    return groups


def classify(emojis):
    """Catégorie de chaque emoji : groupe Unicode du nom du dossier Fluent, puis CATEGORY_OVERRIDES,
    puis règles de repli (personnes, drapeaux, objets)."""
    groups = fetch_emoji_groups()
    result = []
    for name, asset in emojis:
        folder = normalize_name(asset.split("/")[0])
        category = groups.get(folder) or CATEGORY_OVERRIDES.get(folder)
        if category is None:
            if folder.startswith(("man ", "woman ", "person ", "boy ", "girl ", "baby ")):
                category = "people"
            elif "flag" in folder:
                category = "flags"
            else:
                category = "objects"
                print(f"warning: no category for {name!r} ({folder!r}), using objects")
        result.append(category)
    return result


def assemble_emojis():
    """Liste finale : les noms courts historiques d'abord, puis tous les autres emojis Fluent Emoji
    3D triés par nom, sans doublon d'image (les alias historiques gardent leur image)."""
    emojis = list(EMOJIS)
    used_names = {name for name, _ in emojis}
    used_assets = {asset.lower() for _, asset in emojis}
    for slug, asset in discover_emojis():
        if asset.lower() in used_assets:
            continue
        name = slug
        suffix = 2
        while name in used_names:
            name = f"{slug}_{suffix}"
            suffix += 1
        used_names.add(name)
        used_assets.add(asset.lower())
        emojis.append((name, asset))
    return emojis


def read_png(path):
    """Lit un PNG 8 bits RGB/RGBA/indexé non entrelacé ; renvoie (largeur, hauteur, canaux, lignes).
    Les images indexées sont converties en RGBA (canaux = 4)."""
    with open(path, "rb") as f:
        data = f.read()
    if not data.startswith(b"\x89PNG\r\n\x1a\n"):
        raise ValueError(f"{path}: not a PNG")
    pos = 8
    width = height = bpp = None
    color_type = None
    palette = None
    palette_alpha = None
    idat = bytearray()
    while pos + 8 <= len(data):
        length = struct.unpack(">I", data[pos:pos + 4])[0]
        tag = data[pos + 4:pos + 8]
        chunk = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if tag == b"IHDR":
            width, height, depth, color_type, _, _, interlace = struct.unpack(">IIBBBBB", chunk)
            if depth != 8 or interlace != 0 or color_type not in (2, 3, 6):
                raise ValueError(f"{path}: unsupported PNG format (depth {depth}, type {color_type}, interlace {interlace})")
            bpp = {2: 3, 3: 1, 6: 4}[color_type]
        elif tag == b"PLTE":
            palette = [tuple(chunk[i:i + 3]) for i in range(0, len(chunk), 3)]
        elif tag == b"tRNS":
            palette_alpha = list(chunk)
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
    if color_type == 3:
        if palette is None:
            raise ValueError(f"{path}: missing PLTE")
        expanded = []
        for line in rows:
            rgba = bytearray(width * 4)
            for x in range(width):
                index = line[x]
                red, green, blue = palette[index] if index < len(palette) else (0, 0, 0)
                alpha = palette_alpha[index] if palette_alpha is not None and index < len(palette_alpha) else 255
                rgba[x * 4:x * 4 + 4] = bytes((red, green, blue, alpha))
            expanded.append(rgba)
        rows = expanded
        bpp = 4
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


def build_sheet(emojis):
    cols = GRID_COLS
    grid_rows = (len(emojis) + cols - 1) // cols
    width = cols * CELL
    height = grid_rows * CELL
    sheet = [[(0, 0, 0, 0)] * width for _ in range(height)]
    for index, (name, asset) in enumerate(emojis):
        path = fetch_asset(name, asset)
        w, h, bpp, rows = read_png(path)
        sprite = scale_down(w, h, bpp, rows)
        ox = (index % cols) * CELL
        oy = (index // cols) * CELL
        for y in range(CELL):
            for x in range(CELL):
                sheet[oy + y][ox + x] = sprite[y][x]
    return width, height, grid_rows, sheet


def build_preview(sheet, grid_rows, count):
    scale = 3 if count <= 64 else 1
    gap = 6 if scale == 3 else 2
    cols = GRID_COLS
    cell = CELL * scale
    out_w = cols * cell + (cols + 1) * gap
    out_h = grid_rows * cell + (grid_rows + 1) * gap
    bg = (24, 24, 30, 255)
    grid = [[bg] * out_w for _ in range(out_h)]
    for index in range(count):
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


def build_font_json(grid_rows, count):
    lines = []
    for row in range(grid_rows):
        cps = []
        for col in range(GRID_COLS):
            index = row * GRID_COLS + col
            # Vanilla bitmap fonts need full rows; U+0000 pads the blank cells after the last emoji.
            cps.append(chr(BASE_CODEPOINT + index) if index < count else "\x00")
        lines.append("".join(cps))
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
    emojis = assemble_emojis()
    validate(emojis)
    categories = classify(emojis)
    if len(categories) != len(emojis) or any(category not in CATEGORY_ORDER for category in categories):
        raise SystemExit("invalid emoji categories")
    prefetch(emojis)
    width, height, grid_rows, sheet = build_sheet(emojis)
    write_png(TEXTURE_OUT, width, height, sheet)
    print("wrote", os.path.relpath(TEXTURE_OUT, ROOT), f"{width}x{height}", f"({len(emojis)} emojis)")
    os.makedirs(os.path.dirname(FONT_OUT), exist_ok=True)
    with open(FONT_OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write(build_font_json(grid_rows, len(emojis)))
    print("wrote", os.path.relpath(FONT_OUT, ROOT))
    with open(NAMES_OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(name for name, _ in emojis) + "\n")
    print("wrote", os.path.relpath(NAMES_OUT, ROOT))
    with open(CATEGORIES_OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(categories) + "\n")
    print("wrote", os.path.relpath(CATEGORIES_OUT, ROOT))
    if os.environ.get("RACCOON_PREVIEW", "1") == "1":
        pw, ph, preview = build_preview(sheet, grid_rows, len(emojis))
        write_png(PREVIEW_OUT, pw, ph, preview)
        print("preview", os.path.relpath(PREVIEW_OUT, ROOT))


if __name__ == "__main__":
    main()

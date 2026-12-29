#!/usr/bin/env python3
"""Génère les textures pixel-art du mod Raccoon Rare Drops.

Aucune dépendance externe : les PNG sont encodés à la main avec zlib.
Lancer depuis la racine du projet :  python tools/generate_assets.py
"""

from __future__ import annotations

import math
import os
import random
import struct
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "raccoonmod", "textures", "gui")
ICON_OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "raccoonmod", "icon.png")

OUTLINE = (20, 21, 28, 255)


def hexc(s: str, a: int = 255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def clamp(v, lo, hi):
    return lo if v < lo else hi if v > hi else v


def shade(c, delta):
    return (clamp(c[0] + delta, 0, 255), clamp(c[1] + delta, 0, 255), clamp(c[2] + delta, 0, 255), c[3])


def over(dst, src):
    """Alpha-composite src over dst (both RGBA tuples)."""
    sa = src[3] / 255.0
    da = dst[3] / 255.0
    oa = sa + da * (1 - sa)
    if oa <= 0:
        return (0, 0, 0, 0)
    return (
        round((src[0] * sa + dst[0] * da * (1 - sa)) / oa),
        round((src[1] * sa + dst[1] * da * (1 - sa)) / oa),
        round((src[2] * sa + dst[2] * da * (1 - sa)) / oa),
        round(oa * 255),
    )


class Canvas:
    def __init__(self, w, h):
        self.w = w
        self.h = h
        self.p = [(0, 0, 0, 0)] * (w * h)

    def copy(self):
        c = Canvas(self.w, self.h)
        c.p = list(self.p)
        return c

    def inb(self, x, y):
        return 0 <= x < self.w and 0 <= y < self.h

    def get(self, x, y):
        return self.p[y * self.w + x] if self.inb(x, y) else (0, 0, 0, 0)

    def blend(self, x, y, c):
        if not self.inb(x, y):
            return
        i = y * self.w + x
        self.p[i] = over(self.p[i], c)

    def put(self, x, y, c):
        if self.inb(x, y):
            if c[3] == 0:
                self.p[y * self.w + x] = (0, 0, 0, 0)
            else:
                self.p[y * self.w + x] = c

    def rect(self, x0, y0, x1, y1, c):
        for y in range(int(y0), int(y1) + 1):
            for x in range(int(x0), int(x1) + 1):
                self.put(x, y, c)

    def blend_rect(self, x0, y0, x1, y1, c):
        for y in range(int(y0), int(y1) + 1):
            for x in range(int(x0), int(x1) + 1):
                self.blend(x, y, c)

    def ellipse(self, cx, cy, rx, ry, c):
        for y in range(int(math.floor(cy - ry)), int(math.ceil(cy + ry)) + 1):
            for x in range(int(math.floor(cx - rx)), int(math.ceil(cx + rx)) + 1):
                dx = (x + 0.0 - cx) / rx
                dy = (y + 0.0 - cy) / ry
                if dx * dx + dy * dy <= 1.0:
                    self.put(x, y, c)

    def blend_ellipse(self, cx, cy, rx, ry, c):
        for y in range(int(math.floor(cy - ry)), int(math.ceil(cy + ry)) + 1):
            for x in range(int(math.floor(cx - rx)), int(math.ceil(cx + rx)) + 1):
                dx = (x + 0.0 - cx) / rx
                dy = (y + 0.0 - cy) / ry
                if dx * dx + dy * dy <= 1.0:
                    self.blend(x, y, c)

    def poly(self, pts, c):
        ys = [p[1] for p in pts]
        for y in range(int(math.floor(min(ys))), int(math.ceil(max(ys))) + 1):
            xs = []
            for i in range(len(pts)):
                x1, y1 = pts[i]
                x2, y2 = pts[(i + 1) % len(pts)]
                if (y1 <= y < y2) or (y2 <= y < y1):
                    t = (y - y1) / (y2 - y1)
                    xs.append(x1 + t * (x2 - x1))
            xs.sort()
            for j in range(0, len(xs) - 1, 2):
                for x in range(int(math.ceil(xs[j])), int(math.floor(xs[j + 1])) + 1):
                    self.put(x, y, c)

    def line(self, x0, y0, x1, y1, c, width=1):
        steps = int(max(abs(x1 - x0), abs(y1 - y0)) * 2) + 1
        r = width / 2.0
        for i in range(steps + 1):
            t = i / steps
            cx = x0 + (x1 - x0) * t
            cy = y0 + (y1 - y0) * t
            if width <= 1:
                self.put(round(cx), round(cy), c)
            else:
                for y in range(int(math.floor(cy - r)), int(math.ceil(cy + r)) + 1):
                    for x in range(int(math.floor(cx - r)), int(math.ceil(cx + r)) + 1):
                        if (x + 0.0 - cx) ** 2 + (y + 0.0 - cy) ** 2 <= r * r:
                            self.put(x, y, c)

    def stroke(self, pts, width, c):
        """Thick polyline with round caps/joins."""
        for i in range(len(pts) - 1):
            self.line(pts[i][0], pts[i][1], pts[i + 1][0], pts[i + 1][1], c, width)

    def mirror_x(self):
        c = Canvas(self.w, self.h)
        for y in range(self.h):
            for x in range(self.w):
                c.put(self.w - 1 - x, y, self.get(x, y))
        return c

    def blit(self, src, ox, oy, flip=False):
        for y in range(src.h):
            for x in range(src.w):
                px = src.get(src.w - 1 - x if flip else x, y)
                if px[3] == 0:
                    continue
                if px[3] == 255:
                    self.put(ox + x, oy + y, px)
                else:
                    self.blend(ox + x, oy + y, px)

    def scaled(self, factor, nearest=True):
        if factor == 1:
            return self.copy()
        c = Canvas(self.w * factor, self.h * factor)
        for y in range(c.h):
            for x in range(c.w):
                c.put(x, y, self.get(x // factor, y // factor))
        return c

    def outline(self, color=OUTLINE):
        """1px silhouette outline around opaque pixels."""
        add = []
        for y in range(self.h):
            for x in range(self.w):
                if self.get(x, y)[3] != 0:
                    continue
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if self.inb(nx, ny) and self.get(nx, ny)[3] >= 200:
                        add.append((x, y))
                        break
        for x, y in add:
            self.put(x, y, color)
        return self

    def png_bytes(self):
        raw = bytearray()
        for y in range(self.h):
            raw.append(0)
            for x in range(self.w):
                raw.extend(self.p[y * self.w + x])

        def chunk(tag, data):
            return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

        return (
            b"\x89PNG\r\n\x1a\n"
            + chunk(b"IHDR", struct.pack(">IIBBBBB", self.w, self.h, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(bytes(raw), 9))
            + chunk(b"IEND", b"")
        )

    def save(self, path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "wb") as f:
            f.write(self.png_bytes())

    def padded(self, pad):
        """Copy surrounded by a transparent margin (prevents blurry-HUD-atlas neighbour bleeding)."""
        c = Canvas(self.w + 2 * pad, self.h + 2 * pad)
        c.blit(self, pad, pad)
        return c


# ---------------------------------------------------------------------------
# Raccoon (3D cubic / Minecraft-mob style, rendered from shaded boxes)
# ---------------------------------------------------------------------------
# The raccoon is no longer drawn as a flat pixel sprite: it is a small 3D model made of
# painted boxes, projected with an orthographic three-quarter camera (slight yaw + pitch)
# and rasterised with a z-buffer, flat face shading and anti-aliased edges. The result is
# exported as 2x resolution sprites (with a blur .mcmeta companion so the HUD can scale
# them smoothly).

FUR = hexc("838b9e")
FUR_LIGHT = hexc("a2aabd")
FUR_HI = hexc("c3c9d8")
FUR_DARK = hexc("697185")
FUR_SHADE = hexc("535b6f")
MASK = hexc("2d3240")
MASK_LIGHT = hexc("424959")
CREAM = hexc("efe8db")
CREAM_HI = hexc("fbf7ef")
CREAM_SHADOW = hexc("d0c5b2")
PAW = hexc("3b4050")
PAW_LIGHT = hexc("525a6e")
PAW_HI = hexc("646c82")
PAW_DARK = hexc("292d39")
PAD = hexc("e78fa7")
PAD_HI = hexc("f9c6d4")
PAD_SHADOW = hexc("c36c86")
EAR_INNER = hexc("e9b6c2")
EAR_INNER_HI = hexc("f9d8de")
RING_DARK = hexc("343948")
RING_DARK_HI = hexc("4a5166")
EYE_WHITE = hexc("f9f7f1")
PUPIL = hexc("14161e")
EYE_SHINE = hexc("ffffff")
EYE_GLINT = hexc("bfe9ff")
MOUTH = (74, 62, 68)
BLUSH = (236, 132, 158)

# sprite frames in local units (same convention as the HUD renderer: origin = can bottom
# centre, X right, Y up). Sprites are rendered at SPRITE_PPU pixels per unit.
SPRITE_PPU = 2
HEAD_FRAME = (-28.0, 28.0, 85.0, 137.0)        # 56 x 52  (centre Y = 111)
BODY_FRAME = (-48.0, 48.0, 34.0, 154.0)        # 96 x 120 (centre Y = 94)
PEEK_PAWS_FRAME = (-32.0, 32.0, 54.0, 72.0)    # 64 x 18  (centre Y = 63)
TAIL_FRAME = (5.0, 45.0, 13.0, 77.0)           # 40 x 64  (centre (25, 45))

CAM_YAW = math.radians(-15.0)     # shows the right side faces
CAM_PITCH = math.radians(11.0)    # shows the top faces

_CY, _SY = math.cos(CAM_YAW), math.sin(CAM_YAW)
_CP, _SP = math.cos(CAM_PITCH), math.sin(CAM_PITCH)


def _cam(p):
    """World vector -> camera space (orthographic: x right, y up, z towards the viewer)."""
    x, y, z = p
    x1 = x * _CY + z * _SY
    z1 = -x * _SY + z * _CY
    return (x1, y * _CP - z1 * _SP, y * _SP + z1 * _CP)


def _mat_mul(a, b):
    return tuple(tuple(sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)) for i in range(3))


def _rot_xyz(rx, ry, rz):
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    mx = ((1, 0, 0), (0, cx, -sx), (0, sx, cx))
    my = ((cy, 0, sy), (0, 1, 0), (-sy, 0, cy))
    mz = ((cz, -sz, 0), (sz, cz, 0), (0, 0, 1))
    return _mat_mul(mz, _mat_mul(my, mx))


def _mv(m, v):
    return (m[0][0] * v[0] + m[0][1] * v[1] + m[0][2] * v[2],
            m[1][0] * v[0] + m[1][1] * v[1] + m[1][2] * v[2],
            m[2][0] * v[0] + m[2][1] * v[1] + m[2][2] * v[2])


# ---- face layout of a local box (before rotation). Every face: normal, origin, U, V, shade.

def _box_layout(sx, sy, sz):
    hx, hy, hz = sx / 2.0, sy / 2.0, sz / 2.0
    return {
        "front": ((0, 0, 1), (-hx, -hy, hz), (2 * hx, 0, 0), (0, 2 * hy, 0), 1.00),
        "back": ((0, 0, -1), (hx, -hy, -hz), (-2 * hx, 0, 0), (0, 2 * hy, 0), 0.80),
        "right": ((1, 0, 0), (hx, -hy, hz), (0, 0, -2 * hz), (0, 2 * hy, 0), 0.84),
        "left": ((-1, 0, 0), (-hx, -hy, -hz), (0, 0, 2 * hz), (0, 2 * hy, 0), 0.76),
        "top": ((0, 1, 0), (-hx, hy, hz), (2 * hx, 0, 0), (0, 0, -2 * hz), 1.10),
        "bottom": ((0, -1, 0), (-hx, -hy, -hz), (2 * hx, 0, 0), (0, 0, 2 * hz), 0.62),
    }


class Box:
    """A (possibly rotated) cuboid with painted textures per face."""

    def __init__(self, center, size, textures, rot=(0.0, 0.0, 0.0), shade=None):
        self.center = center
        self.size = size
        self.textures = textures              # dict face -> grid[row][col] of (r, g, b)
        self.rot = _rot_xyz(*rot)
        layout = _box_layout(*size)
        self.faces = []
        for name, tex in textures.items():
            normal, origin, u, v, s = layout[name]
            self.faces.append((normal, origin, u, v, (shade or {}).get(name, s), tex))


# ---- texture painting helpers (grid = rows top -> bottom of RGB tuples)

def _cl(v):
    return int(clamp(round(v), 0, 255))


def _mix(a, b, k):
    if k <= 0.0:
        return (a[0], a[1], a[2])
    if k >= 1.0:
        return (b[0], b[1], b[2])
    return (_cl(a[0] + (b[0] - a[0]) * k), _cl(a[1] + (b[1] - a[1]) * k), _cl(a[2] + (b[2] - a[2]) * k))


def _shift(c, d):
    return (_cl(c[0] + d), _cl(c[1] + d), _cl(c[2] + d))


def mk_tex(w, h, base, seed=0, top=14.0, left=5.0, noise=3.5, base_fn=None):
    """Soft painted fur/skin: gentle top light, slight left light, a whisper of noise."""
    rnd = random.Random(seed)
    rows = []
    for y in range(h):
        fy = 1.0 - y / max(1, h - 1)
        row = []
        for x in range(w):
            fx = 1.0 - x / max(1, w - 1)
            d = top * (fy - 0.5) + left * (fx - 0.5) + rnd.uniform(-noise, noise)
            row.append(_shift(base, d))
        rows.append(row)
    return rows


def t_put(t, x, y, col):
    if 0 <= y < len(t) and 0 <= x < len(t[0]):
        t[y][x] = (col[0], col[1], col[2])


def t_mix(t, x, y, col, k):
    if 0 <= y < len(t) and 0 <= x < len(t[0]):
        t[y][x] = _mix(t[y][x], col, k)


def t_rect(t, x0, y0, x1, y1, col, k=1.0):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            if k >= 1.0:
                t_put(t, x, y, col)
            else:
                t_mix(t, x, y, col, k)


def t_outline(t, pixels, col):
    """Blend a colour on the fur pixels touching a painted shape (soft fur fringe)."""
    h, w = len(t), len(t[0])
    for (x, y) in pixels:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = x + dx, y + dy
            if 0 <= nx < w and 0 <= ny < h and (nx, ny) not in pixels:
                t[ny][nx] = _mix(t[ny][nx], col, 0.45)


def _paint_blush(t, cx, cy, rx, ry, strength=0.42):
    for y in range(int(cy - ry) - 1, int(cy + ry) + 2):
        for x in range(int(cx - rx) - 1, int(cx + rx) + 2):
            if not (0 <= y < len(t) and 0 <= x < len(t[0])):
                continue
            d = ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2
            if d < 1.0:
                px = t[y][x]
                lum = px[0] + px[1] + px[2]
                if lum > 300 and lum < 560:        # fur only, never the dark mask or cream
                    t_mix(t, x, y, BLUSH, strength * (1.0 - 0.6 * d))


def _fuzzy_patch(t, pixels, col, fringe=0.45, top_hi=None, bottom_shadow=None, right_shadow=None):
    """Paints an irregular soft patch (belly, muzzle) with a blended fur fringe."""
    max_x = max(p[0] for p in pixels)
    max_y = max(p[1] for p in pixels)
    for (x, y) in pixels:
        c = col
        if right_shadow is not None and x >= max_x - 1:
            c = _mix(col, right_shadow, 0.55)
        if bottom_shadow is not None and y >= max_y - 1:
            c = _mix(col, bottom_shadow, 0.55)
        if top_hi is not None and y <= min(p[1] for p in pixels) + 2 and x % 7 < 4:
            c = _mix(c, top_hi, 0.55)
        t_put(t, x, y, c)
    t_outline(t, pixels, col)


# ---- face textures

def _head_front():
    W, H = 46, 40
    t = mk_tex(W, H, FUR, seed=3, top=16, left=6, noise=3.0)

    # fluffy lighter cheeks on both sides
    for y in range(21, 37):
        for x in list(range(0, 8)) + list(range(38, 46)):
            t_mix(t, x, y, FUR_LIGHT, 0.55 if y < 34 else 0.3)

    # forehead blaze (dark stripe from the top into the mask)
    for y in range(0, 8):
        half = 2 if y < 5 else 3
        for x in range(23 - half, 23 + half):
            t[y][x] = _mix(t[y][x], MASK, 0.95)

    # cream eyebrow spots
    for x0 in (7, 33):
        for y in range(2, 5):
            for x in range(x0, x0 + 6):
                t_mix(t, x, y, CREAM, 0.88)
        t_mix(t, x0 + 2, 2, CREAM_HI, 0.7)
        t_mix(t, x0 + 3, 2, CREAM_HI, 0.7)

    # bandit mask wrapping across the whole face
    mask_rows = {7: (6, 39), 8: (3, 42), 9: (1, 44), 10: (0, 45), 11: (0, 45), 12: (0, 45),
                 13: (0, 45), 14: (0, 45), 15: (0, 45), 16: (0, 45), 17: (0, 45), 18: (0, 45),
                 19: (2, 43), 20: (5, 40)}
    mask_pixels = set()
    for y, (x0, x1) in mask_rows.items():
        for x in range(x0, x1 + 1):
            mask_pixels.add((x, y))
    # cheek points of the mask
    for y in range(20, 24):
        for x in range(4, 9 - (y - 20)):
            mask_pixels.add((x, y))
            mask_pixels.add((41 - x, y))
    for (x, y) in mask_pixels:
        if 0 <= x < W and 0 <= y < H:
            t[y][x] = MASK
    # soft sheen on the upper edge of the mask
    for x in range(4, 42):
        t_mix(t, x, 9, MASK_LIGHT, 0.55)
    for x in range(8, 38):
        t_mix(t, x, 8, MASK_LIGHT, 0.45)

    # eyes: big bright squares with chunky pupils and sparkly catch lights
    for ex, px in ((8, 11), (30, 31)):
        for y in range(9, 17):
            for x in range(ex, ex + 8):
                t[y][x] = EYE_WHITE
        for (cx, cy) in ((ex, 9), (ex + 7, 9), (ex, 16), (ex + 7, 16)):
            t[cy][cx] = MASK                                   # rounded eye corners
        for y in range(10, 12):
            for x in range(ex + 1, ex + 7):
                t[y][x] = EYE_SHINE
        for y in range(10, 16):
            for x in range(px, px + 4):
                t[y][x] = PUPIL
        for (dx, dy) in ((0, 0), (1, 0), (0, 1), (1, 1)):
            t[10 + dy][px + dx] = EYE_SHINE
        t[14][px + 3] = EYE_GLINT
        # soft shade under the upper eyelid
        for x in range(ex + 1, ex + 7):
            t_mix(t, x, 9, FUR_SHADE, 0.18)

    # eyebrow dots floating in the fur just above the mask
    t_mix(t, 22, 6, MASK, 0.0)

    # cream muzzle (soft rounded block)
    muzzle_rows = {19: (18, 27), 20: (18, 27), 21: (16, 29), 22: (16, 29), 23: (15, 30),
                   24: (15, 30), 25: (15, 30), 26: (15, 30), 27: (15, 30), 28: (15, 30),
                   29: (15, 30), 30: (15, 30), 31: (15, 30), 32: (16, 29), 33: (16, 29),
                   34: (17, 28), 35: (18, 27), 36: (20, 25)}
    muzzle = set()
    for y, (x0, x1) in muzzle_rows.items():
        for x in range(x0, x1 + 1):
            muzzle.add((x, y))
    for (x, y) in muzzle:
        c = CREAM
        if x >= 27:
            c = _mix(c, CREAM_SHADOW, (x - 26) * 0.22)
        if y >= 32:
            c = _mix(c, CREAM_SHADOW, (y - 31) * 0.13)
        if y <= 23 and x <= 23:
            c = _mix(c, CREAM_HI, 0.6)
        t[y][x] = c
    t_outline(t, muzzle, CREAM)

    # nose: rounded black button with a shiny top edge
    nose = [(21, 21), (22, 21), (23, 21), (24, 21), (20, 22), (21, 22), (22, 22), (23, 22), (24, 22), (25, 22),
            (20, 23), (21, 23), (22, 23), (23, 23), (24, 23), (25, 23), (21, 24), (22, 24), (23, 24), (24, 24)]
    for (x, y) in nose:
        t[y][x] = (24, 26, 35)
    t_put(t, 21, 22, (150, 156, 176))
    t_put(t, 22, 22, (86, 92, 112))
    t_put(t, 21, 21, (70, 76, 94))

    # mouth: tiny blocky "w" smile under the nose
    for (x, y) in ((22, 25), (23, 25), (22, 26), (23, 26), (22, 27), (23, 27), (22, 28), (23, 28),
                   (20, 28), (21, 29), (22, 28), (23, 28), (24, 29), (25, 28)):
        t_put(t, x, y, MOUTH)
    # whisker dots
    for (x, y) in ((17, 27), (17, 30), (28, 27), (28, 30)):
        t_mix(t, x, y, (170, 158, 144), 0.85)

    # rosy blush on both cheeks
    _paint_blush(t, 5.0, 28.0, 5.0, 3.0)
    _paint_blush(t, 40.5, 28.0, 5.0, 3.0)

    # chin shade
    for x in range(18, 28):
        t_mix(t, x, 37, FUR_SHADE, 0.25)
    for x in range(19, 27):
        t_mix(t, x, 38, FUR_SHADE, 0.35)
    for x in range(20, 26):
        t_mix(t, x, 39, FUR_SHADE, 0.45)
    return t


def _head_side(seed):
    """Side face of the head (depth 34 x height 40); col 0 = front edge."""
    W, H = 34, 40
    t = mk_tex(W, H, FUR, seed=seed, top=14, left=5, noise=3.0)
    band = {8: (0, 27), 9: (0, 31), 10: (0, 33), 11: (0, 33), 12: (0, 33), 13: (0, 33), 14: (0, 33),
            15: (0, 33), 16: (0, 33), 17: (0, 33), 18: (0, 33), 19: (0, 32), 20: (0, 28)}
    for y, (x0, x1) in band.items():
        for x in range(x0, x1 + 1):
            t[y][x] = MASK
    for x in range(0, 30):
        t_mix(t, x, 10, MASK_LIGHT, 0.5)
    # lighter cheek fur under the mask, near the face
    for y in range(21, 36):
        for x in range(0, 13):
            k = (1.0 - x / 13.0) * 0.5
            t_mix(t, x, y, FUR_LIGHT, k)
    # darker fur at the back of the head
    for y in range(0, H):
        for x in range(24, W):
            t_mix(t, x, y, FUR_SHADE, (x - 23) * 0.03)
    return t


def _head_top():
    """Top face of the head (width 46 x depth 34); row 0 = back edge, last row = front edge."""
    W, D = 46, 34
    t = mk_tex(W, D, FUR_LIGHT, seed=7, top=-8, left=4, noise=3.0)
    for y in range(D):
        half = 2 if y < D - 6 else 3
        for x in range(23 - half, 23 + half):
            t[y][x] = _mix(t[y][x], MASK, 0.92)
    # darker rim at the back
    for x in range(W):
        for y in range(0, 4):
            t_mix(t, x, y, FUR_SHADE, 0.25 * (1.0 - y / 4.0))
    return t


def _head_back():
    t = mk_tex(46, 40, FUR_DARK, seed=9, top=12, left=4, noise=3.0)
    for y in range(12, 24):
        for x in range(46):
            t_mix(t, x, y, MASK, 0.35)
    return t


def _ear_front():
    W, H = 12, 11
    t = mk_tex(W, H, FUR, seed=11, top=12, left=4, noise=2.5)
    inner = {(4, 2), (5, 2), (6, 2), (7, 2)}
    for y in range(3, 8):
        for x in range(3, 9):
            inner.add((x, y))
    inner |= {(4, 8), (5, 8), (6, 8), (7, 8)}
    for (x, y) in inner:
        c = EAR_INNER
        if y >= 6:
            c = _mix(c, EAR_INNER_HI, 0.0)
            c = _mix(c, FUR_DARK, 0.22 * (y - 5))
        if y <= 4 and x <= 6:
            c = _mix(c, EAR_INNER_HI, 0.75)
        t[y][x] = c
    return t


def _ear_side(seed, w=9, h=11):
    t = mk_tex(w, h, FUR, seed=seed, top=10, left=4, noise=2.5)
    for y in range(2, 9):
        for x in range(1, 4):
            t_mix(t, x, y, EAR_INNER, 0.35)
    return t


def _ear_top():
    return mk_tex(12, 9, FUR_LIGHT, seed=13, top=8, left=3, noise=2.5)


def _ear_faces(seed):
    return {
        "front": _ear_front(), "back": mk_tex(12, 11, FUR_DARK, seed=seed + 1, top=8, noise=2.5),
        "right": _ear_side(seed + 2), "left": _ear_side(seed + 3),
        "top": _ear_top(), "bottom": mk_tex(12, 9, FUR_DARK, seed=seed + 4, noise=2.5),
    }


def _torso_front():
    W, H = 44, 70
    t = mk_tex(W, H, FUR, seed=21, top=16, left=7, noise=3.2)
    chest = set()
    rows = {24: (17, 26), 25: (17, 26), 26: (14, 29), 27: (14, 29)}
    for y in range(28, 64):
        rows[y] = (12, 31)
    rows[64] = (14, 29)
    rows[65] = (14, 29)
    rows[66] = (16, 27)
    rows[67] = (17, 26)
    rows[68] = (18, 25)
    rows[69] = (18, 25)
    for y, (x0, x1) in rows.items():
        for x in range(x0, x1 + 1):
            chest.add((x, y))
    for (x, y) in chest:
        c = CREAM
        if x >= 28:
            c = _mix(c, CREAM_SHADOW, (x - 27) * 0.2)
        if y >= 62:
            c = _mix(c, CREAM_SHADOW, (y - 61) * 0.12)
        if y <= 31 and x <= 20:
            c = _mix(c, CREAM_HI, 0.55)
        # soft fur streaks on the chest
        if (y % 6 == 3) and (x % 5 in (0, 1)):
            c = _mix(c, CREAM_SHADOW, 0.35)
        t[y][x] = c
    t_outline(t, chest, CREAM)
    return t


def _torso_side(seed):
    W, H = 26, 70
    t = mk_tex(W, H, FUR, seed=seed, top=14, left=4, noise=3.2)
    # cream chest wrapping slightly around the front edge (col 0 = front)
    for y in range(30, 64):
        for x in range(0, 4):
            t_mix(t, x, y, CREAM, (1.0 - x / 4.0) * 0.5)
    # shaded under the arm / near the back
    for y in range(0, H):
        for x in range(18, W):
            t_mix(t, x, y, FUR_SHADE, (x - 17) * 0.035)
    return t


def _torso_top():
    return mk_tex(44, 26, FUR_LIGHT, seed=27, top=-6, left=4, noise=3.0)


def _torso_back():
    return mk_tex(44, 70, FUR_DARK, seed=29, top=12, left=4, noise=3.2)


def _arm_faces(seed):
    """Short cube arm: front/back 12 x 24, sides 12 x 24, caps 12 x 12. Local +y points to the wrist."""
    W, L = 12, 24
    front = mk_tex(W, L, FUR, seed=seed, top=12, left=5, noise=3.0)
    for y in range(L):
        fy = 1.0 - y / (L - 1)             # 1 at top = wrist end
        for x in range(W):
            if fy > 0.78:                  # darker fur cuff right under the mitten
                front[y][x] = _mix(front[y][x], FUR_SHADE, (fy - 0.78) * 2.2)
            if fy < 0.2:                   # lighter shoulder fluff
                front[y][x] = _mix(front[y][x], FUR_LIGHT, 0.35)
    side_r = mk_tex(W, L, FUR, seed=seed + 1, top=12, left=3, noise=3.0)
    side_l = mk_tex(W, L, FUR, seed=seed + 2, top=12, left=3, noise=3.0)
    for y in range(L):
        fy = 1.0 - y / (L - 1)
        for x in range(W):
            if fy > 0.78:
                side_r[y][x] = _mix(side_r[y][x], FUR_SHADE, (fy - 0.78) * 2.2)
                side_l[y][x] = _mix(side_l[y][x], FUR_SHADE, (fy - 0.78) * 2.2)
    return {
        "front": front, "back": mk_tex(W, L, FUR_DARK, seed=seed + 3, top=10, noise=3.0),
        "right": side_r, "left": side_l,
        "top": mk_tex(W, W, FUR_SHADE, seed=seed + 4, noise=3.0),
        "bottom": mk_tex(W, W, FUR_LIGHT, seed=seed + 5, noise=3.0),
    }


def _mitten_front(seed=41):
    W = H = 15
    t = mk_tex(W, H, PAW, seed=seed, top=14, left=6, noise=2.5)
    # three toe beans
    beans = ((2, 2, 4, 5), (6, 1, 8, 4), (10, 2, 12, 5))
    for bi, (x0, y0, x1, y1) in enumerate(beans):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                corner = (x in (x0, x1)) and (y in (y0, y1))
                if corner:
                    continue
                c = PAD
                if y >= y1:
                    c = _mix(c, PAD_SHADOW, 0.55)
                if x >= x1 - 1 and y >= y0 + 1:
                    c = _mix(c, PAD_SHADOW, 0.3)
                if y <= y0 + 1 and x <= x0 + 1:
                    c = _mix(c, PAD_HI, 0.75)
                t[y][x] = c
    # palm pad
    for y in range(7, 12):
        for x in range(4, 11):
            if (y in (7, 11)) and (x in (4, 10)):
                continue
            c = PAD
            if y >= 10:
                c = _mix(c, PAD_SHADOW, 0.5)
            if x >= 9:
                c = _mix(c, PAD_SHADOW, 0.3)
            if y <= 8 and x <= 6:
                c = _mix(c, PAD_HI, 0.7)
            t[y][x] = c
    # little highlights on the dark fur above the pads
    for (x, y) in ((2, 1), (6, 1), (10, 1)):
        t_mix(t, x, y, PAW_HI, 0.55)
    return t


def _mitten_faces(seed=41):
    return {
        "front": _mitten_front(seed),
        "back": mk_tex(15, 15, PAW_DARK, seed=seed + 1, top=10, noise=2.5),
        "right": mk_tex(15, 15, PAW, seed=seed + 2, top=12, left=4, noise=2.5),
        "left": mk_tex(15, 15, PAW, seed=seed + 3, top=12, left=4, noise=2.5),
        "top": mk_tex(15, 15, PAW_LIGHT, seed=seed + 4, top=10, noise=2.5),
        "bottom": mk_tex(15, 15, PAW_DARK, seed=seed + 5, noise=2.5),
    }


def _peek_paw_front():
    W, H = 15, 11
    t = mk_tex(W, H, PAW, seed=51, top=14, left=6, noise=2.5)
    beans = ((2, 1, 4, 3), (6, 1, 8, 3), (10, 1, 12, 3))
    for (x0, y0, x1, y1) in beans:
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                if (x in (x0, x1)) and (y == y0):
                    continue
                c = PAD
                if y >= y1:
                    c = _mix(c, PAD_SHADOW, 0.45)
                if y == y0 + 1 and x == x0 + 1:
                    c = _mix(c, PAD_HI, 0.75)
                t[y][x] = c
    for y in range(5, 9):
        for x in range(4, 11):
            if y == 5 and x in (4, 10):
                continue
            c = PAD
            if y >= 8:
                c = _mix(c, PAD_SHADOW, 0.45)
            if y <= 6 and x <= 6:
                c = _mix(c, PAD_HI, 0.65)
            t[y][x] = c
    # grooves between the toes
    for gx in (5, 9):
        for y in range(0, 4):
            t_mix(t, gx, y, PAW_DARK, 0.55)
    return t


def _peek_paw_faces(seed=51):
    return {
        "front": _peek_paw_front(),
        "back": mk_tex(15, 11, PAW_DARK, seed=seed + 1, top=8, noise=2.5),
        "right": mk_tex(13, 11, PAW, seed=seed + 2, top=12, left=4, noise=2.5),
        "left": mk_tex(13, 11, PAW, seed=seed + 3, top=12, left=4, noise=2.5),
        "top": mk_tex(15, 13, PAW_LIGHT, seed=seed + 4, top=8, noise=2.5),
        "bottom": mk_tex(15, 13, PAW_DARK, seed=seed + 5, noise=2.5),
    }


def _tail_segment_faces(seed, fur):
    base = FUR if fur else RING_DARK
    hi = FUR_LIGHT if fur else RING_DARK_HI
    t = mk_tex(15, 12, base, seed=seed, top=10, left=5, noise=2.6)
    top = mk_tex(15, 15, hi, seed=seed + 1, top=-4, left=4, noise=2.4)
    bottom = mk_tex(15, 15, base, seed=seed + 2, top=6, noise=2.4)
    side_r = mk_tex(15, 12, base, seed=seed + 3, top=10, left=3, noise=2.6)
    if fur:
        for y in range(12):
            for x in range(15):
                if y >= 9:
                    t[y][x] = _mix(t[y][x], FUR_SHADE, 0.3)
    return {
        "front": t, "back": mk_tex(15, 12, base, seed=seed + 4, top=6, noise=2.6),
        "right": side_r, "left": mk_tex(15, 12, base, seed=seed + 5, top=8, noise=2.6),
        "top": top, "bottom": bottom,
    }


# ---- software rasteriser (orthographic, z-buffered, 2x2 supersampled)

def _rasterize(boxes, frame, out_ppu=SPRITE_PPU, ssaa=2):
    x0, x1, yb, yt = frame
    ppu = out_ppu * ssaa
    w = int(round((x1 - x0) * ppu))
    h = int(round((yt - yb) * ppu))
    buf_r = [0.0] * (w * h)
    buf_g = [0.0] * (w * h)
    buf_b = [0.0] * (w * h)
    buf_a = [0.0] * (w * h)
    zbuf = [-1e9] * (w * h)

    for box in boxes:
        R = box.rot
        C = box.center
        for (normal, origin, u, v, shade, tex) in box.faces:
            nw = _mv(R, normal)
            if _cam(nw)[2] <= 1e-4:
                continue                                    # back face
            ow = _mv(R, origin)
            ow = (ow[0] + C[0], ow[1] + C[1], ow[2] + C[2])
            uw = _mv(R, u)
            vw = _mv(R, v)
            oc = _cam(ow)
            uc = _cam(uw)
            vc = _cam(vw)
            ox = (oc[0] - x0) * ppu
            oy = (yt - oc[1]) * ppu
            ux, uy = uc[0] * ppu, -uc[1] * ppu
            vx, vy = vc[0] * ppu, -vc[1] * ppu
            dz0, du, dv = oc[2], uc[2], vc[2]
            det = ux * vy - vx * uy
            if abs(det) < 1e-9:
                continue
            px0 = max(0, int(math.floor(min(ox, ox + ux, ox + vx, ox + ux + vx))))
            px1 = min(w - 1, int(math.ceil(max(ox, ox + ux, ox + vx, ox + ux + vx))))
            py0 = max(0, int(math.floor(min(oy, oy + uy, oy + vy, oy + uy + vy))))
            py1 = min(h - 1, int(math.ceil(max(oy, oy + uy, oy + vy, oy + uy + vy))))
            th = len(tex)
            tw = len(tex[0])
            inv = 1.0 / det
            # pre-darken the texture row colours by the face shade
            shaded = [[(_cl(c[0] * shade), _cl(c[1] * shade), _cl(c[2] * shade)) for c in row] for row in tex]
            for py in range(py0, py1 + 1):
                ry = py + 0.5 - oy
                base_idx = py * w
                for px in range(px0, px1 + 1):
                    rx = px + 0.5 - ox
                    s = (rx * vy - vx * ry) * inv
                    if s < 0.0 or s >= 1.0:
                        continue
                    t = (ux * ry - rx * uy) * inv
                    if t < 0.0 or t >= 1.0:
                        continue
                    depth = dz0 + s * du + t * dv
                    idx = base_idx + px
                    if depth <= zbuf[idx]:
                        continue
                    ti = int(s * tw)
                    if ti >= tw:
                        ti = tw - 1
                    tj = th - 1 - int(t * th)
                    if tj < 0:
                        tj = 0
                    col = shaded[tj][ti]
                    zbuf[idx] = depth
                    buf_r[idx] = col[0]
                    buf_g[idx] = col[1]
                    buf_b[idx] = col[2]
                    buf_a[idx] = 1.0

    # box-filter downsample by ssaa -> RGBA Canvas at out_ppu pixels per unit
    ow = w // ssaa
    oh = h // ssaa
    out = Canvas(ow, oh)
    inv_n = 1.0 / (ssaa * ssaa)
    for oy in range(oh):
        for ox in range(ow):
            sr = sg = sb = sa = 0.0
            for dy in range(ssaa):
                row = (oy * ssaa + dy) * w
                for dx in range(ssaa):
                    i = row + ox * ssaa + dx
                    a = buf_a[i]
                    if a > 0.0:
                        sr += buf_r[i] * a
                        sg += buf_g[i] * a
                        sb += buf_b[i] * a
                        sa += a
            if sa <= 0.0:
                continue
            alpha = sa * inv_n
            out.put(ox, oy, (_cl(sr / sa), _cl(sg / sa), _cl(sb / sa), _cl(alpha * 255.0)))
    return out


def _render_part(boxes, frame, outline=True):
    img = _rasterize(boxes, frame)
    if outline:
        img.outline((22, 24, 34, 255))
    return img


# ---- the model (world units: X right, Y up from the can bottom, Z towards the viewer)

def _head_boxes():
    boxes = []
    w, h, d = 46.0, 40.0, 34.0
    cy = 105.0                                            # head spans Y 85..125
    boxes.append(Box((0.0, cy, 0.0), (w, h, d), {
        "front": _head_front(), "top": _head_top(), "right": _head_side(31), "left": _head_side(33),
        "back": _head_back(), "bottom": mk_tex(46, 34, FUR_DARK, seed=35, noise=3.0),
    }))
    for side in (-1.0, 1.0):
        boxes.append(Box((16.0 * side, 128.5, -3.0), (12.0, 11.0, 9.0), _ear_faces(37 if side < 0 else 43)))
    return boxes


def _torso_boxes():
    boxes = []
    boxes.append(Box((0.0, 92.0, 0.0), (44.0, 70.0, 26.0), {
        "front": _torso_front(), "right": _torso_side(61), "left": _torso_side(63),
        "top": _torso_top(), "back": _torso_back(), "bottom": mk_tex(44, 26, FUR_DARK, seed=65, noise=3.0),
    }))
    # short cube arms raised in a cheer (screen-left arm tilts left, screen-right arm tilts right)
    for side in (-1.0, 1.0):
        shoulder = (20.0 * side, 103.0, 2.0)
        ang = math.radians(40.0)
        dx = side * math.sin(ang)
        dy = math.cos(ang)
        length = 24.0
        cx = shoulder[0] + dx * length / 2.0
        cy = shoulder[1] + dy * length / 2.0
        rot_z = -side * ang
        boxes.append(Box((cx, cy, 2.0), (12.0, length, 12.0), _arm_faces(71 if side < 0 else 81), rot=(0.0, 0.0, rot_z)))
    return boxes


def _mitten_boxes():
    boxes = []
    for side in (-1.0, 1.0):
        shoulder = (20.0 * side, 103.0, 2.0)
        ang = math.radians(40.0)
        dx = side * math.sin(ang)
        dy = math.cos(ang)
        wrist = (shoulder[0] + dx * 24.0 + dx * 2.5, shoulder[1] + dy * 24.0 + dy * 2.5, 3.0)
        boxes.append(Box(wrist, (15.0, 15.0, 15.0), _mitten_faces(91 if side < 0 else 97),
                         rot=(0.0, 0.0, -side * ang)))
    return boxes


def _peek_paw_boxes():
    boxes = []
    for side in (-1.0, 1.0):
        boxes.append(Box((17.0 * side, 62.5, 1.5), (15.0, 11.0, 13.0), _peek_paw_faces(111 if side < 0 else 117),
                         rot=(0.0, 0.0, side * 0.07)))
    return boxes


def _tail_boxes():
    boxes = []
    # centre line stations of the curved tail (root behind the can, tip up to the right)
    p = (19.0, 15.0)
    angles = [0.08, 0.20, 0.33, 0.46, 0.58, 0.68]
    lengths = [9.0, 9.0, 9.0, 8.5, 8.0, 7.0]
    widths = [15.0, 15.5, 15.5, 15.0, 14.0, 12.5]
    for i, (a, seg, w) in enumerate(zip(angles, lengths, widths)):
        dx, dy = math.sin(a), math.cos(a)
        nx, ny = p[0] + dx * seg / 2.0, p[1] + dy * seg / 2.0
        fur = (i % 2 == 0)
        boxes.append(Box((nx, ny, 0.0), (w, seg + 2.2, w * 0.92), _tail_segment_faces(131 + i * 7, fur),
                         rot=(0.0, 0.0, -a)))
        p = (p[0] + dx * seg, p[1] + dy * seg)
    # dark tip cube
    a = angles[-1]
    dx, dy = math.sin(a), math.cos(a)
    boxes.append(Box((p[0] + dx * 2.5, p[1] + dy * 2.5, 0.0), (10.5, 7.5, 10.0),
                     _tail_segment_faces(191, False), rot=(0.0, 0.0, -a)))
    return boxes


def make_head():
    """3D cubic raccoon head sprite (56x52 units -> 112x104 px)."""
    return _render_part(_head_boxes(), HEAD_FRAME)


def make_body():
    """3D cubic torso with two short raised cube arms (96x120 units -> 192x240 px)."""
    return _render_part(_torso_boxes(), BODY_FRAME)


def make_paws():
    """3D cubic mitten paws overlay aligned with the body frame (96x120 units -> 192x240 px)."""
    return _render_part(_mitten_boxes(), BODY_FRAME)


def make_peek_paws():
    """3D cubic paws gripping the trash can rim (64x18 units -> 128x36 px)."""
    return _render_part(_peek_paw_boxes(), PEEK_PAWS_FRAME)


def make_tail():
    """3D thick ringed tail curving up to the right (40x64 units -> 80x128 px)."""
    return _render_part(_tail_boxes(), TAIL_FRAME)


# ---------------------------------------------------------------------------
# Trash can + lid
# ---------------------------------------------------------------------------


def metal_color(u: float, y: int):
    # horizontal galvanized metal gradient
    if u < 0.10:
        base = hexc("3f4e61")
    elif u < 0.22:
        base = hexc("586a80")
    elif u < 0.40:
        base = hexc("8ea2b9")
    elif u < 0.47:
        base = hexc("b4c6da")
    elif u < 0.62:
        base = hexc("8195ad")
    elif u < 0.82:
        base = hexc("5c6e84")
    else:
        base = hexc("3c4a5c")
    # subtle vertical banding
    base = shade(base, int(4 * math.sin(y * 0.35)))
    return base


def make_trash_can():
    # 56x64 authored body, centred in a 64-pixel-wide canvas so the side handles (and their
    # outline) are not cut off at the sprite border; drawn 64x64 at the same local position.
    width, off = 64, 4
    c = Canvas(56, 64)
    pad = Canvas(width, 64)
    top_y, bot_y = 9, 62
    # body trapezoid with per-pixel metallic shading and ribs
    for y in range(top_y, bot_y + 1):
        t = (y - top_y) / (bot_y - top_y)
        left = 4 + 5 * t
        right = 52 - 5 * t
        for x in range(int(round(left)), int(round(right)) + 1):
            u = (x - left) / (right - left)
            col = metal_color(u, y)
            # vertical ribs (embossed ridges)
            for ru in (0.12, 0.29, 0.45, 0.61, 0.77, 0.90):
                d = (u - ru) * (right - left)
                if abs(d) <= 0.9:
                    col = shade(col, 34)
                elif -2.4 <= d < -0.9:
                    col = shade(col, -26)
                elif 0.9 < d <= 2.2:
                    col = shade(col, -18)
            # horizontal rolled bands
            if 13 <= y <= 16 or 54 <= y <= 57:
                col = shade(col, 26 if y in (13, 54) else -14 if y in (16, 57) else 8)
                if y in (12, 53):
                    col = shade(col, -30)
                if y in (17, 58):
                    col = shade(col, -34)
            c.put(x, y, col)
    # darken the very bottom with a rim
    for y in range(59, 63):
        for x in range(9, 47):
            if c.get(x, y)[3] != 0:
                t = (y - 59) / 3.0
                c.put(x, y, shade(c.get(x, y), int(-30 * t)))
    # dents and scratches
    for x, y in ((37, 35), (38, 34), (39, 34), (40, 35), (38, 36), (35, 36), (36, 37)):
        if c.get(x, y)[3] != 0:
            c.put(x, y, shade(c.get(x, y), -24))
    for x, y in ((19, 26), (20, 27), (21, 27), (22, 28), (44, 30), (45, 31), (24, 49), (25, 50)):
        if c.get(x, y)[3] != 0:
            c.put(x, y, shade(c.get(x, y), 32))
    # rust patches, more towards the bottom
    for x, y in ((42, 50), (43, 50), (43, 51), (44, 51), (11, 52), (12, 52), (12, 53), (38, 44), (39, 45), (10, 48), (46, 43), (45, 42)):
        if c.get(x, y)[3] != 0:
            c.put(x, y, hexc("9a5b36") if (x + y) % 2 else hexc("75422a"))
    # small painted star badge on the front? A little yellow sticker adds character
    for x, y in ((25, 24), (25, 25), (24, 26), (25, 26), (26, 26), (23, 27), (27, 27), (24, 27), (26, 27), (25, 28)):
        c.put(x, y, hexc("e9c95a"))

    # rim bar at the top
    for y in range(0, 9):
        for x in range(2, 54):
            # rounded ends of the rim
            if (x < 5 or x > 50) and (y < 1 or y > 7):
                continue
            u = (x - 2) / 51.0
            col = metal_color(min(0.95, 0.08 + u * 0.86), y)
            if y == 2:
                col = shade(col, 38)
            if y == 0 or y == 8:
                col = OUTLINE
            c.put(x, y, col)

    # side handles: little loops
    for side in (0, 1):
        pts = [(3.5, 26), (0.8, 24), (0.8, 19), (3.5, 17)] if side == 0 else [(52.5, 26), (55.2, 24), (55.2, 19), (52.5, 17)]
        c.stroke(pts, 4.0, OUTLINE)
        c.stroke(pts, 2.2, hexc("8fa3ba"))
        hx = 0 if side == 0 else 54
        c.put(hx, 20, hexc("c8d7e8"))
        c.put(hx + (0 if side == 0 else 1), 21, hexc("c8d7e8"))

    # copy into the wider canvas first, then outline so the handles get a complete silhouette
    pad.blit(c, off, 0)
    pad.outline()
    return pad


def make_trash_lid():
    c = Canvas(64, 24)
    # dome
    for y in range(4, 17):
        for x in range(2, 62):
            dx = (x - 32) / 27.0
            dy = (y - 16.5) / 11.5
            if dx * dx + dy * dy <= 1.0 and y <= 16:
                # vertical gradient light on top
                t = clamp((y - 5) / 12.0, 0, 1)
                col = (
                    round(164 + (83 - 164) * t),
                    round(184 + (105 - 184) * t),
                    round(207 + (131 - 207) * t),
                    255,
                )
                # left highlight
                if 12 <= x <= 26 and 7 <= y <= 12 and ((x - 18) / 13.0) ** 2 + ((y - 10) / 4.0) ** 2 <= 1:
                    col = hexc("c9d9ea")
                # right shadow
                if x > 43:
                    col = shade(col, -22)
                c.put(x, y, col)
    # rim band
    for y in range(14, 20):
        for x in range(1, 63):
            u = (x - 1) / 61.0
            col = metal_color(min(0.96, 0.06 + u * 0.9), y)
            if y == 14:
                col = shade(col, 36)
            if y == 16:
                col = shade(col, 28)
            if y == 19:
                col = shade(col, -30)
            c.put(x, y, col)
    # rivets
    for x in (9, 55):
        c.put(x, 16, hexc("e3edf7"))
        c.put(x, 17, hexc("3d4b5d"))
    # handle loop (outer), then punch the hole
    for y in range(1, 10):
        for x in range(23, 41):
            dx = (x - 32) / 9.0
            dy = (y - 8.5) / 7.0
            outer = dx * dx + dy * dy <= 1.0
            inner = ((x - 32) / 5.0) ** 2 + ((y - 9.5) / 5.5) ** 2 <= 1.0 and y >= 3
            if outer and not inner:
                col = hexc("93a7be") if y <= 4 else hexc("7589a1")
                c.put(x, y, col)
    # metallic shine on top of the handle
    for x, y in ((29, 2), (30, 2), (31, 2), (32, 2), (33, 2), (34, 2)):
        c.put(x, y, hexc("d5e2f0"))
    # a few rivets / scratches on dome
    for x, y in ((18, 14), (45, 12), (50, 14)):
        c.put(x, y, hexc("56687d"))
    for x, y in ((20, 8), (21, 8), (22, 9), (15, 12), (16, 12)):
        c.put(x, y, hexc("d8e5f2"))
    c.outline()
    return c


# ---------------------------------------------------------------------------
# FX textures
# ---------------------------------------------------------------------------


def make_glow(size=128, power=2.0):
    c = Canvas(size, size)
    half = (size - 1) / 2.0
    for y in range(size):
        for x in range(size):
            d = math.hypot((x - half) / half, (y - half) / half)
            if d >= 1:
                continue
            a = (1 - d) ** power
            c.put(x, y, (255, 255, 255, int(clamp(a * 255, 0, 255))))
    return c


def make_rays(size=512, ray_count=18):
    c = Canvas(size, size)
    half = (size - 1) / 2.0
    for y in range(size):
        for x in range(size):
            dx = (x - half) / half
            dy = (y - half) / half
            r = math.hypot(dx, dy)
            if r >= 1.0:
                continue
            ang = math.atan2(dy, dx)
            # long sharp rays + shorter alternating rays
            a1 = max(0.0, math.cos(ang * ray_count)) ** 10
            a2 = max(0.0, math.cos(ang * ray_count + math.pi)) ** 14 * 0.55
            w = 0.995
            ray = (a1 + a2) * max(0.0, 1 - (r / w) ** 1.6)
            # soft halo around the centre
            halo = 0.32 * max(0.0, 1 - r) ** 2.2
            a = clamp(ray * 0.95 + halo, 0, 1)
            # fade just at the outer edge for a clean cut
            a *= clamp((1.0 - r) * 12, 0, 1)
            c.put(x, y, (255, 255, 255, int(a * 255)))
    return c


def make_sparkle(size=32):
    c = Canvas(size, size)
    half = (size - 1) / 2.0
    for y in range(size):
        for x in range(size):
            dx = abs((x - half) / half)
            dy = abs((y - half) / half)
            # astroid (concave 4-point star)
            v = math.sqrt(dx) + math.sqrt(dy)
            star = clamp(1.0 - v / 1.22, 0, 1) ** 1.4
            core = clamp(1.0 - math.hypot(dx, dy) / 0.28, 0, 1)
            a = clamp(max(star, core * 0.95), 0, 1)
            if a > 0.01:
                c.put(x, y, (255, 255, 255, int(a * 255)))
    return c


def make_shadow(w=128, h=24):
    c = Canvas(w, h)
    for y in range(h):
        for x in range(w):
            dx = (x - (w - 1) / 2) / (w / 2.0)
            dy = (y - (h - 1) / 2) / (h / 2.0)
            d = math.sqrt(dx * dx + dy * dy)
            if d < 1:
                a = (1 - d) ** 1.6
                c.put(x, y, (0, 0, 0, int(a * 190)))
    return c


def make_icon(head, peek_paws, rays, sparkle):
    size = 128
    bg = Canvas(size, size)
    # rounded dark background
    for y in range(size):
        for x in range(size):
            r = 18
            qx = clamp(x, r, size - 1 - r)
            qy = clamp(y, r, size - 1 - r)
            if (x - qx) ** 2 + (y - qy) ** 2 <= r * r:
                t = y / (size - 1)
                # deep indigo to plum gradient
                col = (
                    round(28 + (54 - 28) * t),
                    round(21 + (28 - 21) * t),
                    round(54 + (82 - 54) * t),
                    255,
                )
                # subtle vertical stripe texture
                if (x // 8 + y // 8) % 2 == 0:
                    col = shade(col, 4)
                bg.put(x, y, col)

    # gold rays behind the character
    ray_img = rays
    # sample the 512 ray texture down to 128 nearest
    for y in range(size):
        for x in range(size):
            sx = int(x * 4)
            sy = int(y * 4)
            px = ray_img.get(sx, sy)
            if px[3]:
                a = px[3] / 255.0 * 0.42
                bg.blend(x, y, (255, 196, 84, int(a * 255)))

    # raccoon head (3D render, 112x104) peeking out, the can is drawn over its chin
    bg.blit(head, 8, 12)
    # trash can rim and body in front of the raccoon
    rim_y = 96
    for y in range(rim_y, 122):
        for x in range(22, 106):
            if y == rim_y or y == rim_y + 1:
                bg.put(x, y, hexc("bfd0e3"))
            elif y < rim_y + 5:
                bg.put(x, y, hexc("8296ae"))
            else:
                t = (x - 22) / 83.0
                col = shade(hexc("5b6d83"), int(18 * math.cos((t - 0.5) * 3.14)))
                bg.put(x, y, col)
        bg.put(22, y, OUTLINE)
        bg.put(105, y, OUTLINE)
    for x in range(22, 106):
        bg.put(x, rim_y - 1, OUTLINE)
    for x in (33, 94):
        bg.put(x, rim_y + 4, hexc("dbe7f4"))
    # 3D paws gripping the rim in front of the can
    pp = scale_nearest(peek_paws, 96, 27)
    bg.blit(pp, 16, 90)

    # sparkles
    for (sx, sy, s, tint) in ((20, 26, 26, (255, 228, 140)), (106, 30, 20, (255, 255, 255)),
                              (108, 66, 16, (255, 190, 90)), (14, 66, 14, (255, 255, 255))):
        sp = sparkle
        for yy in range(s):
            for xx in range(s):
                px = sp.get(int(xx * sp.w / s), int(yy * sp.h / s))
                if px[3]:
                    bg.blend(sx + xx, sy + yy, (tint[0], tint[1], tint[2], int(px[3] * 0.95)))

    # thin golden border (rounded)
    border = hexc("f2c14e")
    for y in range(size):
        for x in range(size):
            r = 18
            qx = clamp(x, r, size - 1 - r)
            qy = clamp(y, r, size - 1 - r)
            d = (x - qx) ** 2 + (y - qy) ** 2
            if r * r - 5 <= d <= r * r or (x in (0, size - 1) and r <= y <= size - 1 - r) or (y in (0, size - 1) and r <= x <= size - 1 - r):
                if bg.get(x, y)[3] == 0 or r * r - 5 <= d <= r * r:
                    bg.put(x, y, border)
    return bg


def make_preview(sheet_name, c, scale=6, bg=(38, 42, 56, 255)):
    s = c.scaled(scale)
    bgc = Canvas(s.w, s.h)
    for y in range(s.h):
        for x in range(s.w):
            # checkerboard
            bgc.put(x, y, bg if ((x // (scale * 2)) + (y // (scale * 2))) % 2 == 0 else shade(bg, 10))
    bgc.blit(s, 0, 0)
    path = os.path.join(os.environ.get("TEMP", "."), sheet_name)
    bgc.save(path)
    return path


def draw_sprite(dst, src, cx, cy, scale=1.0, rot=0.0, alpha=1.0):
    """Nearest-neighbour rotated + scaled sprite blit, centre (cx, cy) in destination pixels."""
    ca, sa = math.cos(rot), math.sin(rot)
    half = src.w * scale / 2.0
    reach = int(math.ceil(math.hypot(half, half))) + 1
    for dy in range(-reach, reach + 1):
        for dx in range(-reach, reach + 1):
            # inverse transform into sprite space (y down)
            lx = (dx * ca + dy * sa) / scale + src.w / 2.0
            ly = (-dx * sa + dy * ca) / scale + src.h / 2.0
            px = src.get(int(math.floor(lx)), int(math.floor(ly)))
            if px[3] == 0:
                continue
            if alpha < 1.0:
                px = (px[0], px[1], px[2], int(px[3] * alpha))
            dst.blend(int(round(cx)) + dx, int(round(cy)) + dy, px)


def scale_nearest(src, w, h):
    """Nearest-neighbour resample of a Canvas to w x h."""
    out = Canvas(w, h)
    for y in range(h):
        sy = min(src.h - 1, int(y * src.h / h))
        for x in range(w):
            sx = min(src.w - 1, int(x * src.w / w))
            out.put(x, y, src.get(sx, sy))
    return out


def tint_sprite(src, rgb):
    c = src.copy()
    c.p = [(rgb[0], rgb[1], rgb[2], p[3]) for p in c.p]
    return c


ITEM_Y = -192.0      # floating trophy, local units above the can bottom
RAYS_DIAMETER = 224.0
GLOW_DIAMETER = 132.0


def preview_scene(head, body, paws, peek_paws, tail, can, lid, rays, glow, shadow, sparkle, phase="hold"):
    """Rough mock of the in-game HUD at the renderer's local coordinates (can bottom = origin)."""
    W, H = 760, 660
    scene = Canvas(W, H)
    for y in range(H):
        t = y / (H - 1.0)
        col = (round(22 + 20 * t), round(17 + 9 * t), round(40 + 34 * t), 255)
        for x in range(W):
            scene.put(x, y, col)
    S = 1.62
    ox, oy = W / 2.0, H - 66.0

    def P(lx, ly):
        return ox + lx * S, oy + ly * S

    if phase == "hold":
        r = tint_sprite(rays, (178, 92, 255))
        px, py = P(0, ITEM_Y)
        draw_sprite(scene, r, px, py, scale=(RAYS_DIAMETER * S) / rays.w, alpha=0.42)
        g = tint_sprite(glow, (255, 200, 90))
        draw_sprite(scene, g, px, py, scale=(GLOW_DIAMETER * S) / glow.w, alpha=0.80)
    px, py = P(0, 6)
    draw_sprite(scene, shadow, px, py, scale=(124 * S) / shadow.w)
    # 3D raccoon parts are rendered at 2 px per local unit; the flat props (can, lid, fx) at 1.
    R = S / 2.0
    if phase == "hold":
        ang = 0.30
        bx, by = 25, -16
        cx = bx + math.sin(ang) * 29
        cy = by - math.cos(ang) * 29
        px, py = P(cx, cy)
        draw_sprite(scene, tail, px, py, scale=R, rot=ang)
        px, py = P(0, -94)
        draw_sprite(scene, body, px, py, scale=R)
        px, py = P(0, -111)
        draw_sprite(scene, head, px, py, scale=R)
        # floating trophy item, high above the head, surrounded by rays and sparkles
        px, py = P(0, ITEM_Y)
        star = tint_sprite(sparkle, (255, 205, 70))
        draw_sprite(scene, star, px, py, scale=(56 * S) / sparkle.w)
        for sx, sy, ss, col in ((-52, -44, 13, (255, 236, 170)), (46, -58, 10, (255, 255, 255)),
                                (58, 8, 12, (255, 210, 110)), (-44, 22, 9, (255, 255, 255)),
                                (14, -86, 15, (255, 236, 170)), (-24, 64, 9, (255, 214, 120))):
            sp = tint_sprite(sparkle, col)
            px, py = P(sx, sy)
            draw_sprite(scene, sp, px, py, scale=(ss * S) / sparkle.w)
        px, py = P(0, -94)
        draw_sprite(scene, paws, px, py, scale=R)
    elif phase == "peek":
        px, py = P(0, -69)
        draw_sprite(scene, head, px, py, scale=R)
    px, py = P(0, -32)
    draw_sprite(scene, can, px, py, scale=S)
    if phase == "peek":
        px, py = P(0, -63)
        draw_sprite(scene, peek_paws, px, py, scale=R)
    px, py = P(-57, -9)
    draw_sprite(scene, lid, px, py, scale=S, rot=-0.08 if phase != "peek" else -0.35)
    return scene


def main():
    head = make_head()
    body = make_body()
    paws = make_paws()
    peek_paws = make_peek_paws()
    tail = make_tail()
    can = make_trash_can()
    lid = make_trash_lid()
    glow = make_glow()
    rays = make_rays()
    sparkle = make_sparkle()
    shadow = make_shadow()

    assets = {
        "raccoon_head.png": head,
        "raccoon_body.png": body,
        "raccoon_paws.png": paws,
        "raccoon_peek_paws.png": peek_paws,
        "raccoon_tail.png": tail,
        "trash_can.png": can,
        "trash_lid.png": lid,
        "glow.png": glow,
        "rays.png": rays,
        "sparkle.png": sparkle,
        "shadow.png": shadow,
    }
    # Smooth bilinear sampling for the 3D rendered raccoon sprites: they are drawn slightly
    # downscaled in the HUD, where crisp nearest sampling of a high-res render would alias.
    # Blurred sprites are also padded with a transparent margin: Minecraft's mipmap sampler
    # reads past the texture border (the texture is not clamped), so artwork touching an edge
    # wrapped around and showed up as a dark dashed line above the raccoon's head. The padding
    # makes that border transparent, and the renderer keeps the artwork centred by drawing the
    # sprites 2 * BLUR_PAD pixels larger on both axes.
    BLUR_PAD = 16  # pixels on every side (= 8 local units at 2 px/unit)
    blur_names = ("raccoon_head.png", "raccoon_body.png", "raccoon_paws.png", "raccoon_peek_paws.png", "raccoon_tail.png")
    blur_meta = '{\n  "texture": {\n    "blur": true\n  }\n}\n'
    for name in blur_names:
        assets[name] = assets[name].padded(BLUR_PAD)
        with open(os.path.join(OUT, name + ".mcmeta"), "w", encoding="utf-8", newline="\n") as f:
            f.write(blur_meta)
    for name, img in assets.items():
        img.save(os.path.join(OUT, name))
        print("wrote", name, img.w, "x", img.h)

    icon = make_icon(head, peek_paws, rays, sparkle)
    icon.save(ICON_OUT)
    print("wrote icon.png", icon.w, "x", icon.h)

    # previews for visual inspection (written outside the project)
    if os.environ.get("RACCOON_PREVIEW", "1") == "1":
        tmp = os.environ.get("TEMP", ".")
        # parts at their native 2px/unit resolution + assembled raccoon (frames aligned)
        sheet = Canvas(192 + 16 + 112 + 16 + 80 + 16 + 192, 240)
        sheet.blit(body, 0, 0)
        sheet.blit(head, 208, 10)
        sheet.blit(tail, 336, 0)
        ox = 336 + 80 + 16
        sheet.blit(tail, ox + 106, 154)          # tail frame X[5,45] Y[13,77] inside the body frame
        sheet.blit(body, ox, 0)
        sheet.blit(head, ox + 40, 34)            # head frame X[-28,28] Y[85,137] inside the body frame
        sheet.blit(paws, ox, 0)
        make_preview("raccoon_parts.png", sheet, scale=2)

        make_preview("head_zoom.png", head, scale=4)

        for phase, name in (("hold", "scene_hold.png"), ("peek", "scene_peek.png")):
            scene = preview_scene(head, body, paws, peek_paws, tail, can, lid, rays, glow, shadow, sparkle, phase)
            scene.save(os.path.join(tmp, name))
            print("preview", os.path.join(tmp, name))

        make_preview("icon_preview.png", icon, scale=4)

    print("done")


if __name__ == "__main__":
    main()

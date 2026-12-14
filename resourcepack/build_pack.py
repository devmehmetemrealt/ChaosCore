#!/usr/bin/env python3
"""
CHAOS SMP kaynak paketi uretici (Minecraft 1.21.8, pack_format 64).

Tum PNG/JSON dosyalari kodla uretilir; boylece paket her derlemede ayni sekilde yeniden olusturulabilir
ve renkleri/sekilleri bu dosyadan degistirebilirsin.

Kullanim:
    pip install pillow
    python3 resourcepack/build_pack.py            # resourcepack/pack/ + resourcepack/ChaosSMP-Pack.zip
    python3 resourcepack/build_pack.py --out x.zip

Uretilenler:
  * GUI zeminleri (chaos:gui fontu)     -> ChaosCore menuleri
  * Menu ikonlari (item_model)          -> chaos:<isim>
  * Rutbe ikonlari (chaos:icons fontu)  -> sohbet / name tag
  * Logo (chaos:logo fontu)             -> scoreboard basligi
  * HUD: can, aclik, zirh, hava, XP, hotbar, bossbar
  * ESC menusu dugmeleri ve Turkce metinler
"""
import argparse
import hashlib
import json
import os
import shutil
import zipfile

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
PACK = os.path.join(HERE, "pack")
SPR = "assets/minecraft/textures/gui/sprites"


# ------------------------------------------------------------------ yardimcilar
def hexc(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def shade(c, f):
    return (max(0, min(255, int(c[0] * f))), max(0, min(255, int(c[1] * f))), max(0, min(255, int(c[2] * f))),
            c[3] if len(c) > 3 else 255)


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(4))


def out_path(rel):
    p = os.path.join(PACK, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    return p


def save(img, rel):
    img.save(out_path(rel), "PNG")


def write_json(rel, obj):
    with open(out_path(rel), "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=True, indent=2)


def new(w, h):
    return Image.new("RGBA", (w, h), (0, 0, 0, 0))


def vgrad(img, box, c1, c2):
    x0, y0, x1, y1 = box
    for y in range(y0, y1 + 1):
        t = 0 if y1 == y0 else (y - y0) / (y1 - y0)
        ImageDraw.Draw(img).line([(x0, y), (x1, y)], fill=lerp(c1, c2, t))


def hgrad(img, box, c1, c2):
    x0, y0, x1, y1 = box
    for x in range(x0, x1 + 1):
        t = 0 if x1 == x0 else (x - x0) / (x1 - x0)
        ImageDraw.Draw(img).line([(x, y0), (x, y1)], fill=lerp(c1, c2, t))


def blit(img, rows, x, y, color, scale=1):
    """ASCII bitmap ('X' = dolu) ciz."""
    px = img.load()
    for ry, row in enumerate(rows):
        for rx, ch in enumerate(row):
            if ch == "X":
                for sy in range(scale):
                    for sx in range(scale):
                        xx, yy = x + rx * scale + sx, y + ry * scale + sy
                        if 0 <= xx < img.width and 0 <= yy < img.height:
                            px[xx, yy] = color


# ------------------------------------------------------------------ 5x7 piksel yazi tipi
F = {}


def g(ch, rows):
    F[ch] = rows


g("A", [".XXX.", "X...X", "X...X", "XXXXX", "X...X", "X...X", "X...X"])
g("B", ["XXXX.", "X...X", "X...X", "XXXX.", "X...X", "X...X", "XXXX."])
g("C", [".XXX.", "X...X", "X....", "X....", "X....", "X...X", ".XXX."])
g("D", ["XXXX.", "X...X", "X...X", "X...X", "X...X", "X...X", "XXXX."])
g("E", ["XXXXX", "X....", "X....", "XXXX.", "X....", "X....", "XXXXX"])
g("F", ["XXXXX", "X....", "X....", "XXXX.", "X....", "X....", "X...."])
g("G", [".XXX.", "X...X", "X....", "X.XXX", "X...X", "X...X", ".XXXX"])
g("H", ["X...X", "X...X", "X...X", "XXXXX", "X...X", "X...X", "X...X"])
g("I", [".XXX.", "..X..", "..X..", "..X..", "..X..", "..X..", ".XXX."])
g("J", ["..XXX", "...X.", "...X.", "...X.", "...X.", "X..X.", ".XX.."])
g("K", ["X...X", "X..X.", "X.X..", "XX...", "X.X..", "X..X.", "X...X"])
g("L", ["X....", "X....", "X....", "X....", "X....", "X....", "XXXXX"])
g("M", ["X...X", "XX.XX", "X.X.X", "X.X.X", "X...X", "X...X", "X...X"])
g("N", ["X...X", "XX..X", "X.X.X", "X..XX", "X...X", "X...X", "X...X"])
g("O", [".XXX.", "X...X", "X...X", "X...X", "X...X", "X...X", ".XXX."])
g("P", ["XXXX.", "X...X", "X...X", "XXXX.", "X....", "X....", "X...."])
g("Q", [".XXX.", "X...X", "X...X", "X...X", "X.X.X", "X..X.", ".XX.X"])
g("R", ["XXXX.", "X...X", "X...X", "XXXX.", "X.X..", "X..X.", "X...X"])
g("S", [".XXXX", "X....", "X....", ".XXX.", "....X", "....X", "XXXX."])
g("T", ["XXXXX", "..X..", "..X..", "..X..", "..X..", "..X..", "..X.."])
g("U", ["X...X", "X...X", "X...X", "X...X", "X...X", "X...X", ".XXX."])
g("V", ["X...X", "X...X", "X...X", "X...X", "X...X", ".X.X.", "..X.."])
g("W", ["X...X", "X...X", "X...X", "X.X.X", "X.X.X", "XX.XX", "X...X"])
g("X", ["X...X", "X...X", ".X.X.", "..X..", ".X.X.", "X...X", "X...X"])
g("Y", ["X...X", "X...X", ".X.X.", "..X..", "..X..", "..X..", "..X.."])
g("Z", ["XXXXX", "....X", "...X.", "..X..", ".X...", "X....", "XXXXX"])
g(" ", [".....", ".....", ".....", ".....", ".....", ".....", "....."])
g("-", [".....", ".....", ".....", "XXXXX", ".....", ".....", "....."])
# Turkce: 6 satirlik harf + ust/alt isaret
g("Ö", [".X.X.", ".XXX.", "X...X", "X...X", "X...X", "X...X", ".XXX."])
g("Ü", [".X.X.", "X...X", "X...X", "X...X", "X...X", "X...X", ".XXX."])
g("İ", ["..X..", ".XXX.", "..X..", "..X..", "..X..", "..X..", ".XXX."])
g("Ç", [".XXX.", "X...X", "X....", "X....", "X...X", ".XXX.", "..X.."])
g("Ş", [".XXXX", "X....", ".XXX.", "....X", "....X", "XXXX.", "..X.."])


def text_width(s, scale):
    return len(s) * 6 * scale - scale


def draw_text(img, x, y, s, color, scale=1, shadow=None):
    for i, ch in enumerate(s):
        rows = F.get(ch.upper() if ch not in F else ch, F[" "])
        if shadow:
            blit(img, rows, x + i * 6 * scale + scale, y + scale, shadow, scale)
        blit(img, rows, x + i * 6 * scale, y, color, scale)


# ------------------------------------------------------------------ 8x8 ikon sekilleri
G = {
    "info": ["...XX...", "...XX...", "........", "..XXX...", "...XX...", "...XX...", "...XX...", "..XXXX.."],
    "rules": [".XXXXXX.", "X......X", "X.XXXX.X", "X......X", "X.XXXX.X", "X......X", "X.XXXX.X", ".XXXXXX."],
    "shield": ["XXXXXXXX", "XXXXXXXX", "XXXXXXXX", "XXXXXXXX", ".XXXXXX.", "..XXXX..", "...XX...", "........"],
    "person": ["..XXXX..", ".XXXXXX.", ".XXXXXX.", "..XXXX..", ".XXXXXX.", "XXXXXXXX", "XXXXXXXX", "XXXXXXXX"],
    "question": ["..XXXX..", ".XX..XX.", "....XX..", "...XX...", "...XX...", "........", "...XX...", "...XX..."],
    "tshirt": ["XXX..XXX", "XXXXXXXX", ".XXXXXX.", ".XXXXXX.", ".XXXXXX.", ".XXXXXX.", ".XXXXXX.", "........"],
    "chest": ["XXXXXXXX", "X......X", "XXXXXXXX", "XXX..XXX", "XXX..XXX", "XXXXXXXX", "XXXXXXXX", "........"],
    "home": ["...XX...", "..XXXX..", ".XXXXXX.", "XXXXXXXX", ".XX..XX.", ".XX..XX.", ".XX..XX.", "........"],
    "globe": ["..XXXX..", ".XX..XX.", "XX....XX", "X..XX..X", "X..XX..X", "XX....XX", ".XX..XX.", "..XXXX.."],
    "x": ["X......X", "XX....XX", ".XX..XX.", "..XXXX..", "..XXXX..", ".XX..XX.", "XX....XX", "X......X"],
    "arrowL": ["...X....", "..XX....", ".XXXXXXX", "XXXXXXXX", "XXXXXXXX", ".XXXXXXX", "..XX....", "...X...."],
    "arrowR": ["....X...", "....XX..", "XXXXXXX.", "XXXXXXXX", "XXXXXXXX", "XXXXXXX.", "....XX..", "....X..."],
    "crown": ["X..XX..X", "XX.XX.XX", "XXXXXXXX", "XXXXXXXX", "XXXXXXXX", "XXXXXXXX", "........", "........"],
    "wand": ["......XX", ".....XX.", "....XX..", "...XX...", "..XX....", ".XX.....", "XX......", "X......."],
    "gear": ["...XX...", ".X.XX.X.", "..XXXX..", "XXX..XXX", "XXX..XXX", "..XXXX..", ".X.XX.X.", "...XX..."],
    "clock": ["..XXXX..", ".X....X.", "X...X..X", "X...X..X", "X...XX.X", "X......X", ".X....X.", "..XXXX.."],
    "skull": [".XXXXXX.", "XXXXXXXX", "XX.XX.XX", "XX.XX.XX", "XXXXXXXX", ".XXXXXX.", ".X.XX.X.", ".XXXXXX."],
    "speech": ["XXXXXXXX", "X......X", "X......X", "XXXXXXXX", "..XX....", ".XX.....", "........", "........"],
    "snow": ["...XX...", "X..XX..X", ".X.XX.X.", "..XXXX..", "XXXXXXXX", "..XXXX..", ".X.XX.X.", "X..XX..X"],
    "heart": [".XX..XX.", "XXXXXXXX", "XXXXXXXX", "XXXXXXXX", ".XXXXXX.", "..XXXX..", "...XX...", "........"],
    "eye": ["........", "..XXXX..", ".XX..XX.", "XX.XX.XX", "XX.XX.XX", ".XX..XX.", "..XXXX..", "........"],
    "star": ["...XX...", "...XX...", "XXXXXXXX", ".XXXXXX.", "..XXXX..", ".XXX.XX.", ".XX...XX", "X......X"],
    "flag": ["XXXXXX..", "XXXXXXX.", "XXXXXX..", "XX......", "XX......", "XX......", "XX......", "XX......"],
    "lock": ["..XXXX..", ".XX..XX.", ".XX..XX.", "XXXXXXXX", "XXXXXXXX", "XXX..XXX", "XXX..XXX", "XXXXXXXX"],
    "sword": ["......XX", ".....XXX", "....XXX.", "X..XXX..", "XXXXX...", ".XXX....", ".XX.....", "X.X....."],
    "sun": ["X..XX..X", ".X.XX.X.", "..XXXX..", "XXXXXXXX", "XXXXXXXX", "..XXXX..", ".X.XX.X.", "X..XX..X"],
    "moon": ["..XXX...", ".XXX....", "XXX.....", "XXX.....", "XXX.....", "XXX.....", ".XXX..XX", "..XXXXX."],
    "cloud": ["........", "...XXX..", "..XXXXX.", ".XXXXXXX", "XXXXXXXX", "XXXXXXXX", ".XXXXXX.", "........"],
    "plus": ["..XXXX..", "..XXXX..", "XXXXXXXX", "XXXXXXXX", "XXXXXXXX", "XXXXXXXX", "..XXXX..", "..XXXX.."],
    "diamond": ["..XXXX..", ".XXXXXX.", "XXXXXXXX", ".XXXXXX.", "..XXXX..", "...XX...", "........", "........"],
    "ping": [".......X", ".......X", ".....X.X", ".....X.X", "...X.X.X", "...X.X.X", ".X.X.X.X", ".X.X.X.X"],
}

# menu ikonlari: model adi -> (sekil, renk)
ICONS = {
    "info": ("info", "#3498db"), "rules": ("rules", "#f1c40f"), "staff": ("shield", "#3498db"),
    "players": ("person", "#2ecc71"), "guide": ("question", "#9b59b6"), "skin": ("tshirt", "#e67e22"),
    "vault": ("chest", "#d4a017"), "home": ("home", "#27ae60"), "warp": ("globe", "#8e44ad"),
    "shield": ("shield", "#c0392b"), "close": ("x", "#c0392b"), "back": ("arrowL", "#7f8c8d"),
    "prev": ("arrowL", "#7f8c8d"), "next": ("arrowR", "#7f8c8d"), "person": ("person", "#95a5a6"),
    "rank": ("crown", "#f1c40f"), "wand": ("wand", "#e91e8c"), "reload": ("gear", "#1abc9c"),
    "settings": ("gear", "#f39c12"), "kick": ("arrowR", "#e67e22"), "tempban": ("clock", "#e74c3c"),
    "ban": ("skull", "#922b21"), "mute": ("speech", "#e67e22"), "unmute": ("speech", "#2ecc71"),
    "freeze": ("snow", "#5dade2"), "tp": ("globe", "#9b59b6"), "tphere": ("globe", "#d35400"),
    "heal": ("heart", "#e74c3c"), "invsee": ("eye", "#95a5a6"), "gamemode": ("star", "#f1c40f"),
    "warn": ("flag", "#f39c12"), "lock": ("lock", "#c0392b"), "pvp": ("sword", "#e74c3c"),
    "sun": ("sun", "#f1c40f"), "moon": ("moon", "#5b6abf"), "weather": ("cloud", "#5dade2"),
    "clear": ("speech", "#bdc3c7"),
}

# rutbe ikonlari (chaos:icons fontu): sira =  + indeks
RANK_ICONS = [
    ("crown", "#f1c40f"), ("shield", "#e74c3c"), ("star", "#f39c12"), ("plus", "#2ecc71"),
    ("diamond", "#5dade2"), ("person", "#bdc3c7"), ("skull", "#ecf0f1"), ("heart", "#ff5a73"),
    ("globe", "#8e9bff"), ("chest", "#d4a017"), ("clock", "#bdc3c7"), ("sword", "#e74c3c"),
    ("ping", "#2ecc71"), None, None, None,
]

# menu zeminleri: (dosya, baslik, vurgu rengi) - sira =  + indeks (MenuBg.java ile ayni)
MENUS = [
    ("main", "CHAOS SMP", "#e0453a"), ("rules", "KURALLAR", "#f1c40f"), ("staff", "YETKİLİLER", "#3498db"),
    ("players", "OYUNCULAR", "#2ecc71"), ("skin", "SKİN SEÇ", "#e67e22"), ("admin", "YÖNETİM", "#c0392b"),
    ("actions", "İŞLEMLER", "#9b59b6"), ("ranks", "RÜTBELER", "#f1c40f"), ("settings", "AYARLAR", "#95a5a6"),
]


# ------------------------------------------------------------------ GUI zeminleri
def menu_bg(title, accent):
    w, h = 176, 222
    img = new(w, h)
    d = ImageDraw.Draw(img)
    acc = hexc(accent)
    d.rectangle([0, 0, w - 1, h - 1], fill=hexc("#16161f"))
    d.rectangle([0, 0, w - 1, h - 1], outline=hexc("#0a0a10"))
    # baslik seridi
    vgrad(img, (1, 1, w - 2, 15), shade(acc, 0.55), shade(acc, 0.28))
    d.line([(1, 16), (w - 2, 16)], fill=acc)
    draw_text(img, 8, 1, title, (255, 255, 255, 255), 2, shadow=(0, 0, 0, 160))

    def cell(x, y):
        d.rectangle([x, y, x + 17, y + 17], fill=hexc("#232331"))
        d.line([(x, y), (x + 17, y)], fill=hexc("#0c0c12"))
        d.line([(x, y), (x, y + 17)], fill=hexc("#0c0c12"))
        d.line([(x, y + 17), (x + 17, y + 17)], fill=hexc("#34344a"))
        d.line([(x + 17, y), (x + 17, y + 17)], fill=hexc("#34344a"))

    for r in range(6):
        for c in range(9):
            cell(7 + 18 * c, 17 + 18 * r)
    d.line([(8, 128 + 8), (w - 9, 128 + 8)], fill=shade(acc, 0.45))
    draw_text(img, 8, 127, "ENVANTER", hexc("#6a6a80"), 1)
    for r in range(3):
        for c in range(9):
            cell(7 + 18 * c, 139 + 18 * r)
    for c in range(9):
        cell(7 + 18 * c, 197)
    return img


# ------------------------------------------------------------------ ikonlar
def make_icon(shape, color):
    img = new(16, 16)
    d = ImageDraw.Draw(img)
    base = hexc(color)
    d.rounded_rectangle([0, 0, 15, 15], radius=4, fill=shade(base, 0.35), outline=shade(base, 0.2))
    vgrad_img = new(16, 16)
    vgrad(vgrad_img, (1, 1, 14, 14), shade(base, 0.95), shade(base, 0.55))
    mask = Image.new("L", (16, 16), 0)
    ImageDraw.Draw(mask).rounded_rectangle([1, 1, 14, 14], radius=3, fill=255)
    img.paste(vgrad_img, (0, 0), mask)
    d.rounded_rectangle([0, 0, 15, 15], radius=4, outline=shade(base, 0.25))
    blit(img, G[shape], 5, 5, (0, 0, 0, 110))
    blit(img, G[shape], 4, 4, (255, 255, 255, 255))
    return img


def make_rank_strip():
    img = new(16 * 8, 8)
    for i, entry in enumerate(RANK_ICONS):
        if entry is None:
            continue
        shape, color = entry
        base = hexc(color)
        blit(img, G[shape], i * 8, 0, base)
        # alt kenara hafif golge
        px = img.load()
        for ry, row in enumerate(G[shape]):
            for rx, ch in enumerate(row):
                if ch == "X" and ry + 1 < 8 and G[shape][ry + 1][rx] != "X":
                    px[i * 8 + rx, ry] = shade(base, 0.7)
    return img


def make_logo():
    img = new(112, 16)
    s = "CHAOS SMP"
    x = 3
    for i, ch in enumerate(s):
        c = hexc("#ff4b4b") if i < 5 else hexc("#ffffff")
        rows = F.get(ch, F[" "])
        blit(img, rows, x + 1, 2, (0, 0, 0, 170), 2)
        blit(img, rows, x, 1, c, 2)
        x += 12
    return img


# ------------------------------------------------------------------ HUD
HEART = [".XXX.XXX.", "XXXXXXXXX", "XXXXXXXXX", "XXXXXXXXX", ".XXXXXXX.", "..XXXXX..", "...XXX...", "....X....", "........."]
FOOD = ["....MMMM.", "...MMMMMM", "..MMMMMMM", "..MMMMMMM", "...MMMMM.", "..BMMM...", ".BB.M....", "BB.......", "B........"]
ARMOR = ["XX.....XX", "XXX...XXX", "XXXXXXXXX", ".XXXXXXX.", ".XXXXXXX.", ".XXXXXXX.", ".XXXXXXX.", ".XXXXXXX.", ".XXXXXXX."]
BUBBLE = ["..XXXXX..", ".XXXXXXX.", "XXXXXXXXX", "XXXXXXXXX", "XXXXXXXXX", "XXXXXXXXX", "XXXXXXXXX", ".XXXXXXX.", "..XXXXX.."]


def sprite(mask, colorfn, half=None, empty=None):
    """mask: 9x9 sekil. colorfn(x,y,ch,edge)->renk; half: bu sutundan sonrasi 'empty' stili."""
    img = new(9, 9)
    px = img.load()
    h, w = len(mask), len(mask[0])
    for y in range(h):
        for x in range(w):
            ch = mask[y][x]
            if ch in ".":
                continue
            edge = False
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if nx < 0 or ny < 0 or nx >= w or ny >= h or mask[ny][nx] == ".":
                    edge = True
            use = colorfn
            if half is not None and x > half and empty is not None:
                use = empty
            px[x, y] = use(x, y, ch, edge)
    return img


def heart_style(fill, outline, hi):
    def fn(x, y, ch, edge):
        if edge:
            return outline
        if y == 1 and x in (1, 2):
            return hi
        return fill
    return fn


def save_hearts():
    container = heart_style(hexc("#17171f"), hexc("#3b3b4a"), hexc("#17171f"))
    container_b = heart_style(hexc("#17171f"), hexc("#ffffff"), hexc("#17171f"))
    save(sprite(HEART, container), SPR + "/hud/heart/container.png")
    save(sprite(HEART, container_b), SPR + "/hud/heart/container_blinking.png")
    variants = {
        "": ("#ff3b53", "#7d0f22", "#ffa0ad", "#ff7a8c"),
        "absorbing_": ("#ffc83d", "#8a5a00", "#fff1b0", "#ffe08a"),
        "poisoned_": ("#8fbf2e", "#46601a", "#d4f08a", "#b0d95a"),
        "withered_": ("#4a4a4a", "#111111", "#7a7a7a", "#6a6a6a"),
        "frozen_": ("#7fe0ff", "#1f6b8a", "#d8f6ff", "#a8ecff"),
    }
    for prefix, (fill, outline, hi, blink) in variants.items():
        normal = heart_style(hexc(fill), hexc(outline), hexc(hi))
        blinking = heart_style(hexc(blink), hexc("#ffffff"), hexc("#ffffff"))
        save(sprite(HEART, normal), SPR + f"/hud/heart/{prefix}full.png")
        save(sprite(HEART, blinking), SPR + f"/hud/heart/{prefix}full_blinking.png")
        save(sprite(HEART, normal, half=4, empty=container), SPR + f"/hud/heart/{prefix}half.png")
        save(sprite(HEART, blinking, half=4, empty=container_b), SPR + f"/hud/heart/{prefix}half_blinking.png")


def save_food():
    def style(meat, meat_out, hi, bone, bone_out):
        def fn(x, y, ch, edge):
            if ch == "B":
                return hexc(bone_out) if edge else hexc(bone)
            if edge:
                return hexc(meat_out)
            return hexc(hi) if (y == 1 and x in (5, 6)) else hexc(meat)
        return fn

    empty = lambda x, y, ch, edge: hexc("#3b3b4a") if edge else hexc("#17171f")
    normal = style("#e8863a", "#6b2f0c", "#ffc27a", "#f4ecd8", "#7a7260")
    hunger = style("#8aa05a", "#2f3b17", "#c4d89a", "#d8d8b8", "#6a6a50")
    save(sprite(FOOD, normal), SPR + "/hud/food_full.png")
    save(sprite(FOOD, hunger), SPR + "/hud/food_full_hunger.png")
    save(sprite(FOOD, normal, half=4, empty=empty), SPR + "/hud/food_half.png")
    save(sprite(FOOD, hunger, half=4, empty=empty), SPR + "/hud/food_half_hunger.png")
    save(sprite(FOOD, empty), SPR + "/hud/food_empty.png")
    save(sprite(FOOD, empty), SPR + "/hud/food_empty_hunger.png")


def save_armor_air():
    def steel(x, y, ch, edge):
        if edge:
            return hexc("#3b4658")
        return hexc("#eef3fa") if y == 3 and x in (2, 3) else hexc("#b8c4d6")

    empty = lambda x, y, ch, edge: hexc("#3b3b4a") if edge else hexc("#17171f")
    save(sprite(ARMOR, steel), SPR + "/hud/armor_full.png")
    save(sprite(ARMOR, steel, half=4, empty=empty), SPR + "/hud/armor_half.png")
    save(sprite(ARMOR, empty), SPR + "/hud/armor_empty.png")

    def bubble(x, y, ch, edge):
        if edge:
            return hexc("#1f5f8a")
        return hexc("#d6f3ff") if (x, y) in ((2, 2), (3, 2), (2, 3)) else hexc("#6fd0ff")

    def burst(x, y, ch, edge):
        return hexc("#ffffff") if edge else hexc("#e8f8ff")

    save(sprite(BUBBLE, bubble), SPR + "/hud/air.png")
    save(sprite(BUBBLE, burst), SPR + "/hud/air_bursting.png")
    save(sprite(BUBBLE, empty), SPR + "/hud/air_empty.png")


def save_bars():
    # XP
    bg = new(182, 5)
    d = ImageDraw.Draw(bg)
    d.rounded_rectangle([0, 0, 181, 4], radius=2, fill=hexc("#11111a", 225), outline=hexc("#000000", 200))
    save(bg, SPR + "/hud/experience_bar_background.png")
    pr = new(182, 5)
    hgrad(pr, (1, 1, 180, 3), hexc("#8dff6b"), hexc("#2ecc40"))
    ImageDraw.Draw(pr).line([(1, 1), (180, 1)], fill=hexc("#d6ffc8"))
    save(pr, SPR + "/hud/experience_bar_progress.png")
    # bossbar (kirmizi)
    bb = new(182, 5)
    ImageDraw.Draw(bb).rounded_rectangle([0, 0, 181, 4], radius=2, fill=hexc("#12121a", 235), outline=hexc("#000000", 220))
    save(bb, SPR + "/boss_bar/red_background.png")
    bp = new(182, 5)
    hgrad(bp, (1, 1, 180, 3), hexc("#ff4b5c"), hexc("#c0182b"))
    ImageDraw.Draw(bp).line([(1, 1), (180, 1)], fill=hexc("#ff9aa5"))
    save(bp, SPR + "/boss_bar/red_progress.png")
    # hotbar
    hb = new(182, 22)
    d = ImageDraw.Draw(hb)
    d.rounded_rectangle([0, 0, 181, 21], radius=3, fill=hexc("#0e0e16", 205), outline=hexc("#000000", 230))
    for i in range(9):
        d.rectangle([2 + 20 * i, 2, 19 + 20 * i, 19], fill=hexc("#1c1c28", 215), outline=hexc("#2b2b3c", 255))
    save(hb, SPR + "/hud/hotbar.png")
    sel = new(24, 23)
    d = ImageDraw.Draw(sel)
    d.rounded_rectangle([0, 0, 23, 22], radius=3, outline=hexc("#ff4b4b"), width=2)
    d.rounded_rectangle([2, 2, 21, 20], radius=2, outline=hexc("#ffffff", 120), width=1)
    save(sel, SPR + "/hud/hotbar_selection.png")


def save_buttons():
    def btn(fill_top, fill_bot, outline, hilite):
        img = new(200, 20)
        d = ImageDraw.Draw(img)
        vgrad(img, (0, 0, 199, 19), fill_top, fill_bot)
        d.rectangle([0, 0, 199, 19], outline=outline)
        d.line([(1, 1), (198, 1)], fill=hilite)
        d.line([(1, 18), (198, 18)], fill=shade(fill_bot, 0.75))
        return img

    save(btn(hexc("#2e2e40"), hexc("#20202e"), hexc("#0b0b12"), hexc("#44445c")), SPR + "/widget/button.png")
    save(btn(hexc("#5a2430"), hexc("#3a1620"), hexc("#e0453a"), hexc("#ff7a6e")), SPR + "/widget/button_highlighted.png")
    save(btn(hexc("#1c1c24"), hexc("#16161c"), hexc("#0b0b12"), hexc("#26262f")), SPR + "/widget/button_disabled.png")
    meta = {"gui": {"scaling": {"type": "nine_slice", "width": 200, "height": 20, "border": 3}}}
    for n in ("button", "button_highlighted", "button_disabled"):
        write_json(SPR + f"/widget/{n}.png.mcmeta", meta)


def save_lang():
    tr = {
        "menu.returnToGame": "Oyuna Dön",
        "menu.disconnect": "Sunucudan Ayrıl",
        "menu.options": "Ayarlar...",
        "menu.game": "CHAOS SMP",
        "menu.returnToMenu": "Kaydet ve Ana Menüye Dön",
        "menu.paused": "Oyun Duraklatıldı",
        "gui.advancements": "Başarımlar",
        "gui.stats": "İstatistikler",
        "menu.sendFeedback": "Geri Bildirim",
        "menu.reportBugs": "Hata Bildir",
        "menu.playerReporting": "Oyuncu Bildir",
        "menu.shareToLan": "LAN'da Aç",
    }
    en = dict(tr)
    en.update({
        "menu.returnToGame": "Back to Game",
        "menu.disconnect": "Leave Server",
        "menu.options": "Settings...",
        "menu.paused": "Game Paused",
        "gui.advancements": "Advancements",
        "gui.stats": "Statistics",
        "menu.sendFeedback": "Give Feedback",
        "menu.reportBugs": "Report Bugs",
        "menu.playerReporting": "Player Reporting",
        "menu.returnToMenu": "Save and Quit to Title",
        "menu.shareToLan": "Open to LAN",
    })
    write_json("assets/minecraft/lang/tr_tr.json", tr)
    write_json("assets/minecraft/lang/en_us.json", en)


# ------------------------------------------------------------------ ana akis
def build():
    if os.path.isdir(PACK):
        shutil.rmtree(PACK)
    os.makedirs(PACK)

    write_json("pack.mcmeta", {"pack": {"pack_format": 64, "description": "CHAOS SMP Kaynak Paketi"}})
    pk = new(64, 64)
    d = ImageDraw.Draw(pk)
    vgrad(pk, (0, 0, 63, 63), hexc("#e0453a"), hexc("#6b1010"))
    d.rectangle([0, 0, 63, 63], outline=hexc("#000000"))
    blit(pk, F["C"], 14, 14, (0, 0, 0, 120), 6)
    blit(pk, F["C"], 12, 12, (255, 255, 255, 255), 6)
    save(pk, "pack.png")

    # GUI zeminleri + font
    gui_providers = [{"type": "space", "advances": {"": -8}}]
    for i, (key, title, accent) in enumerate(MENUS):
        save(menu_bg(title, accent), f"assets/chaos/textures/font/gui/{key}.png")
        gui_providers.append({"type": "bitmap", "file": f"chaos:font/gui/{key}.png", "ascent": 13, "height": 222,
                              "chars": [chr(0xE000 + i)]})
    write_json("assets/chaos/font/gui.json", {"providers": gui_providers})

    # rutbe ikonlari
    save(make_rank_strip(), "assets/chaos/textures/font/icons.png")
    write_json("assets/chaos/font/icons.json", {"providers": [{
        "type": "bitmap", "file": "chaos:font/icons.png", "ascent": 7, "height": 8,
        "chars": ["".join(chr(0xE100 + i) for i in range(16))]}]})

    # logo
    save(make_logo(), "assets/chaos/textures/font/logo.png")
    write_json("assets/chaos/font/logo.json", {"providers": [{
        "type": "bitmap", "file": "chaos:font/logo.png", "ascent": 14, "height": 16, "chars": [""]}]})

    # menu ikonlari (item_model)
    for name, (shape, color) in ICONS.items():
        save(make_icon(shape, color), f"assets/chaos/textures/item/{name}.png")
        write_json(f"assets/chaos/models/item/{name}.json",
                   {"parent": "minecraft:item/generated", "textures": {"layer0": f"chaos:item/{name}"}})
        write_json(f"assets/chaos/items/{name}.json",
                   {"model": {"type": "minecraft:model", "model": f"chaos:item/{name}"}})

    save_hearts()
    save_food()
    save_armor_air()
    save_bars()
    save_buttons()
    save_lang()


def make_zip(path):
    files = []
    for root, _, names in os.walk(PACK):
        for n in names:
            full = os.path.join(root, n)
            files.append((os.path.relpath(full, PACK).replace(os.sep, "/"), full))
    files.sort()
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as z:
        for rel, full in files:
            info = zipfile.ZipInfo(rel, date_time=(2020, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            with open(full, "rb") as f:
                z.writestr(info, f.read())
    sha = hashlib.sha1(open(path, "rb").read()).hexdigest()
    return len(files), sha


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default=os.path.join(HERE, "ChaosSMP-Pack.zip"))
    args = ap.parse_args()
    build()
    count, sha = make_zip(args.out)
    print(f"{count} dosya -> {args.out}")
    print(f"SHA1: {sha}")

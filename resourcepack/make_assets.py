#!/usr/bin/env python3
# Рисует картинки ресурспака: логотип для глав, схему клавиш, иконку книги квестов.
# Запуск: python3 -I resourcepack/make_assets.py (нужен Pillow)
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.abspath(__file__))
Q = os.path.join(ROOT, "pack", "assets", "cldquests", "textures", "quests")
B = os.path.join(ROOT, "pack", "assets", "ftbquests", "textures", "item")
BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"


def pixel_text(text, h, fill_top, fill_bot, scale):
    # текст мелким шрифтом без сглаживания, потом увеличение: выглядит пиксельно
    f = ImageFont.truetype(BOLD, h)
    w = int(f.getlength(text)) + 4
    m = Image.new("1", (w, h + 6), 0)
    ImageDraw.Draw(m).text((2, 0), text, font=f, fill=1)
    m = m.crop(m.getbbox())
    W, H = m.size
    img = Image.new("RGBA", (W + 2, H + 2), (0, 0, 0, 0))
    px = img.load()
    mp = m.load()
    # тень со сдвигом на 2 пикселя
    for y in range(H):
        for x in range(W):
            if mp[x, y]:
                px[x + 2, y + 2] = (40, 28, 20, 255)
    for y in range(H):
        t = y / max(1, H - 1)
        col = tuple(int(fill_top[i] * (1 - t) + fill_bot[i] * t) for i in range(3)) + (255,)
        for x in range(W):
            if mp[x, y]:
                px[x, y] = col
    return img.resize((img.width * scale, img.height * scale), Image.NEAREST)


def logo():
    a = pixel_text("Telipailo", 22, (200, 205, 210), (120, 125, 132), 4)
    b = pixel_text("Craft", 22, (250, 214, 110), (190, 130, 40), 4)
    img = Image.new("RGBA", (a.width + b.width + 8, max(a.height, b.height)), (0, 0, 0, 0))
    img.paste(a, (0, 0), a)
    img.paste(b, (a.width + 8, 0), b)
    img.save(os.path.join(Q, "logo.png"))
    return img.size


def keycap(d, x, y, label, f, w=56):
    d.rounded_rectangle((x, y + 4, x + w, y + 52), 8, fill=(60, 60, 66))
    d.rounded_rectangle((x, y, x + w, y + 46), 8, fill=(205, 205, 212), outline=(90, 90, 98), width=2)
    tw = f.getlength(label)
    d.text((x + (w - tw) / 2, y + 9), label, font=f, fill=(30, 30, 36))


def keys():
    W, H = 600, 150
    img = Image.new("RGBA", (W, H), (24, 24, 30, 235))
    d = ImageDraw.Draw(img)
    fk = ImageFont.truetype(BOLD, 22)
    ft = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 15)
    rows = [[("F7", "рельеф"), ("J", "карта"), ("Y", "панель")],
            [("W", "Ponder"), ("R", "рецепт"), ("U", "где нужен")]]
    for r, row in enumerate(rows):
        for c, (k, t) in enumerate(row):
            x, y = 20 + c * 195, 14 + r * 70
            keycap(d, x, y, k, fk)
            d.text((x + 66, y + 14), t, font=ft, fill=(235, 200, 110))
    img.save(os.path.join(Q, "keys.png"))


def book():
    # 32x32 под Faithful 32x: та же книга с латунной шестерёнкой, но со светом и тенью
    import math
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    p = img.load()
    out = (46, 26, 14, 255)
    spine, spine2 = (88, 50, 26, 255), (110, 64, 34, 255)
    pages, pline = (238, 228, 204, 255), (196, 182, 150, 255)
    # обложка: свет слева сверху, тень справа снизу
    for y in range(3, 28):
        for x in range(7, 27):
            t = (x - 7) / 19 * 0.5 + (y - 3) / 24 * 0.5
            c = (int(150 - 50 * t), int(92 - 34 * t), int(52 - 20 * t), 255)
            if (x * 7 + y * 13) % 11 == 0:
                c = (c[0] - 10, c[1] - 7, c[2] - 4, 255)
            p[x, y] = c
    # корешок с полосками
    for y in range(3, 28):
        for x in range(4, 7):
            p[x, y] = spine2 if x == 5 else spine
    for y in (6, 24):
        for x in range(4, 7):
            p[x, y] = (200, 156, 60, 255)
    # страницы справа и снизу
    for y in range(4, 30):
        for x in (27, 28):
            p[x, y] = pline if y % 2 else pages
    for x in range(7, 29):
        for y in (28, 29):
            p[x, y] = pline if x % 2 else pages
    # контур
    for x in range(4, 29):
        p[x, 2] = out
        p[x, 30] = out
    for y in range(2, 31):
        p[3, y] = out
        p[29, y] = out
    for x, y in ((3, 2), (29, 2), (3, 30), (29, 30)):
        p[x, y] = (0, 0, 0, 0)
    # латунная шестерёнка в центре обложки
    cx, cy = 16.5, 14.5
    for y in range(5, 25):
        for x in range(8, 26):
            dx, dy = x + 0.5 - cx, y + 0.5 - cy
            r = math.hypot(dx, dy)
            a = math.atan2(dy, dx)
            rim = 6.2 + (1.6 if math.cos(a * 8) > 0.3 else 0)
            if 2.2 < r <= rim:
                lit = (-dx - dy) / (r + 0.01)
                k = 0.5 + 0.5 * lit
                c = (int(150 + 100 * k), int(100 + 95 * k), int(30 + 70 * k), 255)
                if r > rim - 0.9 or r < 3.1:
                    c = (int(c[0] * 0.7), int(c[1] * 0.7), int(c[2] * 0.7), 255)
                p[x, y] = c
    # тиснёная строка под шестерёнкой
    for x in range(10, 24):
        p[x, 25] = (78, 44, 22, 255)
        p[x, 26] = (168, 110, 64, 255)
    img.save(os.path.join(B, "book.png"))


os.makedirs(Q, exist_ok=True)
os.makedirs(B, exist_ok=True)
print("logo", logo())
keys()
book()

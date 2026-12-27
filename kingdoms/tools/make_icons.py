# Рисует значки поселений для карты JourneyMap: python3 -I kingdoms/tools/make_icons.py
# Значки светлые с тёмным контуром, цвет нации накладывает игра.
import os
from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'cld_kingdoms', 'textures', 'map')
os.makedirs(OUT, exist_ok=True)
W, K = (255, 255, 255, 255), (20, 20, 20, 255)
S = 4


def canvas():
    im = Image.new('RGBA', (32 * S, 32 * S), (0, 0, 0, 0))
    return im, ImageDraw.Draw(im)


def poly(d, pts, fill=W):
    d.polygon([(x * S, y * S) for x, y in pts], fill=fill, outline=K, width=2 * S)


def rect(d, x0, y0, x1, y1, fill=W):
    d.rectangle([x0 * S, y0 * S, x1 * S, y1 * S], fill=fill, outline=K, width=2 * S)


def save(im, name):
    im.resize((32, 32), Image.LANCZOS).save(os.path.join(OUT, name + '.png'))


# столица: корона
im, d = canvas()
poly(d, [(4, 24), (3, 9), (10, 16), (16, 6), (22, 16), (29, 9), (28, 24)])
rect(d, 4, 23, 28, 28)
save(im, 'capital')

# город: стена с двумя башнями и воротами
im, d = canvas()
rect(d, 8, 14, 24, 27)
rect(d, 3, 8, 11, 27)
rect(d, 21, 8, 29, 27)
for x in (3, 7, 21, 25):
    rect(d, x, 5, x + 4, 9)
rect(d, 13, 19, 19, 27, K)
save(im, 'city')

# замок: одна высокая башня с зубцами и флагом
im, d = canvas()
rect(d, 10, 11, 22, 28)
for x in (8, 14, 20):
    rect(d, x, 7, x + 4, 12)
rect(d, 14, 20, 18, 28, K)
d.line([16 * S, 7 * S, 16 * S, 1 * S], fill=K, width=2 * S)
poly(d, [(16, 1), (24, 3), (16, 5)])
save(im, 'castle')

# деревня: дом с крышей
im, d = canvas()
rect(d, 7, 16, 25, 28)
poly(d, [(3, 17), (16, 4), (29, 17)])
rect(d, 14, 21, 18, 28, K)
save(im, 'village')

# руины: обломки колонн
im, d = canvas()
rect(d, 5, 12, 11, 27)
rect(d, 14, 19, 20, 27)
poly(d, [(23, 27), (23, 8), (26, 11), (28, 7), (28, 27)])
rect(d, 3, 26, 29, 29)
save(im, 'ruin')

# памятник: портик с колоннами
im, d = canvas()
poly(d, [(3, 12), (16, 3), (29, 12)])
rect(d, 6, 12, 10, 26)
rect(d, 14, 12, 18, 26)
rect(d, 22, 12, 26, 26)
rect(d, 3, 25, 29, 29)
save(im, 'monument')

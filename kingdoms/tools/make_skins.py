#!/usr/bin/env python3
# Рисует скины жителей cld_kingdoms из слоёв: кожа, лицо, волосы, одежда, детали профессии.
# Раскладка как у жителей MineColonies: лист 128x64, слева обычный скин игрока 64x64 со вторым слоем,
# справа детали моделей. Юбка женской модели остаётся прозрачной, поэтому в игре её не видно.
# Запуск: python3 -I make_skins.py samples <папка>  (20 образцов и лист превью)
import os
import random
import sys

from PIL import Image, ImageDraw, ImageFont

SKIN = {
    'north': [(240, 206, 180), (232, 192, 162), (246, 214, 192), (224, 180, 150)],
    'mid': [(236, 196, 164), (218, 172, 136), (198, 150, 112), (170, 122, 86), (240, 208, 180)],
    'desert': [(196, 146, 100), (170, 118, 76), (142, 96, 60), (112, 74, 46)],
}
HAIR = {
    'north': [(226, 196, 118), (196, 92, 36), (214, 150, 70), (236, 220, 160), (150, 100, 56)],
    'mid': [(96, 62, 34), (52, 38, 28), (150, 104, 56), (206, 170, 100), (124, 60, 30)],
    'desert': [(30, 24, 22), (48, 34, 26), (66, 44, 30)],
}
GREY = (188, 188, 184)
LEATHER = (104, 70, 42)
DARK = (52, 40, 32)
IRON = (150, 154, 160)
GOLD = (232, 190, 64)
FUR = (150, 118, 84)
LINEN = (226, 220, 204)


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c[:3])


def mix(a, b, t):
    return tuple(int(a[i] * (1 - t) + b[i] * t) for i in range(3))


class Skin:
    def __init__(self, seed, slim):
        self.im = Image.new('RGBA', (128, 64), (0, 0, 0, 0))
        self.px = self.im.load()
        self.r = random.Random(seed)
        self.aw = 3 if slim else 4

    # прямоугольник с лёгким шумом, как на ванильных скинах
    def fill(self, x, y, w, h, c, noise=0.06):
        for j in range(h):
            for i in range(w):
                k = 1 + self.r.uniform(-noise, noise)
                self.px[x + i, y + j] = shade(c, k) + (255,)

    def dot(self, x, y, c):
        self.px[x, y] = tuple(c[:3]) + (255,)

    # грани коробки по раскладке Minecraft: имя грани, левый верхний угол, размер
    def faces(self, u, v, w, h, d):
        return {
            'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d),
            'right': (u, v + d, d, h), 'front': (u + d, v + d, w, h),
            'left': (u + d + w, v + d, d, h), 'back': (u + d + w + d, v + d, w, h),
        }

    def part(self, name, layer=False):
        a = self.aw
        base = {
            'head': (0, 0, 8, 8, 8), 'body': (16, 16, 8, 12, 4),
            'rarm': (40, 16, a, 12, 4), 'larm': (32, 48, a, 12, 4),
            'rleg': (0, 16, 4, 12, 4), 'lleg': (16, 48, 4, 12, 4),
        }
        over = {
            'head': (32, 0, 8, 8, 8), 'body': (16, 32, 8, 12, 4),
            'rarm': (40, 32, a, 12, 4), 'larm': (48, 48, a, 12, 4),
            'rleg': (0, 32, 4, 12, 4), 'lleg': (0, 48, 4, 12, 4),
        }
        return self.faces(*(over if layer else base)[name])

    # полоса по всем четырём сторонам части: строки y0..y1 включительно
    def band(self, name, y0, y1, c, layer=False, sides=('front', 'back', 'left', 'right'), noise=0.06):
        f = self.part(name, layer)
        for s in sides:
            x, y, w, h = f[s]
            self.fill(x, y + y0, w, y1 - y0 + 1, c, noise)

    def cap(self, name, c, layer=False, which=('top',)):
        f = self.part(name, layer)
        for s in which:
            x, y, w, h = f[s]
            self.fill(x, y, w, h, c)

    # точка на грани части
    def at(self, name, side, i, j, c, layer=False):
        x, y, w, h = self.part(name, layer)[side]
        if 0 <= i < w and 0 <= j < h:
            self.dot(x + i, y + j, c)


def body(s, skin):
    for n in ('head', 'body', 'rarm', 'larm', 'rleg', 'lleg'):
        s.band(n, 0, 7 if n == 'head' else 11, skin)
        s.cap(n, skin, which=('top', 'bottom'))


def face(s, skin, hair, eye, female, old, lips=None, shadow=None, soot=False, scar=False):
    dark = shade(skin, 0.82)
    for i in (1, 2, 5, 6):
        s.at('head', 'front', i, 3, shade(hair, 0.7))
    s.at('head', 'front', 1, 4, (244, 244, 244))
    s.at('head', 'front', 6, 4, (244, 244, 244))
    s.at('head', 'front', 2, 4, eye)
    s.at('head', 'front', 5, 4, eye)
    s.at('head', 'front', 3, 5, dark)
    s.at('head', 'front', 4, 5, dark)
    mouth = lips if lips else shade(skin, 0.7)
    s.at('head', 'front', 3, 6, mouth)
    s.at('head', 'front', 4, 6, mouth)
    if female:
        # ресницы, тени и румянец вместо другой формы головы
        for i in (1, 6):
            s.at('head', 'front', i, 3, shadow if shadow else shade(hair, 0.5))
        s.at('head', 'front', 2, 3, shadow if shadow else shade(skin, 0.9))
        s.at('head', 'front', 5, 3, shadow if shadow else shade(skin, 0.9))
        s.at('head', 'front', 1, 5, mix(skin, (230, 120, 120), 0.35))
        s.at('head', 'front', 6, 5, mix(skin, (230, 120, 120), 0.35))
    if old:
        for i in (2, 5):
            s.at('head', 'front', i, 5, dark)
        s.at('head', 'front', 3, 2, dark)
        s.at('head', 'front', 4, 2, dark)
    if soot:
        for _ in range(7):
            s.at('head', 'front', s.r.randrange(8), 2 + s.r.randrange(6), mix(skin, (40, 40, 40), 0.45))
    if scar:
        for j in (2, 3, 4, 5):
            s.at('head', 'front', 5 if j < 4 else 6, j, mix(skin, (170, 70, 60), 0.55))


def hair(s, c, style):
    f = s.part('head')
    if style == 'bald':
        s.band('head', 2, 4, c, sides=('left', 'right', 'back'))
        return
    s.cap('head', c)
    rows = {'short': 2, 'crop': 1, 'long': 7, 'bob': 5, 'braids': 7, 'bun': 3}[style]
    s.band('head', 0, rows, c, sides=('back',))
    for side in ('left', 'right'):
        x, y, w, h = f[side]
        s.fill(x, y, w, min(rows, 4) + 1, c)
        if rows > 4:
            # длинные волосы закрывают заднюю половину боков
            bx = x + 4 if side == 'right' else x
            s.fill(bx, y + 5, 4, rows - 4, c)
    s.band('head', 0, 0 if style == 'crop' else 1, c, sides=('front',))
    if style in ('long', 'bob', 'braids'):
        for j in range(2, min(rows, 6) + 1):
            s.at('head', 'front', 0, j, c)
            s.at('head', 'front', 7, j, c)
    if style == 'braids':
        # коса по спине на втором слое
        for j in range(0, 8):
            k = shade(c, 0.85 if j % 2 else 1.05)
            s.at('body', 'back', 3, j, k, True)
            s.at('body', 'back', 4, j, k, True)
        s.at('body', 'back', 3, 8, (150, 40, 40), True)
        s.at('body', 'back', 4, 8, (150, 40, 40), True)
    if style == 'bun':
        s.band('head', 1, 3, shade(c, 0.9), layer=True, sides=('back',))


def beard(s, c, style):
    if style == 'none':
        return
    if style == 'stubble':
        for i in range(1, 7):
            s.at('head', 'front', i, 7, mix(c, (200, 160, 130), 0.5))
        return
    if style in ('moustache', 'full', 'braid'):
        for i in (2, 3, 4, 5):
            s.at('head', 'front', i, 5, c) if style == 'moustache' and i in (2, 5) else None
        if style == 'moustache':
            for i in (2, 5):
                s.at('head', 'front', i, 6, c)
            return
    for i in range(8):
        s.at('head', 'front', i, 7, c)
    for i in (0, 1, 2, 5, 6, 7):
        s.at('head', 'front', i, 6, c)
    for i in (0, 7):
        s.at('head', 'front', i, 5, c)
    for side in ('left', 'right'):
        x, y, w, h = s.part('head')[side]
        s.fill(x + (0 if side == 'left' else 5), y + 5, 3, 3, c)
    if style == 'braid':
        for j in range(0, 4):
            k = shade(c, 0.85 if j % 2 else 1.05)
            s.at('body', 'front', 3, j, k, True)
            s.at('body', 'front', 4, j, k, True)
        s.at('body', 'front', 3, 4, IRON, True)
        s.at('body', 'front', 4, 4, IRON, True)


def tunic(s, c, skin, sleeve=8, neck=True, trim=None, belt=LEATHER):
    s.band('body', 0, 11, c)
    s.cap('body', c, which=('top',))
    for n in ('rarm', 'larm'):
        s.band(n, 0, sleeve, c)
        s.cap(n, c)
        s.band(n, sleeve, sleeve, shade(c, 0.8))
    if neck:
        for i, j in ((3, 0), (4, 0), (3, 1)):
            s.at('body', 'front', i, j, skin)
    if trim:
        s.band('body', 11, 11, trim)
    if belt:
        s.band('body', 8, 8, belt)
        s.at('body', 'front', 3, 8, GOLD if trim == GOLD else IRON)
    # тень под руками, чтобы фигура читалась издалека
    for j in range(2, 11):
        s.at('body', 'front', 0, j, shade(c, 0.88)) if j != 8 or not belt else None
        s.at('body', 'front', 7, j, shade(c, 0.88)) if j != 8 or not belt else None


def trousers(s, c, boots=DARK, cuff=None):
    for n in ('rleg', 'lleg'):
        s.band(n, 0, 8, c)
        s.band(n, 9, 11, boots)
        s.cap(n, boots, which=('bottom',))
        if cuff:
            s.band(n, 8, 8, cuff, noise=0.12)


# юбка рисуется на ногах: отдельной коробки платья в наших скинах нет
def skirt(s, c, hem=None, shoes=DARK):
    for n in ('rleg', 'lleg'):
        s.band(n, 0, 9, c)
        s.band(n, 10, 11, shoes)
        s.cap(n, shoes, which=('bottom',))
        if hem:
            s.band(n, 9, 9, hem)
    for j in range(0, 10, 3):
        s.at('rleg', 'front', 3, j, shade(c, 0.85))
        s.at('lleg', 'front', 0, j + 1, shade(c, 0.85))


def chest(s, c, top=None):
    # грудь женской модели MineColonies: коробка 8x3x3 на листе в 64,49, второй слой в 64,55
    for name, (x, y, w, h) in s.faces(64, 49, 8, 3, 3).items():
        s.fill(x, y, w, h, top if top and name == 'top' else c)


def apron(s, c, legs=4):
    for j in range(3, 12):
        for i in range(1, 7):
            s.at('body', 'front', i, j, shade(c, 1 + s.r.uniform(-0.05, 0.05)))
    for i in (1, 6):
        for j in (0, 1, 2):
            s.at('body', 'front', i, j, shade(c, 0.9))
    for n in ('rleg', 'lleg'):
        for j in range(legs):
            for i in range(4):
                s.at(n, 'front', i, j, shade(c, 1 + s.r.uniform(-0.05, 0.05)))


def fur_collar(s, c=FUR):
    s.band('body', 0, 1, c, layer=True, noise=0.16)
    s.cap('body', c, layer=True)
    for n in ('rarm', 'larm'):
        s.band(n, 0, 1, c, layer=True, noise=0.16)
        s.cap(n, c, layer=True)


def cloak(s, c, clasp=IRON):
    s.band('body', 0, 11, c, layer=True, sides=('back',))
    s.band('body', 0, 11, shade(c, 0.9), layer=True, sides=('left', 'right'))
    for j in range(0, 4):
        s.at('body', 'front', 0, j, c, True)
        s.at('body', 'front', 7, j, c, True)
    s.at('body', 'front', 1, 1, clasp, True)


def tabard(s, a, b, emblem='cross'):
    # накидка стражи в цветах герба поверх кольчуги
    for j in range(0, 12):
        for i in range(1, 7):
            s.at('body', 'front', i, j, a if i < 4 else b)
            s.at('body', 'back', i, j, a if i < 4 else b)
    s.band('body', 8, 8, LEATHER)
    if emblem == 'cross':
        for j in range(2, 7):
            s.at('body', 'front', 3, j, (236, 236, 230))
            s.at('body', 'front', 4, j, (236, 236, 230))
        for i in range(2, 6):
            s.at('body', 'front', i, 3, (236, 236, 230))
    else:
        for i, j in ((3, 2), (4, 2), (2, 3), (5, 3), (2, 4), (5, 4), (3, 5), (4, 5)):
            s.at('body', 'front', i, j, GOLD)


def patches(s, c, n=3):
    for _ in range(n):
        part = s.r.choice(('body', 'rleg', 'lleg'))
        i, j = s.r.randrange(3), 2 + s.r.randrange(5)
        k = shade(c, s.r.choice((0.75, 1.2)))
        for di in (0, 1):
            for dj in (0, 1):
                s.at(part, 'front', i + di, j + dj, k)


def headwear(s, kind, c, c2=None):
    L = True
    if kind == 'fur_hat':
        s.cap('head', c, L)
        s.band('head', 0, 2, c, L, noise=0.18)
    elif kind == 'straw':
        s.cap('head', c, L)
        s.band('head', 0, 1, c, L, noise=0.12)
        s.band('head', 2, 2, shade(c, 0.8), L)
    elif kind == 'coif':
        s.cap('head', c, L)
        s.band('head', 0, 7, c, L, sides=('back',))
        s.band('head', 0, 6, c, L, sides=('left', 'right'))
        s.band('head', 0, 0, c, L, sides=('front',))
        for j in range(1, 7):
            s.at('head', 'front', 0, j, c, L)
            s.at('head', 'front', 7, j, c, L)
    elif kind == 'scarf':
        headwear(s, 'coif', c)
        s.band('head', 1, 1, c2 or shade(c, 0.8), L, sides=('front', 'left', 'right', 'back'))
        s.band('head', 7, 7, c, L, sides=('front',))
    elif kind == 'turban':
        s.cap('head', c, L)
        s.band('head', 0, 2, c, L)
        for i in range(0, 8, 2):
            s.at('head', 'front', i, 1, shade(c, 0.82), L)
            s.at('head', 'back', i, 1, shade(c, 0.82), L)
        s.at('head', 'front', 4, 1, c2 or GOLD, L)
        s.band('head', 3, 7, c, L, sides=('back',))
    elif kind == 'keffiyeh':
        headwear(s, 'coif', c)
        s.band('head', 1, 1, c2 or DARK, L)
    elif kind == 'helmet':
        s.cap('head', c, L)
        s.band('head', 0, 3, c, L)
        s.band('head', 3, 3, shade(c, 0.75), L)
        for j in (4, 5):
            s.at('head', 'front', 3, j, c, L)
        s.band('head', 4, 7, shade(c, 0.9), L, sides=('back',))
    elif kind == 'hood':
        headwear(s, 'coif', c)
        s.band('head', 0, 1, c, L, sides=('front',))
    elif kind == 'mask':
        s.band('head', 5, 7, c, L, sides=('front', 'left', 'right'))
    elif kind == 'crown':
        s.band('head', 0, 1, c, L)
        for i in (0, 2, 5, 7):
            s.at('head', 'front', i, 0, (0, 0, 0, 0), L)
            s.px[s.part('head', L)['front'][0] + i, s.part('head', L)['front'][1]] = (0, 0, 0, 0)
        s.at('head', 'front', 3, 1, c2 or (190, 40, 50), L)
        s.at('head', 'front', 4, 1, c2 or (190, 40, 50), L)
    elif kind == 'circlet':
        s.band('head', 1, 1, c, L)
        s.at('head', 'front', 3, 1, c2 or (60, 120, 200), L)
        s.at('head', 'front', 4, 1, c2 or (60, 120, 200), L)


def mail(s):
    for n in ('rarm', 'larm'):
        s.band(n, 0, 9, IRON, noise=0.14)
        s.cap(n, IRON)
    s.band('body', 0, 11, IRON, noise=0.14)


def strap(s, c=LEATHER):
    for j in range(0, 8):
        s.at('body', 'front', j, j, c)
        s.at('body', 'back', 7 - j, j, c)
    for i in (5, 6, 7):
        for j in (9, 10):
            s.at('body', 'front', i, j, shade(c, 1.2), True)


def stripes(s, a, b):
    for j in range(0, 12):
        s.band('body', j, j, a if j % 2 else b)
        if j < 8:
            for n in ('rarm', 'larm'):
                s.band(n, j, j, a if j % 2 else b)


# один образец: народ, пол, должность и приметы
def make(spec, seed):
    r = random.Random(seed)
    nation, female = spec['nation'], spec.get('female', False)
    s = Skin(seed, female)
    skin = spec.get('skin') or r.choice(SKIN[nation])
    hc = GREY if spec.get('old') else (spec.get('hair') or r.choice(HAIR[nation]))
    eye = spec.get('eye') or r.choice([(70, 110, 170), (90, 140, 90), (96, 64, 40)] if nation != 'desert' else [(60, 40, 26), (40, 30, 24)])
    body(s, skin)
    face(s, skin, hc, eye, female, spec.get('old', False), spec.get('lips'), spec.get('shadow'), spec.get('soot', False), spec.get('scar', False))
    hair(s, hc, spec.get('hairstyle', 'long' if female else 'short'))
    if not female:
        beard(s, shade(hc, 0.92), spec.get('beard', 'none'))
    c = spec['cloth']
    if spec.get('mail'):
        mail(s)
    elif spec.get('stripes'):
        stripes(s, c, spec['stripes'])
    else:
        tunic(s, c, skin, spec.get('sleeve', 8), spec.get('neck', True), spec.get('trim'), spec.get('belt', LEATHER))
    if female and not spec.get('pants'):
        skirt(s, spec.get('legs', shade(c, 0.8)), spec.get('hem'), spec.get('boots', DARK))
    else:
        trousers(s, spec.get('legs', (86, 74, 62)), spec.get('boots', DARK), spec.get('cuff'))
    if spec.get('tabard'):
        tabard(s, *spec['tabard'])
    if spec.get('apron'):
        apron(s, spec['apron'])
    if spec.get('patches'):
        patches(s, c)
    if spec.get('strap'):
        strap(s)
    if spec.get('fur'):
        fur_collar(s, spec['fur'] if isinstance(spec['fur'], tuple) else FUR)
    if spec.get('cloak'):
        cloak(s, spec['cloak'], GOLD if spec.get('trim') == GOLD else IRON)
    if female:
        top = skin if spec.get('neck', True) and not spec.get('fur') and not spec.get('mail') else None
        cc = IRON if spec.get('mail') else c
        if spec.get('tabard'):
            cc = spec['tabard'][0]
        chest(s, spec['apron'] if spec.get('apron') else cc, top)
    for hw in spec.get('head', []):
        headwear(s, *hw)
    return s.im


def preview(im, slim, scale=8):
    aw = 3 if slim else 4
    out = Image.new('RGBA', (2 * 16 + 6, 32), (0, 0, 0, 0))

    def put(box, x, y, flip=False):
        t = im.crop(box)
        if flip:
            t = t.transpose(Image.FLIP_LEFT_RIGHT)
        out.alpha_composite(t, (x, y))

    for ox, side in ((0, 'front'), (22, 'back')):
        b = side == 'back'
        for dv in (0, 1):
            hx = (24 if b else 8) + (32 if dv else 0)
            put((hx, 8, hx + 8, 16), ox + 4, 0)
            by = 36 if dv else 20
            bx = 32 if b else 20
            put((bx, by, bx + 8, by + 12), ox + 4, 8)
            ax = (44 + aw + 4) if b else 44
            put((ax, by, ax + aw, by + 12), ox + (12 if b else 4 - aw), 8)
            lx, ly = (48 if dv else 32), 52
            ax = lx + (4 + aw + 4 if b else 4)
            put((ax, ly, ax + aw, ly + 12), ox + (4 - aw if b else 12), 8)
            lgx = 12 if b else 4
            put((lgx, by, lgx + 4, by + 12), ox + (8 if b else 4), 20)
            lx = (0 if dv else 16) + (12 if b else 4)
            put((lx, 52, lx + 4, 64), ox + (4 if b else 8), 20)
    return out.resize((out.width * scale, out.height * scale), Image.NEAREST)


RED, BLUE, GREEN = (150, 44, 40), (52, 84, 150), (70, 110, 62)
SAMPLES = [
    ('Север: пахарь, деревня', dict(nation='north', cloth=(120, 104, 78), beard='full', patches=True, fur=True, head=[('fur_hat', FUR)], cuff=FUR, legs=(84, 70, 54))),
    ('Север: кузнец', dict(nation='north', cloth=(94, 84, 76), beard='braid', hair=(196, 92, 36), soot=True, apron=(96, 62, 36), sleeve=3, hairstyle='crop')),
    ('Север: сержант стражи', dict(nation='north', mail=True, cloth=IRON, tabard=((40, 70, 120), (220, 220, 214), 'cross'), beard='full', scar=True, fur=True, head=[('helmet', IRON)], legs=(70, 64, 60))),
    ('Север: рыбачка', dict(nation='north', female=True, cloth=(70, 100, 120), hairstyle='braids', hair=(226, 196, 118), fur=True, apron=(200, 196, 180), legs=(74, 62, 54))),
    ('Север: конунг', dict(nation='north', cloth=(120, 30, 34), trim=GOLD, beard='braid', hair=(214, 150, 70), fur=(236, 232, 224), cloak=(60, 30, 80), head=[('crown', GOLD)], legs=(50, 44, 44))),
    ('Север: знахарка, старуха', dict(nation='north', female=True, old=True, cloth=(96, 110, 84), hairstyle='bun', fur=True, strap=True, legs=(80, 74, 60), head=[('hood', (110, 96, 80))])),
    ('Срединные: крестьянка, деревня', dict(nation='mid', female=True, cloth=(150, 120, 80), apron=LINEN, patches=True, hairstyle='bob', legs=(110, 84, 60), head=[('coif', LINEN)])),
    ('Срединные: пекарь', dict(nation='mid', cloth=(214, 206, 190), apron=(240, 238, 230), beard='moustache', sleeve=4, hairstyle='crop', legs=(110, 96, 80), head=[('straw', (240, 238, 230))])),
    ('Срединные: стражник', dict(nation='mid', mail=True, cloth=IRON, tabard=(RED, (232, 196, 70), 'ring'), beard='stubble', head=[('helmet', IRON)], legs=(84, 60, 50))),
    ('Срединные: дворянка, столица', dict(nation='mid', female=True, cloth=(110, 40, 90), trim=GOLD, belt=GOLD, hairstyle='long', lips=(190, 50, 60), shadow=(120, 80, 140), hem=GOLD, legs=(90, 30, 74), head=[('circlet', GOLD)])),
    ('Срединные: король', dict(nation='mid', cloth=BLUE, trim=GOLD, beard='full', fur=(236, 232, 224), cloak=(140, 30, 40), head=[('crown', GOLD, (60, 160, 90))], legs=(44, 50, 84))),
    ('Срединные: жрец', dict(nation='mid', old=True, cloth=(232, 226, 210), trim=GOLD, belt=GOLD, hairstyle='bald', beard='full', neck=False, legs=(214, 208, 190), boots=(120, 90, 60))),
    ('Срединные: шахтёр', dict(nation='mid', cloth=(104, 98, 92), soot=True, beard='stubble', patches=True, strap=True, sleeve=4, legs=(74, 68, 64), head=[('helmet', (124, 96, 60))])),
    ('Срединные: купец, город', dict(nation='mid', cloth=GREEN, trim=GOLD, beard='moustache', cloak=(70, 50, 40), strap=True, legs=(60, 52, 44), head=[('straw', (60, 80, 50))])),
    ('Пустыня: земледелец', dict(nation='desert', cloth=(226, 212, 180), sleeve=3, belt=(170, 60, 40), beard='stubble', legs=(200, 186, 150), boots=(150, 110, 70), head=[('turban', (236, 230, 214), (170, 60, 40))])),
    ('Пустыня: ткачиха', dict(nation='desert', female=True, cloth=(60, 130, 140), belt=(220, 170, 60), hem=(220, 170, 60), lips=(170, 60, 60), shadow=(40, 90, 110), legs=(50, 110, 120), boots=(150, 110, 70), head=[('scarf', (232, 180, 80), (200, 90, 50))])),
    ('Пустыня: страж ворот', dict(nation='desert', mail=True, cloth=IRON, tabard=((30, 110, 100), (236, 226, 190), 'ring'), beard='full', head=[('helmet', (200, 170, 90)), ('turban', (236, 226, 190), (30, 110, 100))], legs=(220, 206, 170), boots=(120, 84, 50))),
    ('Пустыня: султан', dict(nation='desert', cloth=(240, 236, 224), trim=GOLD, belt=(150, 30, 50), beard='full', cloak=(120, 20, 60), head=[('turban', (240, 236, 224), (60, 160, 200)), ('circlet', GOLD, (200, 40, 60))], legs=(230, 226, 210), boots=(170, 40, 50))),
    ('Пустыня: караванщик', dict(nation='desert', cloth=(170, 130, 84), strap=True, beard='moustache', cloak=(120, 90, 60), legs=(140, 110, 76), boots=(100, 70, 44), head=[('keffiyeh', (230, 220, 196), (150, 50, 40))])),
    ('Разбойник (срединные земли)', dict(nation='mid', cloth=(70, 62, 56), patches=True, scar=True, strap=True, sleeve=5, legs=(56, 50, 46), head=[('hood', (56, 60, 50)), ('mask', (40, 40, 44))])),
]


def font(size):
    for p in ('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',):
        if os.path.exists(p):
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


def samples(out):
    os.makedirs(out, exist_ok=True)
    cw, ch, cols = 330, 318, 5
    sheet = Image.new('RGB', (cw * cols, ch * 4), (232, 224, 206))
    d = ImageDraw.Draw(sheet)
    f = font(15)
    for n, (title, spec) in enumerate(SAMPLES):
        im = make(spec, 1000 + n)
        im.save(os.path.join(out, 'sample_%02d.png' % (n + 1)))
        pv = preview(im, spec.get('female', False))
        x, y = (n % cols) * cw, (n // cols) * ch
        sheet.paste(pv, (x + 13, y + 34), pv)
        d.text((x + 10, y + 8), '%d. %s' % (n + 1, title), fill=(50, 40, 30), font=f)
    sheet.save(os.path.join(out, 'samples.png'))


if __name__ == '__main__':
    if len(sys.argv) >= 3 and sys.argv[1] == 'samples':
        samples(sys.argv[2])
    else:
        print('python3 -I make_skins.py samples <папка>')

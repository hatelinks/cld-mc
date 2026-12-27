#!/usr/bin/env python3
# Листы превью библиотеки: по одному на тип здания, в каждом 8 стилей (вид с юго-востока).
#   python3 library/previews.py [папка]
import os, sys
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import os as _o; _o.environ.setdefault('CLD_LIBRARY', _o.path.join(HERE, 'catalog.jsonl')); sys.path.insert(0, _o.path.join(HERE, '..', 'skills', 'minecraft-master-builder', 'scripts')); import library as gen
import render
from PIL import Image, ImageDraw, ImageFont

STYLES = ['med_spruce', 'med_stone', 'nordic', 'japan', 'des_sand', 'des_mud', 'med_spruce+des_sand', 'mediter+des_red']

def font(n):
    for fp in ('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf', '/System/Library/Fonts/Supplemental/Arial.ttf'):
        try:
            return ImageFont.truetype(fp, n)
        except Exception:
            pass
    return ImageFont.load_default()

def thumb(c):
    nb = gen.build(c).normalized()
    size = nb.size()
    s = max(3, min(8, int(300 / (size[0] + size[2]))))
    data = {p: (st, render.color_of(st, nb.nbt.get(p))) for p, st in nb.blocks.items()}
    return render.iso(data, size, 'se', s)

def main():
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, 'previews')
    os.makedirs(out, exist_ok=True)
    cat = gen.catalog()
    f1, f2 = font(16), font(11)
    for tk, t in gen.T.items():
        items = []
        for sk in STYLES:
            cs = [c for c in cat if c['type'] == tk and c['style'] == sk]
            if cs:
                c = max(cs, key=lambda c: (c['size'] == 1, len(c['flags'])))
                items.append((c, thumb(c)))
        cw, ch = 320, 320
        sheet = Image.new('RGB', (cw * 4, ch * 2 + 34), (255, 255, 255))
        d = ImageDraw.Draw(sheet)
        d.text((10, 8), '%s: примеры из библиотеки (вид с юго-востока)' % t['title'].capitalize(), fill=(20, 20, 20), font=f1)
        for i, (c, im) in enumerate(items):
            im.thumbnail((cw - 10, ch - 40))
            x, y = (i % 4) * cw, 34 + (i // 4) * ch
            sheet.paste(im, (x + (cw - im.width) // 2, y + 4))
            d.text((x + 6, y + ch - 32), c['id'] + ' ' + gen.S[c['style']]['title'].replace('гибрид: ', '')[:40], fill=(40, 40, 40), font=f2)
            d.text((x + 6, y + ch - 18), '%dx%d, %d эт., %s' % (c['w'], c['d'], c['floors'], gen.ROOFS[c['roof']]), fill=(90, 90, 90), font=f2)
        p = os.path.join(out, tk + '.png')
        sheet.save(p)
        print(p)

if __name__ == '__main__':
    main()

#!/usr/bin/env python3
# Ресурспак 32x для модов сборки: текстуры модов 16x увеличиваются в 2 раза в духе Faithful 32x.
# Если текстура мода совпадает с ванильной (целиком, кусками или перекраской), берём рисунок Faithful
# и перекрашиваем в цвета мода. Остальное увеличивает свой пиксель-арт апскейл:
# гладкие диагонали как в Scale2x, тонкий контур у предметов, мягкие переходы между близкими цветами.
# Запуск: python3 -I make_pack.py --vanilla client-extra.jar --faithful faithful.zip --out pack.zip jar1 jar2 ...
import argparse, io, json, os, sys, zipfile
import numpy as np
from PIL import Image

SKIP_NS = {'minecraft', 'create', 'realms'}
# у BlockUI (MineColonies, Structurize) картинки интерфейса режутся по пикселям файла, их не трогаем
SKIP_GUI_NS = {'minecolonies', 'structurize', 'blockui', 'domum_ornamentum'}
BI = {'block', 'blocks', 'item', 'items'}
# namespace текстур, которые не совпадают с modId своего мода
EXTRA_NS = {'create_high_seas', 'create_abyss', 'trackwork', 'burnt_additions', 'amendments'}


def rgba(data):
    im = Image.open(io.BytesIO(data))
    return np.asarray(im.convert('RGBA')).copy()


def lum(a):
    return 0.299 * a[..., 0] + 0.587 * a[..., 1] + 0.114 * a[..., 2]


class Vanilla:
    # ванильные 16x и их рисунки из Faithful 32x
    def __init__(self, vjar, fzip):
        v = zipfile.ZipFile(vjar)
        f = zipfile.ZipFile(fzip)
        fn = set(f.namelist())
        src, dst = [], []
        for n in v.namelist():
            p = n.split('/')
            if not n.endswith('.png') or len(p) < 5 or p[:3] != ['assets', 'minecraft', 'textures'] or p[3] not in ('block', 'item'):
                continue
            if n not in fn:
                continue
            a = rgba(v.read(n))
            b = rgba(f.read(n))
            if a.shape[1] != 16 or b.shape[1] != 32 or a.shape[0] % 16 or b.shape[0] != a.shape[0] * 2:
                continue
            # у анимаций берём только первый кадр
            src.append(a[:16])
            dst.append(b[:32])
        self.src = np.array(src)
        self.dst = np.array(dst)
        self.op = self.src[..., 3] > 127
        self.lum = lum(self.src.astype(np.float32))
        self.key = self.src.astype(np.uint32)
        self.key = (self.key[..., 0] << 24) | (self.key[..., 1] << 16) | (self.key[..., 2] << 8) | self.key[..., 3]
        self.gui = learn_gui(v, f, fn)


OFF = [(-1, -1), (-1, 0), (-1, 1), (0, -1), (0, 1), (1, -1), (1, 0), (1, 1)]
SUBS = ((0, 0), (0, 1), (1, 0), (1, 1))


def gui_feats(a):
    # узор 3x3: каждый сосед темнее, такой же или светлее центра
    a = a.astype(np.int16)
    h, w = a.shape[:2]
    P = np.pad(a, ((1, 1), (1, 1), (0, 0)), mode='edge')
    L = lum(P.astype(np.float32)) + (P[..., 3] < 128) * 1000.0
    c = L[1:-1, 1:-1]
    pat = np.zeros((h, w), np.int64)
    nbs = []
    for dy, dx in OFF:
        nb = P[1 + dy:1 + dy + h, 1 + dx:1 + dx + w]
        ln = L[1 + dy:1 + dy + h, 1 + dx:1 + dx + w]
        st = np.where(np.abs(nb - a).sum(-1) == 0, 1, np.where(ln < c, 0, 2))
        pat = pat * 3 + st
        nbs.append(nb)
    nbs.insert(4, a)
    return pat, np.stack(nbs, 0)


def learn_gui(v, f, fn):
    # по парам ванильный интерфейс и интерфейс Faithful учим, какой цвет из 3x3 брать в каждую четверть пикселя
    hist = np.zeros((3 ** 8, 4, 9), np.int64)
    for n in v.namelist():
        if not n.startswith('assets/minecraft/textures/gui/') or not n.endswith('.png') or n not in fn:
            continue
        a = rgba(v.read(n))
        b = rgba(f.read(n)).astype(np.int16)
        if b.shape[0] != 2 * a.shape[0] or b.shape[1] != 2 * a.shape[1]:
            continue
        pat, nb = gui_feats(a)
        for j, (y, x) in enumerate(SUBS):
            dist = np.abs(nb - b[y::2, x::2][None]).sum(-1).astype(np.float32)
            dist[4] -= 0.5
            np.add.at(hist, (pat.ravel(), j, dist.argmin(0).ravel()), 1)
    return np.where(hist.sum(2) >= 3, hist.argmax(2), 4)


def scale_gui(van, a):
    pat, nb = gui_feats(a)
    out = np.zeros((a.shape[0] * 2, a.shape[1] * 2, 4), np.int16)
    for j, (y, x) in enumerate(SUBS):
        out[y::2, x::2] = np.take_along_axis(nb, van.gui[pat][..., j][None, ..., None].repeat(4, -1), 0)[0]
    return out.astype(np.uint8)


def recolor(fd, vs, ms, mask=None):
    # рисунок Faithful fd (32x32) в цветах мода: каждый пиксель Faithful относим к ближайшему цвету
    # ванильного 16x в том же месте (2x2 блок), берём цвет мода там же и переносим яркость Faithful
    out = np.zeros((32, 32, 4), np.float32)
    up_v = vs.repeat(2, 0).repeat(2, 1).astype(np.float32)
    up_m = ms.repeat(2, 0).repeat(2, 1).astype(np.float32)
    lv = lum(up_v) + 8
    lf = lum(fd.astype(np.float32)) + 8
    r = np.clip(lf / lv, 0.55, 1.8)[..., None]
    out[..., :3] = np.clip(up_m[..., :3] * r, 0, 255)
    out[..., 3] = fd[..., 3]
    # где у Faithful пиксель есть, а в 16x на этом месте пусто, берём соседний цвет мода
    hole = (fd[..., 3] > 0) & (up_m[..., 3] < 128)
    if hole.any():
        filled = fill_nearest(ms)
        uf = filled.repeat(2, 0).repeat(2, 1).astype(np.float32)
        out[hole, :3] = uf[hole, :3]
    o = out.round().astype(np.uint8)
    if mask is not None:
        return o, mask.repeat(2, 0).repeat(2, 1)
    return o


def fill_nearest(a):
    # пустые пиксели заполняем цветом ближайшего непрозрачного
    a = a.copy()
    op = a[..., 3] > 127
    if not op.any():
        return a
    ys, xs = np.nonzero(op)
    for y, x in zip(*np.nonzero(~op)):
        k = np.argmin((ys - y) ** 2 + (xs - x) ** 2)
        a[y, x, :3] = a[ys[k], xs[k], :3]
    return a


def match_vanilla(van, m):
    # ищем ванильную текстуру, с которой мод совпадает: целиком, перекраской или кусками
    op = m[..., 3] > 127
    if op.sum() < 8:
        return None
    k = m.astype(np.uint32)
    k = (k[..., 0] << 24) | (k[..., 1] << 16) | (k[..., 2] << 8) | k[..., 3]
    same = (van.key == k) & op
    cnt = same.reshape(len(same), -1).sum(1)
    best = int(cnt.argmax())
    if cnt[best] >= 0.97 * op.sum():
        return ('copy', best, None)
    # перекраска: та же форма, яркость меняется так же
    inter = (van.op & op).reshape(len(van.op), -1).sum(1)
    union = (van.op | op).reshape(len(van.op), -1).sum(1)
    iou = inter / np.maximum(union, 1)
    cand = np.nonzero(iou > 0.97)[0]
    if len(cand):
        lm = lum(m.astype(np.float32))[op]
        if lm.std() > 3:
            vl = van.lum[cand][:, op]
            vl = vl - vl.mean(1, keepdims=True)
            ml = lm - lm.mean()
            corr = (vl * ml).sum(1) / (np.sqrt((vl ** 2).sum(1) * (ml ** 2).sum()) + 1e-6)
            j = int(corr.argmax())
            if corr[j] > 0.93:
                return ('recolor', int(cand[j]), None)
    # куски: пиксели, равные ванильным на тех же местах
    parts = []
    used = np.zeros((16, 16), bool)
    for i in np.argsort(-cnt)[:3]:
        s = same[i] & ~used
        # совпасть должен узор, а не одна заливка: иначе Faithful добавит шум на ровный цвет
        if s.sum() >= 32 and len(np.unique(k[s])) >= 5:
            parts.append((int(i), s))
            used |= s
    if parts:
        return ('parts', None, parts)
    return None


def scale2(a, item):
    # свой апскейл пиксель-арта в 2 раза
    a16 = a.astype(np.int16)
    h, w = a.shape[:2]
    P = np.pad(a16, ((1, 1), (1, 1), (0, 0)), mode='edge')
    B, D, E, F, H = P[:-2, 1:-1], P[1:-1, :-2], P[1:-1, 1:-1], P[1:-1, 2:], P[2:, 1:-1]
    eq = lambda x, y: (np.abs(x - y).sum(-1) <= 12)
    c = ~eq(B, H) & ~eq(D, F)
    e = [np.where((c & eq(D, B))[..., None], D, E), np.where((c & eq(B, F))[..., None], F, E),
         np.where((c & eq(D, H))[..., None], D, E), np.where((c & eq(H, F))[..., None], F, E)]
    out = np.zeros((h * 2, w * 2, 4), np.float32)
    for j, (y, x) in enumerate(((0, 0), (0, 1), (1, 0), (1, 1))):
        out[y::2, x::2] = e[j]
    # мягкие переходы: между близкими по цвету соседями половинка пикселя берёт четверть соседа
    lE = lum(E.astype(np.float32)) + 1
    for nb, sl in ((B, (slice(0, None, 2), slice(None))), (H, (slice(1, None, 2), slice(None))),
                   (D, (slice(None), slice(0, None, 2))), (F, (slice(None), slice(1, None, 2)))):
        ln = lum(nb.astype(np.float32)) + 1
        close = (np.abs(ln - lE) / np.maximum(ln, lE) < 0.22) & (np.abs(nb - E)[..., :3].sum(-1) > 6) \
            & (nb[..., 3] > 127) & (E[..., 3] > 127)
        m = close.repeat(2, 0).repeat(2, 1)
        nbu = nb.repeat(2, 0).repeat(2, 1).astype(np.float32)
        sub = np.zeros_like(m)
        sub[sl] = True
        mm = m & sub
        out[mm, :3] = out[mm, :3] * 0.78 + nbu[mm, :3] * 0.22
    if item:
        thin_outline(a16, out)
    return out.round().clip(0, 255).astype(np.uint8)


def thin_outline(a, out):
    # контур предмета в Faithful тоньше: внутренняя половина тёмного края берёт цвет соседа изнутри
    h, w = a.shape[:2]
    op = a[..., 3] > 127
    L = lum(a.astype(np.float32))
    for y in range(h):
        for x in range(w):
            if not op[y, x]:
                continue
            nbs = [(y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)]
            edge = any(not (0 <= yy < h and 0 <= xx < w) or not op[yy, xx] for yy, xx in nbs)
            if not edge:
                continue
            for (yy, xx), (sy, sx) in zip(nbs, ((0, None), (1, None), (None, 0), (None, 1))):
                if not (0 <= yy < h and 0 <= xx < w) or not op[yy, xx]:
                    continue
                # сосед изнутри должен быть заметно светлее и сам не краем
                if L[yy, xx] < L[y, x] * 1.35 + 10:
                    continue
                inner = all(0 <= y2 < h and 0 <= x2 < w and op[y2, x2]
                            for y2, x2 in ((yy - 1, xx), (yy + 1, xx), (yy, xx - 1), (yy, xx + 1)))
                if not inner:
                    continue
                c = a[yy, xx, :3] * 0.7 + a[y, x, :3] * 0.3
                if sy is not None:
                    out[2 * y + sy, 2 * x:2 * x + 2, :3] = c
                else:
                    out[2 * y:2 * y + 2, 2 * x + sx, :3] = c


def up_frame(van, m, item):
    res = match_vanilla(van, m)
    base = scale2(m, item)
    if res is None:
        return base, 'scale'
    kind, i, parts = res
    if kind in ('copy', 'recolor'):
        return recolor(van.dst[i], van.src[i], m), kind
    for i, s in parts:
        o, mk = recolor(van.dst[i], van.src[i], m, s)
        base[mk] = o[mk]
    return base, 'parts'


def upscale(van, data, cat, item=False):
    a = rgba(data)
    h, w = a.shape[:2]
    if cat == 'bi':
        if w != 16 or h % 16:
            return None, None
        frames, kinds = [], []
        for k in range(h // 16):
            o, kind = up_frame(van, a[k * 16:(k + 1) * 16], item)
            frames.append(o)
            kinds.append(kind)
        out = np.concatenate(frames, 0)
        return out, kinds[0]
    if max(w, h) > 256:
        return None, None
    return scale_gui(van, a), 'gui'


def mod_ids(z, ids):
    # modId из neoforge.mods.toml, в том числе во вложенных jar
    import re
    for n in z.namelist():
        if n.endswith('.jar'):
            try:
                mod_ids(zipfile.ZipFile(io.BytesIO(z.read(n))), ids)
            except zipfile.BadZipFile:
                pass
        elif n.endswith('mods.toml'):
            # только секции [[mods]], в [[dependencies]] тоже есть modId
            for part in z.read(n).decode('utf-8', 'replace').split('[[')[1:]:
                if part.startswith('mods]]'):
                    ids.update(re.findall(r'modId\s*=\s*"([^"]+)"', part))


def walk(z, res, stats, van, only):
    for n in z.namelist():
        if n.endswith('.jar'):
            walk(zipfile.ZipFile(io.BytesIO(z.read(n))), res, stats, van, only)
            continue
        p = n.split('/')
        # createfood кладёт поверх других модов свои текстуры в resourcepacks/<имя>_overrides
        over = False
        if p[0] == 'resourcepacks' and len(p) > 2 and p[1].endswith('_overrides'):
            p = p[2:]
            over = True
        if len(p) < 5 or p[0] != 'assets' or p[2] != 'textures' or not n.endswith(('.png', '.png.mcmeta')):
            continue
        ns = p[1]
        if ns in SKIP_NS or (only and ns not in only):
            continue
        if p[3] in BI:
            cat = 'bi'
        elif p[3] == 'gui' and ns not in SKIP_GUI_NS:
            cat = 'gui'
        else:
            continue
        path = '/'.join(p)
        if path in res and res[path][1] and not over:
            continue
        if n.endswith('.mcmeta'):
            res[path] = (z.read(n), over)
            continue
        try:
            o, kind = upscale(van, z.read(n), cat, p[3] in ('item', 'items'))
        except Exception as e:
            print('пропуск', n, e, file=sys.stderr)
            continue
        if o is None:
            continue
        buf = io.BytesIO()
        Image.fromarray(o, 'RGBA').save(buf, 'PNG')
        res[path] = (buf.getvalue(), over)
        stats.setdefault(ns, {}).setdefault(kind, 0)
        stats[ns][kind] += 1


def fix_mcmeta(data):
    # размер кадра анимации задан в пикселях файла, после увеличения он вдвое больше
    try:
        d = json.loads(data.decode('utf-8-sig'))
    except ValueError:
        return data
    an = d.get('animation') if isinstance(d, dict) else None
    if not isinstance(an, dict) or not ({'width', 'height'} & an.keys()):
        return data
    for k in ('width', 'height'):
        if k in an:
            an[k] *= 2
    return json.dumps(d, indent=2).encode()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--vanilla', required=True)
    ap.add_argument('--faithful', required=True)
    ap.add_argument('--out', required=True)
    ap.add_argument('--only', help='namespace через запятую, если нужны не все')
    ap.add_argument('--version', default='0.1.0')
    ap.add_argument('jars', nargs='+')
    a = ap.parse_args()
    van = Vanilla(a.vanilla, a.faithful)
    print('ванильных пар', len(van.src), file=sys.stderr)
    only = set(a.only.split(',')) if a.only else None
    if only is None:
        # текстуры для модов, которых в сборке нет (совместимость в чужих jar), не берём
        only = set()
        for j in a.jars:
            mod_ids(zipfile.ZipFile(j), only)
        only |= EXTRA_NS
    res, stats = {}, {}
    for j in a.jars:
        walk(zipfile.ZipFile(j), res, stats, van, only)
    # mcmeta нужен только у тех картинок, что попали в пак
    with zipfile.ZipFile(a.out, 'w', zipfile.ZIP_DEFLATED) as out:
        meta = {'pack': {'pack_format': 34, 'description': 'TelipailoCraft: моды в 32x ' + a.version}}
        out.writestr('pack.mcmeta', json.dumps(meta, ensure_ascii=False, indent=2))
        for path, (data, _) in sorted(res.items()):
            if path.endswith('.mcmeta'):
                if path[:-7] not in res:
                    continue
                data = fix_mcmeta(data)
            out.writestr(path, data)
    json.dump(stats, sys.stdout, ensure_ascii=False, indent=1, sort_keys=True)
    print()


if __name__ == '__main__':
    main()

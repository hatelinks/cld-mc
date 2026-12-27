#!/usr/bin/env python3
# Собирает справочные данные скилла из проверяемых источников:
#  - blocks.json и items.json пакета minecraft-data (pc/1.21.1)
#  - jar клиента 1.21.1 (blockstates, модели, текстуры) для цветов превью
#  - jar модов сборки (blockstates, lang) для режима "стиль сборки"
# Запуск (не нужен при обычной работе скилла, только для обновления данных):
#   python3 build_data.py --mcdata <minecraft-data/data/pc/1.21.1> --client <client-extra.jar> \
#       --mods <папка с jar модов> --out ../data
import argparse, io, json, os, re, sys, zipfile

def avg_color(png_bytes):
    from PIL import Image
    try:
        im = Image.open(io.BytesIO(png_bytes)).convert('RGBA')
    except Exception:
        return None
    w, h = im.size
    im = im.crop((0, 0, w, min(h, w)))  # анимированные текстуры: только первый кадр
    im = im.resize((8, 8))
    px = [p for p in (im.get_flattened_data() if hasattr(im, 'get_flattened_data') else im.getdata()) if p[3] > 30]
    if not px:
        return None
    n = len(px)
    r = sum(p[0] for p in px) // n; g = sum(p[1] for p in px) // n; b = sum(p[2] for p in px) // n
    return '#%02x%02x%02x' % (r, g, b), round(n / 64, 2)

class Res:
    # ресурсы из нескольких jar: модели и текстуры ищутся во всех
    def __init__(self, jars):
        self.z = []
        for j in jars:
            try:
                self.z.append(zipfile.ZipFile(j))
            except Exception:
                pass
        self.idx = {}
        for z in self.z:
            for n in z.namelist():
                self.idx.setdefault(n, z)
    def read(self, path):
        z = self.idx.get(path)
        return z.read(path) if z else None
    def json(self, path):
        b = self.read(path)
        if b is None:
            return None
        try:
            return json.loads(b.decode('utf-8', 'replace'))
        except Exception:
            return None

# чужие пространства имён из совместимости, которых в сборке нет
SKIP_NS = {'minecraft', 'dynamictrees', 'vslab_compat'}


def split_id(s, default_ns='minecraft'):
    if ':' in s:
        return s.split(':', 1)
    return default_ns, s

def model_textures(res, model_id, depth=0):
    if depth > 12 or not model_id:
        return {}
    ns, p = split_id(model_id)
    m = res.json('assets/%s/models/%s.json' % (ns, p))
    if not m:
        return {}
    tex = {}
    if 'parent' in m:
        tex.update(model_textures(res, m['parent'], depth + 1))
    tex.update(m.get('textures', {}))
    return tex

def resolve_tex(tex, key, depth=0):
    v = tex.get(key)
    while isinstance(v, str) and v.startswith('#') and depth < 10:
        v = tex.get(v[1:]); depth += 1
    return v

def block_colors(res, ns, name):
    bs = res.json('assets/%s/blockstates/%s.json' % (ns, name))
    model = None
    if bs:
        if 'variants' in bs and bs['variants']:
            v = list(bs['variants'].values())[0]
            if isinstance(v, list):
                v = v[0]
            model = v.get('model')
        elif 'multipart' in bs and bs['multipart']:
            a = bs['multipart'][0].get('apply')
            if isinstance(a, list):
                a = a[0]
            model = a.get('model') if a else None
    tex = model_textures(res, model) if model else {}
    out = {}
    for face, keys in (('top', ('top', 'end', 'up', 'all', 'texture', 'cross', 'particle', 'side')),
                       ('side', ('side', 'all', 'texture', 'north', 'front', 'cross', 'particle', 'top', 'end'))):
        for k in keys:
            t = resolve_tex(tex, k)
            if t:
                tns, tp = split_id(t)
                b = res.read('assets/%s/textures/%s.png' % (tns, tp))
                if b:
                    c = avg_color(b)
                    if c:
                        out[face] = c[0]; out['fill'] = c[1]
                        break
    if not out:
        b = res.read('assets/%s/textures/block/%s.png' % (ns, name))
        if b:
            c = avg_color(b)
            if c:
                out = {'top': c[0], 'side': c[0], 'fill': c[1]}
    return out

def blockstate_props(bs):
    props = {}
    if not bs:
        return props
    if 'variants' in bs:
        for key in bs['variants']:
            if not key:
                continue
            for kv in key.split(','):
                if '=' in kv:
                    k, v = kv.split('=', 1)
                    props.setdefault(k, set()).add(v)
    for part in bs.get('multipart', []):
        w = part.get('when')
        if not w:
            continue
        conds = w.get('OR') or w.get('AND') or [w]
        for c in conds:
            for k, v in c.items():
                props.setdefault(k, set()).update(str(v).split('|'))
    return {k: sorted(v) for k, v in props.items()}

ITEM_RULES = [
    (r'^(.*)_wall_hanging_sign$', r'\1_hanging_sign'),
    (r'^(.*)_wall_sign$', r'\1_sign'),
    (r'^wall_torch$', 'torch'), (r'^soul_wall_torch$', 'soul_torch'),
    (r'^redstone_wall_torch$', 'redstone_torch'),
    (r'^(.*)_wall_banner$', r'\1_banner'),
    (r'^(.*)_wall_skull$', r'\1_skull'), (r'^(.*)_wall_head$', r'\1_head'),
    (r'^(.*)_coral_wall_fan$', r'\1_coral_fan'),
    (r'^water$', 'water_bucket'), (r'^lava$', 'lava_bucket'), (r'^powder_snow$', 'powder_snow_bucket'),
    (r'^redstone_wire$', 'redstone'), (r'^carrots$', 'carrot'), (r'^potatoes$', 'potato'),
    (r'^beetroots$', 'beetroot_seeds'), (r'^cocoa$', 'cocoa_beans'), (r'^tripwire$', 'string'),
    (r'^cave_vines(_plant)?$', 'glow_berries'), (r'^kelp_plant$', 'kelp'),
    (r'^(twisting|weeping)_vines_plant$', r'\1_vines'), (r'^big_dripleaf_stem$', 'big_dripleaf'),
    (r'^sweet_berry_bush$', 'sweet_berries'), (r'^(attached_)?pumpkin_stem$', 'pumpkin_seeds'),
    (r'^(attached_)?melon_stem$', 'melon_seeds'), (r'^tall_seagrass$', 'seagrass'),
    (r'^bamboo_sapling$', 'bamboo'), (r'^(water|lava|powder_snow)_cauldron$', 'cauldron'),
    (r'^torchflower_crop$', 'torchflower_seeds'), (r'^pitcher_crop$', 'pitcher_pod'),
    (r'^frosted_ice$', None), (r'^bubble_column$', None),
]

def item_for(name, items):
    if name in items:
        return name
    m = re.match(r'^potted_(.*)$', name)
    if m:
        inner = {'azalea_bush': 'azalea', 'flowering_azalea_bush': 'flowering_azalea'}.get(m.group(1), m.group(1))
        return 'flower_pot+' + inner
    m = re.match(r'^(.*_)?candle_cake$', name)
    if m:
        return 'cake+' + (m.group(1) or '') + 'candle'
    for pat, rep in ITEM_RULES:
        if re.match(pat, name):
            return re.sub(pat, rep, name) if rep else None
    return None

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--mcdata', required=True)
    ap.add_argument('--client', required=True)
    ap.add_argument('--mods', default=None)
    ap.add_argument('--out', required=True)
    # список блоков остальных модов сборки (только имена), если их jar нет под рукой
    ap.add_argument('--names', default=None)
    a = ap.parse_args()
    blocks = json.load(open(os.path.join(a.mcdata, 'blocks.json')))
    items = {x['name'] for x in json.load(open(os.path.join(a.mcdata, 'items.json')))}
    res = Res([a.client])
    lang = json.loads(res.read('assets/minecraft/lang/en_us.json'))
    out = {}
    gravity = {'sand', 'red_sand', 'gravel', 'suspicious_sand', 'suspicious_gravel', 'anvil', 'chipped_anvil',
               'damaged_anvil', 'dragon_egg', 'pointed_dripstone', 'scaffolding'}
    gravity |= {c + '_concrete_powder' for c in ['white', 'orange', 'magenta', 'light_blue', 'yellow', 'lime', 'pink',
                'gray', 'light_gray', 'cyan', 'purple', 'blue', 'brown', 'green', 'red', 'black']}
    for b in blocks:
        n = b['name']
        st = {}
        default = {}
        for s in b['states']:
            if s['type'] == 'bool':
                vals = ['true', 'false']
            elif s['type'] == 'int':
                vals = [str(v) for v in s['values']] if 'values' in s else [str(i) for i in range(s['num_values'])]
            else:
                vals = s['values']
            st[s['name']] = vals
        # значения по умолчанию: разбор defaultState по номеру состояния
        if b['states']:
            idx = b['defaultState'] - b['minStateId']
            for s in reversed(b['states']):
                vals = st[s['name']]
                default[s['name']] = vals[idx % len(vals)]
                idx //= len(vals)
        e = {'name': lang.get('block.minecraft.' + n, b['displayName'])}
        if st: e['states'] = st; e['default'] = default
        if b['emitLight']: e['light'] = b['emitLight']
        if b['transparent']: e['transparent'] = True
        if b['boundingBox'] != 'block': e['shape'] = b['boundingBox']
        if n in gravity: e['gravity'] = True
        it = item_for(n, items)
        if it != n: e['item'] = it
        c = block_colors(res, 'minecraft', n)
        if c: e['color'] = c
        out[n] = e
    os.makedirs(a.out, exist_ok=True)
    json.dump({'version': '1.21.1', 'data_version': 3955, 'source': 'minecraft-data pc/1.21.1 + client jar 1.21.1',
               'blocks': out}, open(os.path.join(a.out, 'blocks_vanilla.json'), 'w'), separators=(',', ':'), sort_keys=True)
    print('vanilla', len(out))
    if a.mods:
        jars = [os.path.join(a.mods, f) for f in sorted(os.listdir(a.mods)) if f.endswith('.jar')]
        mres = Res(jars + [a.client])
        mods = {}
        for j in jars:
            try:
                z = zipfile.ZipFile(j)
            except Exception:
                continue
            for n in z.namelist():
                m = re.match(r'assets/([a-z0-9_.-]+)/blockstates/([a-z0-9_/.-]+)\.json$', n)
                if not m or m.group(1) in SKIP_NS:
                    continue
                ns, name = m.group(1), m.group(2)
                try:
                    bs = json.loads(z.read(n).decode('utf-8', 'replace'))
                except Exception:
                    bs = None
                mod = mods.setdefault(ns, {'jar': os.path.basename(j), 'blocks': {}})
                e = {}
                p = blockstate_props(bs)
                if p: e['states'] = p
                for lg in ('en_us', 'ru_ru'):
                    l = mres.json('assets/%s/lang/%s.json' % (ns, lg)) or {}
                    t = l.get('block.%s.%s' % (ns, name))
                    if t: e[lg] = t
                c = block_colors(mres, ns, name)
                if c: e['color'] = c
                mod['blocks'][name] = e
        if a.names:
            for ns, v in json.load(open(a.names)).items():
                if ns in mods or ns in SKIP_NS:
                    continue
                bl = {}
                for n in v.get('blocks', []):
                    e = {}
                    for lg in ('en_us', 'ru_ru'):
                        t = (v.get(lg) or {}).get('block.%s.%s' % (ns, n))
                        if t: e[lg] = t
                    bl[n] = e
                mods[ns] = {'jar': v.get('jar', ''), 'blocks': bl, 'names_only': True}
        json.dump({'version': '1.21.1', 'source': 'blockstates и lang из jar модов сборки', 'mods': mods},
                  open(os.path.join(a.out, 'blocks_pack.json'), 'w'), separators=(',', ':'), sort_keys=True, ensure_ascii=False)
        print('mods', len(mods), sum(len(m['blocks']) for m in mods.values()))

if __name__ == '__main__':
    main()

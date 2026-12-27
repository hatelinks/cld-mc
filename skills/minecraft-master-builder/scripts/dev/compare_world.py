# сверка блоков мира с .nbt после /place template (для server_test.sh)
#   compare_world.py <мир> a.nbt b.nbt -- a:0:0 b:48:0     (низ постройки на y=-60)
import os, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', '..', '..', 'qa', 'bench'))
import regionlib
from mcb import load, parse_state, state_str

world = sys.argv[1]
i = sys.argv.index('--')
nbts, places = sys.argv[2:i], sys.argv[i + 1:]
cache = {}

def indices(bs):
    pal = bs.get('palette', []); d = bs.get('data')
    if not d:
        return None
    bits = max(4, (len(pal) - 1).bit_length()); per = 64 // bits; mask = (1 << bits) - 1
    return [((d[i // per] & 0xFFFFFFFFFFFFFFFF) >> ((i % per) * bits)) & mask for i in range(4096)]

def block_at(x, y, z):
    cx, cz = x >> 4, z >> 4
    if (cx, cz) not in cache:
        c = regionlib.chunk(world, cx, cz)
        secs = {}
        bes = {}
        if c:
            for s in c.get('sections', []):
                if 'block_states' in s:
                    secs[s['Y']] = (s['block_states'].get('palette', []), indices(s['block_states']))
            for be in c.get('block_entities', []):
                bes[(be['x'], be['y'], be['z'])] = be
        cache[(cx, cz)] = (secs, bes)
    secs, bes = cache[(cx, cz)]
    sy = y >> 4
    if sy not in secs:
        return None, None
    pal, data = secs[sy]
    idx = 0 if data is None else data[((y & 15) * 16 + (z & 15)) * 16 + (x & 15)]
    p = pal[idx]
    st = state_str(p['Name'], {k: str(v) for k, v in p.get('Properties', {}).items()})
    return st, bes.get((x, y, z))

total_bad = 0
for nb, pl in zip(nbts, places):
    name, x0, z0 = pl.split(':'); x0, z0 = int(x0), int(z0)
    b = load(nb).normalized()
    bad, n, te_ok, te_n = [], 0, 0, 0
    for (x, y, z), s in b.blocks.items():
        n += 1
        w, be = block_at(x0 + x, -60 + y, z0 + z)
        if w is None:
            bad.append(((x, y, z), s, 'чанк не сохранён')); continue
        wn, wp = parse_state(w); sn, sp = parse_state(s)
        # свойства, которых нет в файле, игра ставит по умолчанию сама
        if wn != sn or any(wp.get(k) != v for k, v in sp.items()):
            bad.append(((x, y, z), s, w))
        t = b.nbt.get((x, y, z))
        if t and 'textureData' in t:
            te_n += 1
            if be and be.get('textureData') == t['textureData']:
                te_ok += 1
    total_bad += len(bad)
    print('%s: блоков %d, совпало %d, расхождений %d; материалы DO в мире %d из %d' % (name, n, n - len(bad), len(bad), te_ok, te_n))
    for d in (bad if os.environ.get("ALLDIFF") else bad[:12]):
        print('   ', d)
sys.exit(1 if total_bad else 0)

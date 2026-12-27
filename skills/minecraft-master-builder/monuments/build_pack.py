# Сборка датапака памятников для мира: целые шаблоны и руины всех памятников с сундуками добычи.
#   python3 build_pack.py SRC OUT
# SRC: папка с готовыми .nbt памятников (из examples/*/out или /mnt/project-files/skills/monuments)
# OUT: папка, куда лягут cld_monuments.zip, monuments.json и превью руин
# Шаблоны в датапаке: data/mmb/structure/<имя>.nbt и <имя>_ruin.nbt, добыча: data/mmb/loot_table/chests/...
import json, os, sys, zipfile
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..', 'scripts'))
sys.path.insert(0, HERE)
import mcb, ruin, loot

# имя шаблона, народ, климат руин, доля обрушения, сторона обвала
MONUMENTS = [
    ('notre_dame_de_paris', 'middle', 'temperate', 0.40, 'east'),
    ('bodiam_castle', 'middle', 'temperate', 0.45, 'south'),
    ('colosseum', 'middle', 'temperate', 0.42, 'south'),
    ('djenne_mosque', 'desert', 'desert', 0.40, 'west'),
    ('alhambra', 'desert', 'desert', 0.40, 'north'),
    ('stave_church', 'north', 'north', 0.40, 'west'),
]
TREASURE = {'intact': 3, 'ruin': 2}

def spread(points, k):
    # k сундуков подальше друг от друга, начиная с самого низкого и дальнего от края
    if not points:
        return []
    pts = sorted(points, key=lambda p: (p[1], p[0], p[2]))
    pick = [pts[len(pts) // 2]]
    while len(pick) < min(k, len(pts)):
        best = max(pts, key=lambda p: min((p[0] - q[0]) ** 2 + (p[1] - q[1]) ** 2 + (p[2] - q[2]) ** 2 for q in pick))
        pick.append(best)
    return pick

def apply_loot(b, nation, k):
    chests = [p for p, s in b.blocks.items() if mcb.parse_state(s)[0] in ('minecraft:chest', 'minecraft:trapped_chest')]
    barrels = [p for p, s in b.blocks.items() if mcb.parse_state(s)[0] == 'minecraft:barrel']
    if len(chests) < k:
        # мало сундуков: часть бочек становится сундуками с наградой
        for p in spread(barrels, k - len(chests)):
            b.blocks[p] = 'minecraft:chest[facing=north,type=single,waterlogged=false]'
            barrels.remove(p); chests.append(p)
    best = set(spread(chests, k))
    for p in chests:
        t = 'monument_%s' % nation if p in best else 'monument_supplies'
        b.nbt[p] = {'id': 'minecraft:chest', 'LootTable': 'mmb:chests/' + t}
    for p in barrels:
        b.nbt[p] = {'id': 'minecraft:barrel', 'LootTable': 'mmb:chests/monument_supplies'}
    return len(best), len(chests) + len(barrels)

def main():
    src, out = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True)
    tmp = os.path.join(out, 'nbt')
    os.makedirs(tmp, exist_ok=True)
    manifest = []
    for name, nation, climate, frac, side in MONUMENTS:
        path = os.path.join(src, name + '.nbt')
        if not os.path.exists(path):
            print('нет шаблона', path); continue
        for variant in ('intact', 'ruin'):
            b = mcb.load(path)
            tname = name if variant == 'intact' else name + '_ruin'
            b.name = tname
            if variant == 'ruin':
                ruin.ruin(b, frac, seed=sum(map(ord, name)), climate=climate, side=side)
            t, c = apply_loot(b, nation, TREASURE[variant])
            b.save_nbt(os.path.join(tmp, tname + '.nbt'))
            if variant == 'ruin':
                import render
                render.render(b, os.path.join(out, tname + '.png'))
            sx, sy, sz = b.size()
            manifest.append({'template': 'mmb:' + tname, 'monument': name, 'nation': nation, 'variant': variant,
                             'size': [sx, sy, sz], 'ground_y': ruin.ground_level(b) - b.bounds()[0][1],
                             'treasure_chests': t, 'containers': c})
            print(tname, (sx, sy, sz), 'сундуков с наградой', t, 'всего', c)
    zp = os.path.join(out, 'cld_monuments.zip')
    with zipfile.ZipFile(zp, 'w', zipfile.ZIP_DEFLATED) as z:
        z.writestr('pack.mcmeta', json.dumps({'pack': {'pack_format': 48,
                   'description': 'Памятники cld-mc: /place template mmb:<имя> и mmb:<имя>_ruin'}}, ensure_ascii=False))
        for f in sorted(os.listdir(tmp)):
            z.write(os.path.join(tmp, f), 'data/mmb/structure/' + f)
        for k, v in loot.all_tables().items():
            z.writestr('data/mmb/loot_table/%s.json' % k, json.dumps(v, ensure_ascii=False, indent=1))
    json.dump(manifest, open(os.path.join(out, 'monuments.json'), 'w'), ensure_ascii=False, indent=1)
    print(zp)

if __name__ == '__main__':
    main()

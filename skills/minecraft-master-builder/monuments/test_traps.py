# Проверка ловушек на сервере без игрока: все механизмы с плитой и все спуски со стрелами в одном шаблоне,
# потом команды: зомби на спуск (или предмет, или блок редстоуна), через 2 с проверка результата.
#   python3 test_traps.py OUT_DIR [nation]   пишет traps_test.nbt, traps_test_datapack.zip и extra.txt с командами
import os, sys
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..', 'scripts'))
sys.path.insert(0, HERE)
import mcb, traps

STEP = 15
Y0 = -60          # куда ставится низ шаблона
YMIN = -4         # низ куска в его координатах

def cases():
    c = [('plate', p) for p in traps.PAYLOADS]
    c += [(t, 'arrows') for t in traps.TRIGGERS if t not in ('plate', 'button', 'lever')]
    only = os.environ.get('ONLY')
    if only:
        c = [x for x in c if '%s:%s' % x in only.split(',') or x[1] in only.split(',')]
    return c

def main():
    out = sys.argv[1]
    nation = sys.argv[2] if len(sys.argv) > 2 else 'middle'
    os.makedirs(out, exist_ok=True)
    b = mcb.Build('traps_test')
    cmds, checks = [], []
    cols = 8
    for i, (t, p) in enumerate(cases()):
        ox, oz = (i % cols) * STEP, (i // cols) * STEP
        traps.build(b, ox, 0, oz, nation, t, p)
        W = lambda x, y, z: '%d %d %d' % (ox + x, Y0 + (y - YMIN), oz + z)
        Wc = lambda x, y, z: '%.1f %d %.1f' % (ox + x + 0.5, Y0 + (y - YMIN), oz + z + 0.5)
        mob = 'summon minecraft:zombie %s {Invulnerable:1b,PersistenceRequired:1b,Silent:1b,IsBaby:0b,active_effects:[{id:"minecraft:slowness",amplifier:9b,duration:2000,show_particles:0b}]}' % Wc(6, 4, traps.ZT)
        if t == 'sculk':
            act = 'summon minecraft:item %s {Item:{id:"minecraft:stone",count:1}}' % Wc(6, 6, traps.ZT)
        elif t == 'chest':
            act = 'setblock %s minecraft:redstone_block' % W(4, 3, traps.ZT)
        elif t == 'plate' and p != 'arrows':
            # механизмы проверяем ровным сигналом: блок редстоуна вместо провода под плитой
            act = 'setblock %s minecraft:redstone_block' % W(6, 2, traps.ZT)
        else:
            act = mob
        if p in ('arrows', 'poison', 'slow', 'weak', 'harm', 'spectral', 'fire'):
            chk = 'execute if block %s minecraft:dispenser{Items:[{count:63}]}' % W(4, 5, 5)
        elif p == 'bombs':
            chk = 'execute if block %s minecraft:dispenser{Items:[{count:15}]}' % W(4, 5, 5)
        elif p.startswith('splash') or p == 'lingering':
            chk = 'execute unless data block %s Items[8]' % W(4, 5, 5)
        elif p == 'lava_rain':
            chk = 'execute if block %s minecraft:lava' % W(5, 7, 6)
        elif p == 'flood':
            chk = 'execute if block %s minecraft:water' % W(6, 7, 5)
        elif p in ('arrow_rain',):
            chk = 'execute if block %s minecraft:dispenser{Items:[{count:63}]}' % W(5, 8, 5)
        elif p == 'fire_rain':
            chk = 'execute if block %s minecraft:dispenser{Items:[{count:63}]}' % W(5, 8, 5)
        elif p.startswith('pit'):
            chk = 'execute if block %s minecraft:iron_trapdoor[open=true]' % W(6, 3, 7)
        elif p in ('anvils', 'burial', 'stalactites'):
            chk = 'execute if block %s minecraft:air' % (W(5, 9, 6) if p != 'stalactites' else W(5, 7, 6))
        else:
            chk = 'execute if data block %s LastExecution' % W(2, 5, traps.ZT)
        cmds.append((t, p, act, chk))
    traps.wire_shapes(b)
    b.save_all(os.path.join(out, 'traps_test'), formats=('nbt', 'datapack'))
    sx, sy, sz = b.size()
    with open(os.path.join(out, 'extra.txt'), 'w') as f:
        for t, p, act, chk in cmds:
            f.write('say CASE %s %s\n%s\n%s\n%s\n' % (t, p, chk, act, chk))
            for extra in os.environ.get('PROBE', '').split('|'):
                if extra:
                    f.write(extra + '\n')
    print(len(cmds), 'случаев, размер', (sx, sy, sz))

if __name__ == '__main__':
    main()

#!/usr/bin/env python3
# Доводка форм, как их выставляет игра при ручной установке: углы ступеней,
# соединения заборов, стен, панелей и решёток. Структурный файл хранит состояние
# как есть, поэтому без доводки углы крыши и заборы в файле будут "прямыми".
from mcb import parse_state, state_str, DIRS, OPP, vanilla, pack

HORIZ = ['north', 'east', 'south', 'west']
CCW = {'north': 'west', 'west': 'south', 'south': 'east', 'east': 'north'}

def _axis(d):
    return 'x' if d in ('east', 'west') else 'z'

def _info(name):
    if name.startswith('minecraft:'):
        return vanilla().get(name[10:], {})
    ns, n = name.split(':', 1)
    return pack().get(ns, {}).get('blocks', {}).get(n, {})

def is_full(name):
    # полный непрозрачный куб: к нему цепляются заборы и стены
    if not name or name == 'minecraft:air':
        return False
    i = _info(name)
    if not i:
        return False
    if name.startswith('minecraft:'):
        short = name[10:]
        # исключения игры: к ним заборы, стены и панели не цепляются
        if short in ('pumpkin', 'carved_pumpkin', 'jack_o_lantern', 'melon', 'barrier') or short.endswith('shulker_box'):
            return False
        glass = short == 'glass' or short == 'tinted_glass' or short.endswith('_stained_glass')
        if i.get('shape') not in (None, 'block') or (i.get('transparent') and not glass):
            return False
        if short in ('heavy_core', 'conduit', 'bell', 'lectern', 'enchanting_table', 'stonecutter', 'grindstone'):
            return False
        if any(k in short for k in ('slab', 'stairs', 'fence', 'wall', 'pane', 'bars', 'door', 'leaves',
                                    'carpet', 'trapdoor', 'chest', 'bed', 'lantern', 'chain', 'pot')):
            return False
        return True
    return False

def _stairs(s):
    if not s:
        return None
    n, p = parse_state(s)
    if n.endswith('_stairs') or n.endswith('stair') or n in ('domum_ornamentum:shingle', 'domum_ornamentum:shingle_flat',
                                                                'domum_ornamentum:shingle_flat_lower'):
        if 'facing' in p and 'half' in p:
            return p
    return None

def stair_shape(b, pos):
    s = b.blocks.get(pos)
    p = _stairs(s)
    if not p:
        return None
    f = p['facing']; half = p['half']
    def at(d):
        dx, dy, dz = DIRS[d]
        return _stairs(b.blocks.get((pos[0] + dx, pos[1] + dy, pos[2] + dz)))
    def can_take(face):
        o = at(face)
        return o is None or o['facing'] != f or o['half'] != half
    behind = at(f)
    if behind and behind['half'] == half:
        d1 = behind['facing']
        if _axis(d1) != _axis(f) and can_take(OPP[d1]):
            return 'outer_left' if d1 == CCW[f] else 'outer_right'
    front = at(OPP[f])
    if front and front['half'] == half:
        d2 = front['facing']
        if _axis(d2) != _axis(f) and can_take(d2):
            return 'inner_left' if d2 == CCW[f] else 'inner_right'
    return 'straight'

def _kind(name):
    if not name:
        return None
    short = name.split(':', 1)[1]
    if short.endswith('_fence_gate') or short == 'vanilla_fence_gate_compat':
        return 'gate'
    if short.endswith('_fence') or short == 'vanilla_fence_compat':
        return 'nether_fence' if short == 'nether_brick_fence' else 'fence'
    if short.endswith('_wall') and not short.endswith(('_wall_sign', '_wall_banner', '_wall_torch', '_wall_head',
                                                        '_wall_skull', '_wall_fan', '_wall_hanging_sign')) \
            or short == 'vanilla_wall_compat':
        return 'wall'
    if short.endswith('_pane') or short in ('iron_bars', 'glass_pane') or short.endswith('_bars'):
        return 'pane'
    return None

def connections(b, pos):
    s = b.blocks.get(pos)
    if not s:
        return None
    name, p = parse_state(s)
    k = _kind(name)
    if k not in ('fence', 'nether_fence', 'wall', 'pane'):
        return None
    if not all(d in p for d in HORIZ):
        return None
    new = dict(p)
    conn = {}
    for d in HORIZ:
        dx, _, dz = DIRS[d]
        o = b.blocks.get((pos[0] + dx, pos[1], pos[2] + dz))
        on, op = parse_state(o) if o else (None, {})
        ok = _kind(on)
        c = False
        if is_full(on):
            c = True
        elif k != 'pane' and _stairs(o) and op.get('facing') == OPP[d]:
            # у ступени полная задняя грань со стороны facing, к ней забор и стена цепляются
            c = True
        elif k in ('fence', 'nether_fence') and ok == k:
            c = True
        elif k == 'wall' and ok in ('wall', 'pane'):
            c = True
        elif k == 'pane' and ok in ('pane', 'wall'):
            c = True
        elif ok == 'gate' and k in ('fence', 'nether_fence', 'wall') and 'facing' in op and _axis(op['facing']) != _axis(d):
            c = True
        conn[d] = c
    if k == 'wall':
        above = b.blocks.get((pos[0], pos[1] + 1, pos[2]))
        an, ap = parse_state(above) if above else (None, {})
        # высокая сторона, если низ блока сверху закрывает её: полный блок, нижняя или двойная плита, нижняя ступень, стена
        tall = is_full(an) or _kind(an) == 'wall' or (an or '').endswith('_slab') and ap.get('type') in ('bottom', 'double') \
            or (an or '').endswith('_stairs') and ap.get('half') == 'bottom'
        for d in HORIZ:
            new[d] = ('tall' if tall else 'low') if conn[d] else 'none'
        straight = (conn['north'] and conn['south'] and not conn['east'] and not conn['west']) or \
                   (conn['east'] and conn['west'] and not conn['north'] and not conn['south'])
        new['up'] = 'false' if straight and _kind(an) != 'wall' else 'true'
    else:
        for d in HORIZ:
            new[d] = 'true' if conn[d] else 'false'
    return state_str(name, new)

def leaf_distance(b):
    # distance листвы как посчитает игра: шаги до ближайшего бревна, не больше 7
    from collections import deque
    leaves = {p for p, s in b.blocks.items() if parse_state(s)[0].endswith(('_leaves', ':leaves')) and 'distance' in parse_state(s)[1]}
    if not leaves:
        return 0
    logs = [p for p, s in b.blocks.items() if parse_state(s)[0].endswith(('_log', '_wood', '_stem', '_hyphae'))]
    dist = {}
    q = deque()
    for p in logs:
        dist[p] = 0; q.append(p)
    while q:
        p = q.popleft()
        if dist[p] >= 7:
            continue
        for dx, dy, dz in DIRS.values():
            n = (p[0] + dx, p[1] + dy, p[2] + dz)
            if n in leaves and n not in dist:
                dist[n] = dist[p] + 1; q.append(n)
    fixed = 0
    for p in leaves:
        n, pr = parse_state(b.blocks[p])
        d = str(min(dist.get(p, 7), 7))
        if pr['distance'] != d:
            pr['distance'] = d; b.blocks[p] = state_str(n, pr); fixed += 1
    return fixed

def finalize(b):
    # возвращает число исправленных блоков
    fixed = leaf_distance(b)
    for pos in list(b.blocks):
        s = b.blocks[pos]
        n, p = parse_state(s)
        if _stairs(s) and 'shape' in p and not p.get('_keep'):
            sh = stair_shape(b, pos)
            if sh and sh != p['shape']:
                p['shape'] = sh
                b.blocks[pos] = state_str(n, p); fixed += 1
    for pos in list(b.blocks):
        ns = connections(b, pos)
        if ns and ns != b.blocks[pos]:
            b.blocks[pos] = ns; fixed += 1
    return fixed

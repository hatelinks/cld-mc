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
        elif _stairs(o) and op.get('facing') == OPP[d]:
            # у ступени полная задняя грань со стороны facing, к ней цепляются забор, стена и панель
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
            # стена сверху закрывает только те стороны, куда сама соединена; столбик без сторон их не закрывает
            td = (ap.get(d, 'none') != 'none') if _kind(an) == 'wall' else tall
            new[d] = ('tall' if td else 'low') if conn[d] else 'none'
        # столбик как в игре: одиночная или несимметричная стена со столбиком; прямая и крест без него,
        # если хоть одна пара противоположных сторон высокая или сверху ничего не держится на столбике
        if _kind(an) == 'wall' and ap.get('up', 'true') == 'true':
            up = True
        elif conn['north'] != conn['south'] or conn['east'] != conn['west'] or not any(conn.values()):
            up = True
        elif (new['north'] == 'tall' and new['south'] == 'tall') or (new['east'] == 'tall' and new['west'] == 'tall'):
            up = False
        else:
            ash = (an or '').split(':')[-1]
            # тег wall_post_override (факелы, таблички, флаги, плиты) или блок сверху стоит на центре: громоотвод,
            # цепь, забор, панель, фонарь, свеча, горшок
            up = any(t in ash for t in ('torch', 'sign', 'banner', 'pressure_plate', 'lantern', 'skull', 'head', '_rod',
                                        'chain', 'fence', 'pane', 'bars', 'candle', 'pot')) or tall
        new['up'] = 'true' if up else 'false'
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
    # сверху вниз: столбик стены зависит от стены над ней
    for pos in sorted(b.blocks, key=lambda p: -p[1]):
        ns = connections(b, pos)
        if ns and ns != b.blocks[pos]:
            b.blocks[pos] = ns; fixed += 1
    for pos in list(b.blocks):
        n, p = parse_state(b.blocks[pos])
        if n == 'minecraft:note_block':
            inst = note_instrument(b.blocks.get((pos[0], pos[1] - 1, pos[2])))
            if p.get('instrument') != inst:
                p['instrument'] = inst; b.blocks[pos] = state_str(n, p); fixed += 1
    # тропинка и пашня под твёрдым блоком в игре сразу становятся землёй (твёрдый: высота от целого блока или объём от 0.73, забор и стена тоже)
    soft = ('lantern', 'torch', 'carpet', 'grass', 'fern', 'sapling', 'rail', 'pressure_plate', 'button', 'candle',
            'sign', 'banner', 'vine', 'snow', 'petals', 'mushroom', 'tulip', 'poppy', 'dandelion', 'flower', 'bush', 'wheat',
            'carrots', 'potatoes', 'beetroots', 'chain', 'campfire', 'ladder', 'cobweb')
    for pos in list(b.blocks):
        n = parse_state(b.blocks[pos])[0]
        if n in ('minecraft:dirt_path', 'minecraft:farmland'):
            up = b.blocks.get((pos[0], pos[1] + 1, pos[2]))
            un = parse_state(up)[0].split(':')[-1] if up else 'air'
            if un != 'air' and not any(k in un for k in soft):
                b.blocks[pos] = 'minecraft:dirt'; fixed += 1
    return fixed

def note_instrument(below):
    # звук нотного блока задаёт блок под ним, игра пересчитывает его при постановке
    n = parse_state(below)[0].split(':')[-1] if below else 'air'
    table = (('gold_block', 'bell'), ('clay', 'flute'), ('packed_ice', 'chime'), ('bone_block', 'xylophone'),
             ('iron_block', 'iron_xylophone'), ('soul_sand', 'cow_bell'), ('pumpkin', 'didgeridoo'),
             ('emerald_block', 'bit'), ('hay_block', 'banjo'), ('glowstone', 'pling'))
    for k, v in table:
        if n == k:
            return v
    if n.endswith('_wool'):
        return 'guitar'
    if any(k in n for k in ('planks', '_log', '_wood', 'bookshelf', 'chest', 'barrel', 'note_block', 'crafting_table',
                            'stem', 'hyphae', 'bamboo_block', 'jukebox', 'lectern')):
        return 'bass'
    if any(k in n for k in ('glass', 'sea_lantern', 'beacon')):
        return 'hat'
    if n in ('sand', 'red_sand', 'gravel', 'concrete_powder') or n.endswith('concrete_powder') or n == 'suspicious_sand':
        return 'snare'
    if n in ('air', 'cave_air') or any(k in n for k in ('dirt', 'grass', 'wool', 'carpet', 'leaves', 'slab', 'stairs')):
        return 'harp'
    return 'basedrum'

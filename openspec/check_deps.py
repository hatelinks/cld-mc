#!/usr/bin/env python3
# Проверка правил зависимостей tcw и cld_far из openspec/specs (*-architecture, tcw-far-contract).
# Запуск из корня репозитория: python3 -I openspec/check_deps.py [--base origin/main]
# Ошибки (код выхода 1): нарушены правила слоёв. Предупреждения (--base): связанные файлы, версия, карта кода.
import json
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

SRC = {
    'tcw': 'tcw/src/main/java',
    'far': 'far/src/main/java',
}
TOOLS = ['tcw/tools', 'far/tools']

# Пакеты, которые грузятся только на клиенте
CLIENT_PKGS = ('dev.cld.tcw.client', 'dev.cld.tcw.mixin.client', 'dev.cld.tcw.mixin.cirrus', 'dev.cld.far.client')
# Классы игры, которых нет на выделенном сервере
CLIENT_GAME = ('net.minecraft.client', 'com.mojang.blaze3d')
# Что cld_far может брать из tcw кроме пакета gen
FAR_TCW_API = ('dev.cld.tcw.Worlds',)

REF = re.compile(r'\b((?:dev\.cld|net\.minecraft|com\.mojang|net\.neoforged|org\.spongepowered|org\.lwjgl|org\.joml|org\.slf4j|org\.apache|it\.unimi|javax?)(?:\.\w+)+)')


def strip(code):
    # убираем комментарии и строки, чтобы не ловить пакеты из текста
    code = re.sub(r'/\*.*?\*/', ' ', code, flags=re.S)
    code = re.sub(r'"(?:\\.|[^"\\])*"', '""', code)
    return re.sub(r'//[^\n]*', '', code)


def java_files(base):
    for d, _, files in os.walk(os.path.join(ROOT, base)):
        for f in sorted(files):
            if f.endswith('.java'):
                yield os.path.join(d, f)


def package(path):
    m = re.search(r'^\s*package\s+([\w.]+)\s*;', open(path, encoding='utf-8').read(), re.M)
    return m.group(1) if m else ''


def refs(path):
    code = strip(open(path, encoding='utf-8').read())
    out = []
    for i, line in enumerate(code.split('\n'), 1):
        if line.lstrip().startswith('package '):
            continue
        imp = line.lstrip().startswith('import ')
        for m in REF.finditer(line):
            out.append((i, m.group(1), imp))
    return out, code


def under(name, prefixes):
    return any(name == p or name.startswith(p + '.') for p in prefixes)


errors = []
warnings = []


def err(path, line, rule, msg):
    errors.append(f'{os.path.relpath(path, ROOT)}:{line}: [{rule}] {msg}')


def check_layers():
    for mod, base in SRC.items():
        for path in java_files(base):
            pkg = package(path)
            client = under(pkg, CLIENT_PKGS)
            found, code = refs(path)
            for line, name, imp in found:
                if pkg == 'dev.cld.tcw.gen' or under(pkg, ('dev.cld.tcw.gen',)):
                    if not under(name, ('java', 'dev.cld.tcw.gen')):
                        err(path, line, 'tcw-gen-pure', f'пакет gen без Minecraft, а здесь {name}')
                if under(pkg, ('dev.cld.far.gen',)):
                    if not under(name, ('java', 'dev.cld.tcw.gen', 'dev.cld.far.gen')):
                        err(path, line, 'far-gen-pure', f'far.gen берёт только java и tcw.gen, а здесь {name}')
                if mod == 'tcw' and under(name, ('dev.cld.far',)):
                    err(path, line, 'tcw-no-far', f'tcw не знает про cld_far: {name}')
                if mod == 'far' and under(name, ('dev.cld.tcw',)):
                    if not (under(name, ('dev.cld.tcw.gen',)) or under(name, FAR_TCW_API)):
                        err(path, line, 'far-tcw-api', f'из tcw можно только gen и {", ".join(FAR_TCW_API)}, а здесь {name}')
                if not client:
                    if under(name, CLIENT_GAME):
                        err(path, line, 'client-isolation', f'общий код не трогает клиентские классы игры: {name}')
                    if under(name, CLIENT_PKGS):
                        if imp:
                            err(path, line, 'client-isolation', f'клиентский пакет нельзя импортировать в общий код: {name}')
                        elif 'dist.isClient()' not in code and 'Dist.CLIENT' not in code:
                            err(path, line, 'client-isolation', f'вызов {name} без проверки dist.isClient()')


def check_tools():
    for base in TOOLS:
        for path in java_files(base):
            found, _ = refs(path)
            for line, name, _ in found:
                if not under(name, ('java', 'javax.imageio', 'dev.cld.tcw.gen', 'dev.cld.far.gen')):
                    err(path, line, 'tools-offline', f'инструменты собираются без libs, а здесь {name}')


def check_mixins():
    res = os.path.join(ROOT, 'tcw/src/main/resources')
    for cfg in sorted(f for f in os.listdir(res) if f.endswith('.mixins.json')):
        data = json.load(open(os.path.join(res, cfg), encoding='utf-8'))
        pkg = data['package']
        listed = set()
        for key in ('mixins', 'client', 'server'):
            for name in data.get(key, []):
                listed.add(name.split('$')[0])
                f = os.path.join(ROOT, SRC['tcw'], *pkg.split('.'), *name.split('$')[0].split('.')) + '.java'
                if not os.path.exists(f):
                    err(os.path.join(res, cfg), 1, 'mixin-registry', f'нет файла для {name}')
        d = os.path.join(ROOT, SRC['tcw'], *pkg.split('.'))
        for path in java_files(os.path.relpath(d, ROOT)):
            rel = os.path.relpath(path, d)[:-5].replace(os.sep, '.')
            if cfg == 'tcw.mixins.json' and rel.startswith('cirrus.'):
                continue
            if rel not in listed:
                err(path, 1, 'mixin-registry', f'миксин не записан в {cfg}')


def check_version_pin():
    tcw = re.search(r'^VERSION=\$?\{?(?:VERSION:-)?([\d.]+)', open(os.path.join(ROOT, 'tcw/build.sh')).read(), re.M).group(1)
    toml = open(os.path.join(ROOT, 'far/src/main/resources/META-INF/neoforge.mods.toml'), encoding='utf-8').read()
    m = re.search(r'modId="tcw"[^\[]*?versionRange="\[([\d.]+)', toml, re.S)
    if not m:
        err(os.path.join(ROOT, 'far/src/main/resources/META-INF/neoforge.mods.toml'), 1, 'far-needs-tcw', 'нет зависимости от tcw')
        return
    ver = lambda s: tuple(int(x) for x in s.split('.'))
    if ver(m.group(1)) > ver(tcw):
        err(os.path.join(ROOT, 'far/src/main/resources/META-INF/neoforge.mods.toml'), 1, 'far-needs-tcw',
            f'cld_far требует tcw {m.group(1)}, а в tcw/build.sh {tcw}')


def git(*args):
    return subprocess.run(['git', '-C', ROOT, *args], capture_output=True, text=True).stdout


def check_diff(base):
    changed = set(git('diff', '--name-only', base + '...HEAD').split()) | set(git('diff', '--name-only', 'HEAD').split())

    def touched(p):
        return any(c.startswith(p) for c in changed)

    def added(p, pattern):
        d = git('diff', base + '...HEAD', '--', p) + git('diff', 'HEAD', '--', p)
        return any(re.search(pattern, l) for l in d.split('\n') if l[:1] in '+-' and l[:3] not in ('+++', '---'))

    G = 'tcw/src/main/java/dev/cld/tcw/'
    F = 'far/src/main/java/dev/cld/far/'
    pairs = [
        (G + 'gen/Terrain.java', r'pillars', F + 'gen/Pillars.java', 'столбы tcw поменялись, cld_far повторяет их формулу в Pillars'),
        (G + 'TcwBiomeSource.java', r'.', F + 'client/BiomePalette.java', 'выбор биома tcw поменялся, BiomePalette его повторяет'),
        (G + 'RockFeature.java', r'.', F + 'gen/RockLook.java', 'скалы tcw поменялись, cld_far повторяет их в RockLook и ColumnTile.rocks'),
        (G + 'Palette.java', r'.', F + 'gen/RockLook.java', 'породы скал tcw поменялись, RockLook повторяет их список и выбор'),
        (G + 'gen/Options.java', r'.', F + 'SeedPayload.java', 'настройки мира поменялись, их передаёт SeedPayload'),
        (F + 'gen/TileMesh.java', r'Samples|sample\(', F + 'client/TileCache.java', 'поменялась выборка тайла, поднять TileCache.FORMAT'),
    ]
    for src, pattern, dep, why in pairs:
        if touched(src) and added(src, pattern) and not touched(dep):
            warnings.append(f'{src}: {why} ({dep} не менялся)')
    for mod, src, build, doc in (('tcw', 'tcw/src/', 'tcw/build.sh', 'docs/tcw.md'), ('cld_far', 'far/src/', 'far/build.sh', 'docs/cld_far.md')):
        if touched(src):
            if not added(build, r'^[+-]VERSION='):
                warnings.append(f'{mod}: код менялся, а VERSION в {build} нет')
            if not touched(doc):
                warnings.append(f'{mod}: код менялся, а карта {doc} нет')


def main():
    base = None
    if '--base' in sys.argv:
        base = sys.argv[sys.argv.index('--base') + 1]
    check_layers()
    check_tools()
    check_mixins()
    check_version_pin()
    if base:
        check_diff(base)
    for e in errors:
        print('ОШИБКА', e)
    for w in warnings:
        print('ВНИМАНИЕ', w)
    print(f'правила tcw и cld_far: ошибок {len(errors)}, предупреждений {len(warnings)}')
    sys.exit(1 if errors else 0)


if __name__ == '__main__':
    main()

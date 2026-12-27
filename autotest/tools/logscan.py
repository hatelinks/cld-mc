#!/usr/bin/env python3
# Разбор логов и крашей после прогона cld_autotest: ошибки, предупреждения наших модов, исключения, краш-репорты.
# python3 -I autotest/tools/logscan.py <папка игры> <папка прогона>
# Пишет в папку прогона logs.md, logs.json и logs.html, в index.html вставляет короткую сводку.
# Нужен только Python 3.9 без библиотек (на Маке стоит 3.9).
import html
import json
import os
import re
import sys
from collections import OrderedDict

# логгеры и пакеты наших модов
OURS = re.compile(r'\b(tcw|cld_\w+|dev\.cld\.\w+|sable_android)\b')
LINE = re.compile(r'^\[([^\]]+)\] \[([^/\]]+)/(\w+)\] \[([^\]]*)\]: ?(.*)$')
EXC = re.compile(r'^(?:Caused by: )?([a-zA-Z_$][\w$]*\.)+[\w$]*(Exception|Error|Throwable)\b')
# безвредный шум (HANDOFF.md, раздел 7, и облачный запуск без сети и звука)
NOISE = [
    r'Failed to request yggdrasil public key', r'api\.minecraftservices\.com', r'Missing sound for event',
    r'Error starting SoundSystem', r'Failed to open OpenAL device', r'Ignoring chat session',
    r'alexsmobs|iceandfire|ars_nouveau|mowziesmobs', r'CSA config read', r'icons/icon_\d+x\d+\.png',
    r'does not exist, cannot add it to event', r'Shader .* could not find sampler', r'version differences that were not resolved',
    r"Couldn't set icon",
    # биомы tcw скопированы с ванильных джунглей, где оцелот записан в monster: так задумано в ванили
    r'Detected minecraft:ocelot that was registered with CREATURE mob category but was added under MONSTER',
]
NOISE_RE = re.compile('|'.join(NOISE))
STRIP = re.compile(r'\x1b\[[0-9;]*m')


def norm(msg):
    # одинаковые сообщения с разными числами и координатами считаем одним
    return re.sub(r'\d+', '#', msg)[:300]


def scan_log(path, only_level=None):
    errors, ours, excs = OrderedDict(), OrderedDict(), OrderedDict()
    if not os.path.exists(path):
        return None
    with open(path, encoding='utf-8', errors='replace') as f:
        lines = [STRIP.sub('', x.rstrip('\n')) for x in f]
    i = 0
    while i < len(lines):
        ln = lines[i]
        m = LINE.match(ln)
        if m:
            when, thread, level, logger, msg = m.groups()
            if NOISE_RE.search(ln):
                i += 1
                continue
            key = norm(level + ' ' + logger + ' ' + msg)
            if level in ('ERROR', 'FATAL'):
                e = errors.setdefault(key, {'level': level, 'logger': logger, 'msg': msg, 'first': when, 'count': 0})
                e['count'] += 1
            elif level == 'WARN' and (OURS.search(logger) or OURS.search(msg)) and 'AUTOTEST' not in msg:
                e = ours.setdefault(key, {'level': level, 'logger': logger, 'msg': msg, 'first': when, 'count': 0})
                e['count'] += 1
        elif EXC.match(ln) or ln.startswith('Exception in thread'):
            # исключение со стеком: первые кадры и отметка, наш ли код
            stack = [ln]
            j = i + 1
            while j < len(lines) and (lines[j].startswith('\tat ') or lines[j].startswith('\t... ') or lines[j].startswith('Caused by')) and len(stack) < 400:
                stack.append(lines[j])
                j += 1
            if not NOISE_RE.search('\n'.join(stack[:3])):
                head = norm(ln)
                e = excs.setdefault(head, {'head': ln, 'stack': [s.strip() for s in stack[1:12]], 'ours': any(OURS.search(s) for s in stack), 'count': 0})
                e['count'] += 1
            i = j
            continue
        i += 1
    return {'errors': list(errors.values()), 'ours_warn': list(ours.values()), 'exceptions': list(excs.values())}


def scan_crash(path):
    with open(path, encoding='utf-8', errors='replace') as f:
        text = f.read()
    desc = re.search(r'^Description: (.*)$', text, re.M)
    lines = text.splitlines()
    exc = []
    for k, ln in enumerate(lines):
        if ln.startswith('Description:'):
            exc = [x for x in lines[k + 2:k + 20] if x.strip()][:14]
            break
    sus = re.search(r'Suspected Mods?: (.*)$', text, re.M)
    return {'file': os.path.basename(path), 'description': desc.group(1) if desc else '', 'exception': exc,
            'suspected': sus.group(1).strip() if sus else '', 'ours': bool(OURS.search('\n'.join(exc)))}


def scan_ips(p):
    out = []
    try:
        with open(p, encoding='utf-8', errors='replace') as f:
            t = f.read()
        body = json.loads(t[t.index('\n') + 1:])
        imgs = body.get('usedImages', [])
        for i, th in enumerate(body.get('threads', [])):
            if i != 0 and not th.get('triggered'):
                continue
            out.append('поток %s%s' % ('главный' if i == 0 else i, ' (упал)' if th.get('triggered') else ''))
            for fr in th.get('frames', [])[:14]:
                im = imgs[fr['imageIndex']] if fr.get('imageIndex', -1) < len(imgs) else {}
                if fr.get('symbol'):
                    out.append('    %s %s' % (im.get('name', '?'), fr['symbol']))
    except Exception as e:
        out.append('не разобрать: %s' % e)
    return {'file': os.path.basename(p), 'description': 'отчёт macOS о сбое java', 'exception': out, 'suspected': '', 'ours': False}


def main():
    game, run = sys.argv[1], sys.argv[2]
    started = 0
    rj = os.path.join(run, 'report.json')
    finished = None
    if os.path.exists(rj):
        with open(rj, encoding='utf-8') as f:
            j = json.load(f)
        started = j.get('started_ms', 0) / 1000
        finished = j.get('finished')
    res = {'run': os.path.basename(run), 'finished': finished}
    res['latest'] = scan_log(os.path.join(game, 'logs', 'latest.log'))
    res['debug'] = scan_log(os.path.join(game, 'logs', 'debug.log'))
    crashes = []
    cdir = os.path.join(game, 'crash-reports')
    if os.path.isdir(cdir):
        for n in sorted(os.listdir(cdir)):
            p = os.path.join(cdir, n)
            if n.endswith('.txt') and os.path.getmtime(p) >= started - 5:
                crashes.append(scan_crash(p))
    # сбой самой JVM (не Minecraft) оставляет hs_err_pid*.log в папке игры
    for n in sorted(os.listdir(game)):
        p = os.path.join(game, n)
        if n.startswith('hs_err_pid') and os.path.getmtime(p) >= started - 5:
            with open(p, encoding='utf-8', errors='replace') as f:
                head = [x.rstrip() for x in f][:12]
            crashes.append({'file': n, 'description': 'сбой JVM', 'exception': head, 'suspected': '', 'ours': False})
    # отчёт macOS о сбое java (collect_run.sh кладёт его в папку прогона): стек главного потока и упавшего,
    # по главному видно, что делало окно (например, разворачивалось двойным кликом по заголовку)
    for n in sorted(os.listdir(run)):
        if n.startswith('java-') and n.endswith('.ips'):
            crashes.append(scan_ips(os.path.join(run, n)))
    res['crashes'] = crashes
    with open(os.path.join(run, 'logs.json'), 'w', encoding='utf-8') as f:
        json.dump(res, f, ensure_ascii=False, indent=1)

    md = ['# Логи и краши: ' + res['run'], '']
    lt = res['latest'] or {'errors': [], 'ours_warn': [], 'exceptions': []}
    dbg = res['debug'] or {'errors': [], 'ours_warn': [], 'exceptions': []}
    ours_exc = [e for e in lt['exceptions'] if e['ours']]
    verdict = 'ПАДЕНИЕ' if crashes else ('есть ошибки наших модов' if ours_exc or lt['ours_warn'] else ('есть ошибки' if lt['errors'] else 'чисто'))
    if finished is False and not crashes:
        verdict += ', сценарий не закончен'
    md.append('Итог: **%s**. Краш-репортов %d, ERROR %d, WARN наших модов %d, исключений %d (в нашем коде %d).' % (
        verdict, len(crashes), sum(e['count'] for e in lt['errors']), sum(e['count'] for e in lt['ours_warn']),
        sum(e['count'] for e in lt['exceptions']), len(ours_exc)))
    md.append('')
    for c in crashes:
        md += ['## Краш ' + c['file'], '', c['description'] + (' (наш мод в стеке)' if c['ours'] else ''), '']
        if c['suspected']:
            md += ['Подозреваемые моды: ' + c['suspected'], '']
        md += ['```'] + c['exception'] + ['```', '']
    if ours_exc:
        md += ['## Исключения в нашем коде', '']
        for e in ours_exc:
            md += ['- %dx `%s`' % (e['count'], e['head'][:200])] + ['    ' + s for s in e['stack'][:6]]
        md.append('')
    if lt['ours_warn']:
        md += ['## Предупреждения наших модов', ''] + ['- %dx [%s] %s' % (e['count'], e['logger'], e['msg'][:200]) for e in lt['ours_warn'][:50]] + ['']
    if lt['errors']:
        md += ['## Ошибки (ERROR) в latest.log', ''] + ['- %dx [%s] %s (первый раз %s)' % (e['count'], e['logger'], e['msg'][:200], e['first']) for e in lt['errors'][:60]] + ['']
    other = [e for e in lt['exceptions'] if not e['ours']]
    if other:
        md += ['## Прочие исключения', ''] + ['- %dx `%s`' % (e['count'], e['head'][:200]) for e in other[:40]] + ['']
    extra = [e for e in dbg['errors'] if norm(e['level'] + ' ' + e['logger'] + ' ' + e['msg']) not in {norm(x['level'] + ' ' + x['logger'] + ' ' + x['msg']) for x in lt['errors']}]
    if extra:
        md += ['## Ошибки только в debug.log', ''] + ['- %dx [%s] %s' % (e['count'], e['logger'], e['msg'][:200]) for e in extra[:30]] + ['']
    text = '\n'.join(md) + '\n'
    with open(os.path.join(run, 'logs.md'), 'w', encoding='utf-8') as f:
        f.write(text)
    page = '<!DOCTYPE html><html lang="ru"><head><meta charset="utf-8"><title>logs</title></head><body><pre>%s</pre></body></html>\n' % html.escape(text)
    with open(os.path.join(run, 'logs.html'), 'w', encoding='utf-8') as f:
        f.write(page)
    idx = os.path.join(run, 'index.html')
    if os.path.exists(idx):
        with open(idx, encoding='utf-8') as f:
            h = f.read()
        h = re.sub(r'<p>Разбор логов и крашей:.*?</p>', '<p><b>Логи и краши: %s.</b> <a href="logs.html">подробно</a></p>' % html.escape(md[2].replace('**', '').replace('Итог: ', '')), h, count=1, flags=re.S)
        with open(idx, 'w', encoding='utf-8') as f:
            f.write(h)
    print(md[2].replace('**', ''))


if __name__ == '__main__':
    main()

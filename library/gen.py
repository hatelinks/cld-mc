#!/usr/bin/env python3
# Обёртка: генератор библиотеки живёт в скилле (skills/minecraft-master-builder/scripts/library.py),
# каталог этой папки library/catalog.jsonl. Те же команды: catalog, find, build, hybrid, check.
import os, runpy, sys
HERE = os.path.dirname(os.path.abspath(__file__))
os.environ.setdefault('CLD_LIBRARY', os.path.join(HERE, 'catalog.jsonl'))
sys.argv[0] = os.path.join(HERE, '..', 'skills', 'minecraft-master-builder', 'scripts', 'library.py')
runpy.run_path(sys.argv[0], run_name='__main__')

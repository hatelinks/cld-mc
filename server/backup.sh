#!/bin/sh
# Копия мира сервера: сохраняет мир, пакует в /opt/cld_backups, хранит последние KEEP копий.
# install_server.sh ставит её в cron раз в сутки (/etc/cron.d/cld-backup)
set -eu
DIR=/opt/cld_server
OUT=/opt/cld_backups
KEEP=${KEEP:-7}
mkdir -p "$OUT"
running=0
systemctl is-active --quiet cld-mc && running=1
if [ $running = 1 ]; then
  echo "save-off" > /run/cld-mc.stdin
  echo "save-all flush" > /run/cld-mc.stdin
  sleep 20
fi
name="$OUT/world-$(date +%Y%m%d-%H%M).tar.gz"
tar czf "$name" -C "$DIR" world || true
[ $running = 1 ] && echo "save-on" > /run/cld-mc.stdin
ls -1t "$OUT"/world-*.tar.gz | tail -n +$((KEEP+1)) | xargs -r rm -f
echo "копия: $name ($(du -h "$name" | cut -f1))"

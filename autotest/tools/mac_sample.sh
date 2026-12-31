#!/bin/bash
# Пишет раз в 2 с загрузку CPU и память процесса игры, загрузку GPU, тепловое состояние macOS и температуру батареи.
# mac_sample.sh файл.tsv [pid игры]  (работает, пока жив процесс игры; без pid ищет java Prism)
OUT=${1:-sample.tsv}
echo -e "time\tcpu_pct\trss_mb\tgpu_pct\ttherm\tbatt_c\tsys_cpu_idle" > "$OUT"
P=$2
for i in $(seq 1 60); do [ -n "$P" ] && break; for q in $(pgrep -f "Prism Launcher"); do [ "$(basename "$(ps -o comm= -p "$q" 2>/dev/null)")" = java ] && P=$q; done; [ -n "$P" ] && break; sleep 2; done
[ -z "$P" ] && { echo "нет игры"; exit 1; }
while kill -0 "$P" 2>/dev/null; do
  c=$(ps -o %cpu=,rss= -p "$P")
  cpu=$(echo $c | awk '{print $1}'); rss=$(echo $c | awk '{print int($2/1024)}')
  gpu=$(ioreg -r -d 1 -w 0 -c IOAccelerator 2>/dev/null | grep -o '"Device Utilization %"=[0-9]*' | head -1 | cut -d= -f2)
  th=$(pmset -g therm 2>/dev/null | grep -iE "warning level|speed_limit|pressure" | tr -s ' ' | tr '\n' ';')
  bt=$(ioreg -r -n AppleSmartBattery 2>/dev/null | grep -o '"Temperature" = [0-9]*' | awk '{printf "%.1f", $3/100}')
  idle=$(top -l 1 -n 0 2>/dev/null | grep "CPU usage" | grep -o '[0-9.]*% idle' | cut -d% -f1)
  echo -e "$(date +%s)\t$cpu\t$rss\t$gpu\t$th\t$bt\t$idle" >> "$OUT"
  sleep 2
done

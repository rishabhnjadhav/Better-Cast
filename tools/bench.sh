#!/usr/bin/env bash
# Real-network benchmark for a running Better Cast server. Read-only; needs curl.
# Usage: tools/bench.sh http://PHONE_IP:PORT /media/<id>.<ext>
# Tip: the library page (http://PHONE_IP:PORT/) lists the media paths.
# 10 GB+ test file without a 10 GB video: adb shell 'truncate -s 12G /sdcard/Movies/test12g.mp4'
# (sparse: reads return zeros; exercises sizes >4 GiB, deep seeks and throughput, not decoding)
set -u
BASE="${1:?base url}"; P="${2:?media path}"; U="$BASE$P"
SIZE=$(curl -sI "$U" | tr -d '\r' | awk 'tolower($1)=="content-length:"{print $2}')
[ -n "$SIZE" ] || { echo "HEAD failed"; exit 1; }
echo "size: $SIZE bytes"
ttfb() { curl -s -o /dev/null -r "$1-$(( $1 + 65535 ))" -w "  offset $1: HTTP %{http_code}  ttfb %{time_starttransfer}s\n" "$U"; }
echo "== seek latency (64 KiB at various offsets) =="
for pct in 0 25 50 90; do ttfb $(( SIZE / 100 * pct )); done
ttfb $(( SIZE - 65536 ))
echo "== sustained single-stream throughput (256 MiB) =="
curl -s -o /dev/null -r 0-$(( 256*1024*1024 - 1 )) -w "  %{speed_download} bytes/s  total %{time_total}s\n" "$U"
echo "== 4 parallel clients (128 MiB each, different regions) =="
for i in 0 1 2 3; do
  s=$(( SIZE / 5 * i )); curl -s -o /dev/null -r $s-$(( s + 128*1024*1024 - 1 )) -w "  client $i: %{speed_download} bytes/s\n" "$U" &
done; wait
echo "== abort mid-stream, then server must still answer =="
curl -s -o /dev/null -m 2 -r 0- "$U"; curl -s -o /dev/null -w "  HEAD after abort: HTTP %{http_code}\n" -I "$U"
echo "== If-Range with stale validator must return 200 (whole entity) =="
curl -s -o /dev/null -m 3 -H 'If-Range: "stale"' -r 0-9 -w "  HTTP %{http_code}\n" "$U"
echo "Watch on the phone while this runs: adb shell dumpsys meminfo <applicationId>, and the app's MB/s readout."

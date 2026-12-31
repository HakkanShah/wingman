#!/usr/bin/env bash
# Makes the video again: video/render.sh. Needs node with playwright, ffmpeg and what music.py asks for. Takes a few minutes.
set -euo pipefail
cd "$(dirname "$0")"
OUT=${OUT:-$(mktemp -d)}; JOBS=${JOBS:-4}; mkdir -p "$OUT"
python3 music.py "$OUT/music.wav"
video() { # name width height
  for j in $(seq 0 $((JOBS - 1))); do node render.js "$2" "$3" "$j" "$JOBS" "$OUT/$1-$j.mp4" & pids[j]=$!; done
  for p in "${pids[@]}"; do wait "$p"; done
  for j in $(seq 0 $((JOBS - 1))); do echo "file '$OUT/$1-$j.mp4'"; done > "$OUT/$1.txt"
  ffmpeg -v error -y -f concat -safe 0 -i "$OUT/$1.txt" -i "$OUT/music.wav" -c:v copy -c:a aac -b:a 256k -shortest -movflags +faststart "$OUT/$1.mp4"
}
for f in ${VIDEOS:-tall wide}; do if [ "$f" = tall ]; then video tall 1080 1920; else video wide 1920 1080; fi; done
echo "$OUT"

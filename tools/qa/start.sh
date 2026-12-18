#!/usr/bin/env bash
# Starts a local Examelon for QA, in one command: a throwaway PostgreSQL, a fake sign-in, a local CDN, the server with the
# content of the exams you name loaded as published, the web app built against the local API, and a headless Chrome driven over HTTP.
# Nothing in the repository changes: the web app is built from a copy in $QA_DIR with the local settings.
#
# Usage: tools/qa/start.sh EXAM_FOLDER... [--no-web] [--no-browser]
#   EXAM_FOLDER  exams/<code>, one or more, e.g. exams/cambridge-c1 (or "all"). Their exercises and recordings are loaded
#                with the shared content. Running it again with the services up only loads content (fast).
# Environment: QA_DIR (default $CLAUDE_JOB_DIR/tmp/qa-harness or /tmp/examelon-qa), kept between runs so builds are reused.
# Stop everything with tools/qa/stop.sh. Ports: Postgres 54329, auth 54321, CDN 54322, API 8080, web 3000, browser control 9333.
set -euo pipefail
[ $# -gt 0 ] || { echo "usage: start.sh exams/<code>... [--no-web] [--no-browser]" >&2; exit 2; }
repo="$(cd "$(dirname "$0")/../.." && pwd)"
web=1; browser=1; exams=()
for a in "$@"; do case "$a" in --no-web) web=0 ;; --no-browser) browser=0 ;; all) for d in "$repo"/exams/*/content; do exams+=("exams/$(basename "$(dirname "$d")")"); done ;; *) exams+=("${a%/}") ;; esac; done
qa="${QA_DIR:-${CLAUDE_JOB_DIR:+$CLAUDE_JOB_DIR/tmp/qa-harness}}"; qa="${qa:-/tmp/examelon-qa}"
mkdir -p "$qa/logs" "$qa/cdn" "$qa/shots"
pids="$qa/pids"; : >> "$pids"
log() { printf '\033[1m[qa]\033[0m %s\n' "$*"; }
wait_for() { for _ in $(seq 1 "${2:-90}"); do curl -s -o /dev/null "$1" && return 0; sleep 1; done; echo "timed out waiting for $1" >&2; return 1; }

# 1. A throwaway database.
pg_bin="$(dirname "$(command -v pg_ctl || echo /opt/homebrew/opt/postgresql@16/bin/pg_ctl)")"
if [ ! -d "$qa/pgdata" ]; then log "creating the database"; "$pg_bin/initdb" -D "$qa/pgdata" -U qa --auth=trust >/dev/null; fi
if ! "$pg_bin/pg_ctl" -D "$qa/pgdata" status >/dev/null 2>&1; then
  "$pg_bin/pg_ctl" -D "$qa/pgdata" -o "-p 54329 -k $qa" -l "$qa/logs/pg.log" start >/dev/null
  sleep 2
  if "$pg_bin/createdb" -h localhost -p 54329 -U qa examelon 2>/dev/null; then
    # What Supabase provides and the migrations expect: its roles, auth.users and auth.uid().
    "$pg_bin/psql" -q -h localhost -p 54329 -U qa examelon <<'SQL' >/dev/null
CREATE ROLE anon NOLOGIN; CREATE ROLE authenticated NOLOGIN; CREATE ROLE service_role NOLOGIN;
CREATE SCHEMA auth;
CREATE TABLE auth.users (id uuid PRIMARY KEY, email text);
CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS $$ SELECT NULLIF(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
SQL
  fi
fi
export DATABASE_URL="jdbc:postgresql://localhost:54329/examelon" DATABASE_USER=qa DATABASE_PASSWORD=qa
export SUPABASE_URL="http://localhost:54321" R2_PUBLIC_BASE_URL="http://localhost:54322"
# The admin dashboard: sign in at http://localhost:8080/admin as qa-admin@example.com, any password, any 6-digit code.
# Files go to the fake S3 on :54323, which writes into the CDN folder.
export ADMIN_EMAILS="${ADMIN_EMAILS:-qa-admin@example.com}" SUPABASE_ANON_KEY=qa R2_ENDPOINT="http://localhost:54323"
export R2_ACCOUNT_ID=qa R2_ACCESS_KEY_ID=qa R2_SECRET_ACCESS_KEY=qa R2_BUCKET=qa-content
# Speaking is marked only with a Whisper model (docs/engineering/local-development.md); without it, speaking answers stay unmarked.
[ -z "${WHISPER_MODEL:-}" ] && [ -f "$HOME/.examelon/ggml-base.en.bin" ] && export WHISPER_MODEL="$HOME/.examelon/ggml-base.en.bin"

# 2. Fake sign-in and the CDN.
if ! curl -s -o /dev/null localhost:54321/auth/v1/settings; then
  node "$repo/tools/qa/fakeauth.mjs" "$qa/cdn" > "$qa/logs/auth.log" 2>&1 & echo $! >> "$pids"
  wait_for localhost:54321/auth/v1/settings 20
fi

# 3. Content: shared exercises and speaking, each exam's exercises, and its recordings (macOS voices: QA only).
log "loading content (shared, and ${exams[*]})"
(cd "$repo" && ./gradlew -q :server:loadContent -Pexercises="$repo/content/exercises" -Pspeaking="$repo/content/speaking") > "$qa/logs/load.log" 2>&1
for exam in "${exams[@]}"; do
  [ -d "$repo/$exam/content" ] || { echo "no content folder in $exam" >&2; exit 2; }
  [ -d "$repo/$exam/content/exercises" ] && (cd "$repo" && ./gradlew -q :server:loadContent -Pexercises="$repo/$exam/content/exercises") >> "$qa/logs/load.log" 2>&1
  [ -d "$repo/$exam/content/speaking" ] && (cd "$repo" && ./gradlew -q :server:loadContent -Pspeaking="$repo/$exam/content/speaking") >> "$qa/logs/load.log" 2>&1
  for src in "$repo/$exam"/content/*/; do
    src="${src%/}"; [ -f "$src/listening.json" ] || continue
    out="$qa/audio-$(basename "$exam")-$(basename "$src")"
    if [ ! -f "$out/listening.json" ] || [ "$src/listening.json" -nt "$out/listening.json" ]; then
      log "building audio for $exam/$(basename "$src") (macOS voices, QA only)"; python3 "$repo/tools/listening/build_sample_audio.py" "$src" "$out" >> "$qa/logs/audio.log" 2>&1
    fi
    [ -d "$src/images" ] && rsync -a "$src/images/" "$out/images/"   # the sample builder does not copy pictures
    (cd "$repo" && ./gradlew -q :server:loadListening -Pdir="$out" -PnoUpload) >> "$qa/logs/load.log" 2>&1
    mkdir -p "$qa/cdn/listening"; rsync -a "$out/audio/" "$qa/cdn/listening/audio/"; [ -d "$out/images" ] && rsync -a "$out/images/" "$qa/cdn/listening/images/"
  done
done

# Listen & Repeat: the 200 clips bundled with the server, in the clips table and on the local CDN (production loads them into R2
# with :server:migrateAudio, which needs R2). Repeat-a-sentence questions (TOEFL, PTE) draw from them.
clips_json="$repo/server/data/src/main/resources/listen-repeat/clips.json"
if [ "$("$pg_bin/psql" -tA -h localhost -p 54329 -U qa examelon -c "SELECT count(*) FROM clips" 2>/dev/null || echo 0)" = 0 ] && [ -f "$clips_json" ]; then
  log "loading the bundled listen & repeat clips"
  python3 - "$clips_json" <<'PY' | "$pg_bin/psql" -q -h localhost -p 54329 -U qa examelon >/dev/null
import json, sys
def q(s): return "'" + str(s).replace("'", "''") + "'"
for c in json.load(open(sys.argv[1])):
    words = len([w for w in c["text"].split(" ") if w.strip()])
    length = "short" if words <= 5 else "medium" if words <= 8 else "long"
    print(f"INSERT INTO clips (id, exercise, skill, language, text, accent, length, word_count, duration_ms, audio_key, source, source_clip, license) VALUES "
          f"({q(c['id'])}, 'listen-repeat', 'speaking', 'en', {q(c['text'])}, {q(c['accent'])}, '{length}', {words}, {int(c['durationMs'])}, "
          f"{q('listen-repeat/audio/' + c['id'] + '.mp3')}, {q(c['source'])}, {q(c['sourceClip'])}, 'CC0-1.0') ON CONFLICT DO NOTHING;")
PY
  mkdir -p "$qa/cdn/listen-repeat"; rsync -a "$(dirname "$clips_json")/audio/" "$qa/cdn/listen-repeat/audio/"
  clips_loaded=1
fi

# 4. The server.
# The clip catalog is read when the server starts: restart it when clips were just loaded.
if [ "${clips_loaded:-0}" = 1 ] && curl -s -o /dev/null localhost:8080/health; then
  # Only a server run from this checkout is restarted; any other program on the port is left alone.
  pid="$(lsof -tiTCP:8080 -sTCP:LISTEN || true)"
  if [ -n "$pid" ] && ps -o command= -p "$pid" | grep -q "$repo/server"; then
    kill "$pid" && sleep 3
  elif [ -n "$pid" ]; then
    log "another program serves port 8080: restart it yourself so it reads the clips just loaded"
  fi
fi
if ! curl -s -o /dev/null localhost:8080/health; then
  log "starting the server"
  (cd "$repo" && ./gradlew -q :server:run) > "$qa/logs/server.log" 2>&1 & echo $! >> "$pids"
  wait_for localhost:8080/health 240
fi

# 5. The web app, from a copy with the local API (never changes the repository). Rebuilt only when the client changed.
if [ "$web" = 1 ]; then
  rsync -a --delete --exclude build --exclude .gradle --exclude .git --exclude node_modules --exclude .kotlin "$repo/" "$qa/web-src/"
  cfg="$qa/web-src/core/common/src/commonMain/kotlin/app/examelon/core/AppConfig.kt"
  sed -i '' -e 's|const val SUPABASE_URL = ".*"|const val SUPABASE_URL = "http://localhost:54321"|' -e 's|USE_LOCAL_API = false|USE_LOCAL_API = true|' "$cfg"
  log "building the web app (first run takes a few minutes)"
  (cd "$qa/web-src" && ./gradlew -q :composeApp:wasmJsBrowserDistribution) > "$qa/logs/web-build.log" 2>&1
  dist="$(find "$qa/web-src/composeApp/build/dist/wasmJs" -maxdepth 2 -name index.html -exec dirname {} \; | head -1)"
  if ! curl -s -o /dev/null localhost:3000; then
    python3 -m http.server 3000 --bind 127.0.0.1 --directory "$dist" > "$qa/logs/web.log" 2>&1 & echo $! >> "$pids"
    wait_for localhost:3000 20
  fi
fi

# 6. The browser.
if [ "$web" = 1 ] && [ "$browser" = 1 ] && ! curl -s -o /dev/null localhost:9333/logs; then
  wav="$qa/mic.wav"
  if [ ! -f "$wav" ]; then
    # A plain WAV (afconvert adds a filler chunk). The pages fetch it from the local CDN: see the microphone in browser.mjs.
    say -o "$qa/mic.aiff" "I like reading books in the evening because it helps me relax." 2>/dev/null && afconvert -f WAVE -d LEI16@16000 -c 1 "$qa/mic.aiff" "$qa/mic-raw.wav" 2>/dev/null &&
      python3 - "$qa/mic-raw.wav" "$wav" <<'PY' || true
import sys, wave
src, i, data = open(sys.argv[1], 'rb').read(), 12, b''
while i < len(src):
    n = int.from_bytes(src[i + 4:i + 8], 'little')
    if src[i:i + 4] == b'data': data = src[i + 8:i + 8 + n]
    i += 8 + n + (n & 1)
with wave.open(sys.argv[2], 'wb') as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(16000); w.writeframes(data)
PY
  fi
  [ -f "$wav" ] && cp "$wav" "$qa/cdn/qa-mic.wav"
  node "$repo/tools/qa/browser.mjs" "$qa/shots" "$( [ -f "$wav" ] && echo "$wav" )" > "$qa/logs/browser.log" 2>&1 & echo $! >> "$pids"
  wait_for localhost:9333/logs 40
fi

log "ready. API http://localhost:8080, web http://localhost:3000, browser control http://localhost:9333, screenshots $qa/shots, logs $qa/logs"
log "sign in with any e-mail (fake auth). Stop with tools/qa/stop.sh"

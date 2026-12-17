#!/usr/bin/env bash
# Stops what tools/qa/start.sh started (by the process ids it recorded) and the throwaway database. Builds are kept for the next run.
# Add --clean to delete the database and the builds as well.
set -uo pipefail
qa="${QA_DIR:-${CLAUDE_JOB_DIR:+$CLAUDE_JOB_DIR/tmp/qa-harness}}"; qa="${qa:-/tmp/examelon-qa}"
[ -d "$qa" ] || { echo "nothing to stop ($qa)"; exit 0; }
curl -s localhost:9333/quit >/dev/null 2>&1
if [ -f "$qa/pids" ]; then
  while read -r pid; do [ -n "$pid" ] && { pkill -P "$pid" 2>/dev/null; kill "$pid" 2>/dev/null; }; done < "$qa/pids"
  : > "$qa/pids"
fi
pg_bin="$(dirname "$(command -v pg_ctl || echo /opt/homebrew/opt/postgresql@16/bin/pg_ctl)")"
[ -d "$qa/pgdata" ] && "$pg_bin/pg_ctl" -D "$qa/pgdata" stop -m fast >/dev/null 2>&1
if [ "${1:-}" = "--clean" ]; then rm -rf "$qa"; echo "stopped and removed $qa"; else echo "stopped (builds kept in $qa)"; fi

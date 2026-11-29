#!/usr/bin/env bash
# Pushes the templates and subjects in this folder to a Supabase project's Auth settings.
#   SUPABASE_ACCESS_TOKEN=sbp_... deploy/auth-emails/push.sh <project-ref> [--dry-run]
# The token is a personal access token: Supabase → Account → Access Tokens. It is not stored anywhere.
set -euo pipefail
ref="${1:?usage: push.sh <project-ref> [--dry-run]}"
dry="${2:-}"
: "${SUPABASE_ACCESS_TOKEN:?set SUPABASE_ACCESS_TOKEN}"
dir="$(cd "$(dirname "$0")" && pwd)"

body="$(python3 - "$dir" <<'PY'
import json, sys, pathlib
d = pathlib.Path(sys.argv[1])
# supabase field -> (file, subject)
items = {
    "confirmation":     ("confirm-signup.html",   "Confirm your email"),
    "recovery":         ("recovery.html",         "Reset your password"),
    "magic_link":       ("magic-link.html",       "Your sign-in link"),
    "email_change":     ("email-change.html",     "Confirm your new email"),
    "invite":           ("invite.html",           "You're invited to Examelon"),
    "reauthentication": ("reauthentication.html", "Your confirmation code"),
}
out = {}
for key, (file, subject) in items.items():
    out[f"mailer_subjects_{key}"] = subject
    out[f"mailer_templates_{key}_content"] = (d / file).read_text()
print(json.dumps(out))
PY
)"

if [ "$dry" = "--dry-run" ]; then
  echo "$body" | python3 -c 'import json,sys; [print(k, len(str(v))) for k,v in json.load(sys.stdin).items()]'
  exit 0
fi
resp="$(mktemp)"
code="$(curl -sS -X PATCH "https://api.supabase.com/v1/projects/$ref/config/auth" \
  -H "Authorization: Bearer $SUPABASE_ACCESS_TOKEN" -H "Content-Type: application/json" \
  --data "$body" -o "$resp" -w "%{http_code}")"
echo "HTTP $code"
# Show what Supabase said unless it was a success (the success body is the whole auth config).
[ "${code:0:1}" = "2" ] || cat "$resp"; echo
rm -f "$resp"
[ "${code:0:1}" = "2" ]

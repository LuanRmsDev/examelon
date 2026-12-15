#!/usr/bin/env bash
# Uploads a folder made by build_sample_audio.py (listening.json + audio/) with the import token.
# Usage: import.sh DIR [status]     status: draft (default), in_review, published, retired
# The token is read from $EXAMELON_IMPORT_TOKEN or ~/.examelon/import-token. API defaults to https://api.examelon.app.
set -euo pipefail
dir="${1:?usage: import.sh DIR [status]}"; status="${2:-draft}"
token="${EXAMELON_IMPORT_TOKEN:-$(cat "$HOME/.examelon/import-token")}"
args=(-F "bundle=@$dir/listening.json;type=application/json" -F "status=$status")
for f in "$dir"/audio/*; do args+=(-F "audio=@$f"); done
# Pictures (optional): a recording lists its file in listening.json as "image", with "imageAlt".
if [ -d "$dir/images" ]; then for f in "$dir"/images/*; do args+=(-F "image=@$f"); done; fi
curl --fail-with-body -sS -X POST "${EXAMELON_API:-https://api.examelon.app}/admin/api/listening/import" \
  -H "Authorization: Bearer $token" -H "X-Examelon-Admin: 1" "${args[@]}"
echo

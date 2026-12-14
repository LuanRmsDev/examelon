#!/bin/sh
# Prints every unfilled [[FILL: ...]] marker in the public legal pages and the legal docs.
# The pages are public: this must print nothing before the web app (or a store listing) goes live.
# Usage: tools/check-legal-placeholders.sh [--pages-only]
cd "$(dirname "$0")/.." || exit 2
targets="composeApp/src/wasmJsMain/resources/legal"
[ "$1" = "--pages-only" ] || targets="$targets docs/legal"
grep -rn --include='*.html' --include='*.md' '\[\[FILL' $targets | grep -v 'docs/legal/README.md\|docs/legal/laws.md'
status=$?
[ $status -eq 0 ] && exit 1 || exit 0

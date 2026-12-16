#!/usr/bin/env bash
# PreToolUse hook for Bash: runs the project's lint before `gh pr create` and blocks the PR when lint fails.
# Reads the hook JSON on stdin. Exit 0 lets the command run; exit 2 blocks it and shows stderr to Claude.
cmd="$(jq -r '.tool_input.command // empty')"
case "$cmd" in
  *"gh pr create"*) ;;
  *) exit 0 ;;
esac
cd "${CLAUDE_PROJECT_DIR:-$(git rev-parse --show-toplevel)}" || exit 0
out="$(./gradlew :androidApp:lint -q 2>&1)"
status=$?
if [ "$status" -ne 0 ]; then
  echo "Lint failed, so the pull request was not created. Fix what it reports in the code you changed (CLAUDE.md, rule 2), then try again." >&2
  echo "$out" | tail -40 >&2
  exit 2
fi
exit 0

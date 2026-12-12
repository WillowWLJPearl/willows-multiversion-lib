#!/usr/bin/env bash
# Run from the downstream repository root. Only stage shared files.
set -euo pipefail
test -z "$(git status --porcelain --ignored -- wml)" || {
  echo "Dirty wml/ directory. Save your changes before syncing." >&2
  exit 1
}
git fetch --quiet --no-tags "${1:?Pass a local template checkout or Git URL}" main
tip=$(git rev-parse FETCH_HEAD)
current=$(git rev-parse HEAD:wml)
latest=$(git rev-parse "$tip:wml")
if [[ "$current" == "$latest" ]]; then
  echo "Already up to date."
  exit 0
fi
# GitHub template copies have independent histories but identical Git trees.
while read -r rev; do
  if [[ "$(git rev-parse "$rev:wml" 2>/dev/null || true)" == "$current" ]]; then
    git restore --source="$tip" --staged --worktree -- wml
    echo "Staged wml/ from $tip"
    exit 0
  fi
done < <(git log --format=%H "$tip" -- wml)
echo "Unrecognized wml/ tree. Reconcile local changes manually." >&2
exit 1

#!/usr/bin/env bash
# After the worker: if it left neither a PR nor a comment since the pick, say so on the issue (with Claude's own last
# message from the transcript) and put the issue back in the queue once (claude-retry); a second empty run leaves
# claude-tried on. In: ISSUE, RESULT, RUN_URL, START, TRANSCRIPT, GH_REPO.
set -eu
start=${START:-$(date -u -d '-3 hours' +%Y-%m-%dT%H:%M:%SZ)}
prs=$(gh pr list --state all --search "$ISSUE in:body,title" --json createdAt \
  --jq "[.[] | select(.createdAt >= \"$start\")] | length")
comments=$(gh issue view "$ISSUE" --json comments --jq "[.comments[] | select(.createdAt >= \"$start\")] | length")
echo "since $start: PRs $prs, comments $comments, worker $RESULT"
if [ "$prs" -gt 0 ] || [ "$comments" -gt 0 ]; then exit 0; fi

said=$(jq -r '[.[] | select(.type == "result") | .result // empty] | last // ""' "${TRANSCRIPT:-/dev/null}" 2>/dev/null \
  | head -c 6000 || true)
note=""
if [ -n "$said" ]; then note=$(printf '\n\nClaude'"'"'s last message:\n\n%s' "$said"); fi

labels=$(gh issue view "$ISSUE" --json labels --jq '[.labels[].name] | join(",")')
if [[ ",$labels," == *",claude-retry,"* ]]; then
  gh issue comment "$ISSUE" --body "Claude stopped again without a PR or a comment (worker: $RESULT), so this issue stays marked claude-tried. Transcript: $RUN_URL (Artifacts). Remove claude-tried and claude-retry to try once more.$note"
else
  gh label create claude-retry --color fbca04 --description "Claude stopped once with nothing to show; one more try" --force > /dev/null
  gh issue edit "$ISSUE" --remove-label claude-tried --add-label claude-retry > /dev/null
  gh issue comment "$ISSUE" --body "Claude stopped without a PR or a comment (worker: $RESULT), so this issue goes back in the queue for one more try. Transcript: $RUN_URL (Artifacts).$note"
fi

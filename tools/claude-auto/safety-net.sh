#!/usr/bin/env bash
# After the worker: if it left neither a PR nor a comment since this job started, say so on the issue and put the issue
# back in the queue once (claude-retry); a second empty run leaves claude-tried on. In: ISSUE, RESULT, RUN_URL, START.
set -eu
start=${START:-$(date -u -d '-3 hours' +%Y-%m-%dT%H:%M:%SZ)}
prs=$(gh pr list --state all --search "$ISSUE in:body,title" --json createdAt \
  --jq "[.[] | select(.createdAt >= \"$start\")] | length")
branch=$(gh api "repos/$GH_REPO/git/matching-refs/heads/claude/issue-$ISSUE" --jq 'length')
comments=$(gh issue view "$ISSUE" --json comments --jq "[.comments[] | select(.createdAt >= \"$start\")] | length")
echo "since $start: PRs $prs, claude/issue-$ISSUE branches $branch, comments $comments, worker $RESULT"
if [ "$prs" -gt 0 ] || [ "$comments" -gt 0 ]; then exit 0; fi
labels=$(gh issue view "$ISSUE" --json labels --jq '[.labels[].name] | join(",")')
if [[ ",$labels," == *",claude-retry,"* ]]; then
  gh issue comment "$ISSUE" --body "Claude stopped again without a PR or a comment (worker: $RESULT), so this issue stays marked claude-tried. Transcript: $RUN_URL (Artifacts). Remove claude-tried and claude-retry to try once more."
else
  gh label create claude-retry --color fbca04 --description "Claude stopped once with nothing to show; one more try" --force > /dev/null
  gh issue edit "$ISSUE" --remove-label claude-tried --add-label claude-retry > /dev/null
  gh issue comment "$ISSUE" --body "Claude stopped without a PR or a comment (worker: $RESULT), so this issue goes back in the queue for one more try. Transcript: $RUN_URL (Artifacts)."
fi

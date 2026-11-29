#!/usr/bin/env bash
# `bash tools/claude-auto/test.sh` (needs jq)
# shellcheck source=tools/claude-auto/rules.sh disable=SC2034
. "$(dirname "$0")/rules.sh"
fails=0
check() { # check EXPECT SPEC DAY HOUR
  if in_hours "$2" "$3" "$4"; then got=yes; else got=no; fi
  if [ "$got" != "$1" ]; then echo "FAIL: '$2' day $3 hour $4: got $got, want $1"; fails=$((fails + 1)); fi
}
check yes "" 3 4
check yes "always" 7 0
check yes "Mon-Fri 18-23" 1 18
check yes "Mon-Fri 18-23" 5 22
check no  "Mon-Fri 18-23" 5 23
check no  "Mon-Fri 18-23" 6 20
check no  "Mon-Fri 18-23" 3 17
check yes "Sat,Sun 9-22" 7 9
check no  "Sat,Sun 9-22" 1 10
check yes "Mon-Fri 18-23; Sat,Sun 9-22" 6 12
check yes "Mon-Fri 18-23; Sat,Sun 9-22" 2 19
check yes "Fri-Mon 10-12" 7 11   # range across the week's end
check no  "Fri-Mon 10-12" 3 11
check yes "Mon,Wed-Fri 8-9" 4 8
check no  "Mon,Wed-Fri 8-9" 2 8
check yes "Fri 22-2" 5 23        # past midnight: Friday evening...
check yes "Fri 22-2" 6 1         # ...and Saturday's early hours
check no  "Fri 22-2" 6 2
check no  "Fri 22-2" 5 21
check yes "Sun 23-1" 1 0         # Sunday night into Monday
check yes "Mon" 1 5              # no hours: all day
check yes "mon-fri 08-17" 2 8    # any case, leading zeros

WHO=friend VARS='{"CLAUDE_FRIEND_MAX_USAGE":"75","CLAUDE_MAX_USAGE":"85","CLAUDE_SKIP_LABELS":"story"}'
[ "$(setting MAX_USAGE 90)" = 75 ] || { echo "FAIL: own setting"; fails=$((fails + 1)); }
[ "$(setting SKIP_LABELS "")" = story ] || { echo "FAIL: shared setting"; fails=$((fails + 1)); }
WHO=owner
[ "$(setting MAX_USAGE 90)" = 85 ] || { echo "FAIL: shared fallback"; fails=$((fails + 1)); }
VARS=''
[ "$(setting MAX_USAGE 90)" = 90 ] || { echo "FAIL: default"; fails=$((fails + 1)); }

out=$(WHO=owner VARS='{"CLAUDE_OWNER_ENABLED":"false"}' GIVEN='' GITHUB_OUTPUT=/dev/stdout main 2>&1)
grep -q "ok=false" <<< "$out" || { echo "FAIL: switched off"; fails=$((fails + 1)); }
out=$(WHO=owner VARS='{"CLAUDE_OWNER_HOURS":"Mon 0-0"}' GIVEN=12 GITHUB_OUTPUT=/dev/stdout main 2>&1)
grep -q "ok=true" <<< "$out" || { echo "FAIL: by hand ignores hours"; fails=$((fails + 1)); }

P="- [ ] Nora's Claude is on
- [x] Aaron's Claude is on
- [X] Nora: start the next issue right away
- [ ] Pick user stories too"
out=$(PANEL="$P" NAME=Nora WHO=owner VARS='' GIVEN='' GITHUB_OUTPUT=/dev/stdout main 2>&1)
{ grep -q "ok=false" <<< "$out" && grep -q "chain=true" <<< "$out" && grep -q "skip=,claude-control,story" <<< "$out"; } \
  || { echo "FAIL: panel for Nora: $out"; fails=$((fails + 1)); }
out=$(PANEL="$P" NAME=Aaron WHO=friend VARS='{"CLAUDE_CHAIN":"false"}' GIVEN='' GITHUB_OUTPUT=/dev/stdout main 2>&1)
{ grep -q "ok=true" <<< "$out" && grep -q "chain=false" <<< "$out"; } \
  || { echo "FAIL: panel for Aaron (no box falls back to the variable): $out"; fails=$((fails + 1)); }

[ "$fails" -eq 0 ] && echo "claude-auto rules: all checks passed" || exit 1

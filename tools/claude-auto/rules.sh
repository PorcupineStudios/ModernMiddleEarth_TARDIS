#!/usr/bin/env bash
# The scheduled Claude run's settings (.github/workflows/claude-auto.yml), read from repository variables so they change
# without editing the workflow: `gh variable set NAME --body VALUE`. All settings: tools/claude-auto/README.md.
#
# In: WHO (owner or friend), VARS (the repository variables as JSON: ${{ toJSON(vars) }}), GIVEN (an issue number
# when started by hand). Out (to $GITHUB_OUTPUT): ok (true when this person's Claude may run now), max, model, skip,
# only, priority. Sourced by test.sh for its functions.

# a variable: this person's (CLAUDE_OWNER_X / CLAUDE_FRIEND_X), else the shared one (CLAUDE_X), else the default
setting() {
  local key=$1 default=$2 vars=${VARS:-}
  [ -z "$vars" ] && vars='{}'
  jq -r --arg p "CLAUDE_${WHO^^}_$key" --arg s "CLAUDE_$key" --arg d "$default" \
    '.[$p] // .[$s] // $d | tostring' <<< "$vars"
}

day_index() { # Mon -> 1 ... Sun -> 7
  case "${1,,}" in mon*) echo 1;; tue*) echo 2;; wed*) echo 3;; thu*) echo 4;; fri*) echo 5;; sat*) echo 6;; sun*) echo 7;;
    *) echo "bad day: $1" >&2; return 1;; esac
}

# in_hours SPEC DAY HOUR: is weekday DAY (1-7) at HOUR (0-23) inside SPEC? SPEC is rules separated by ';', each
# "<days> <from>-<to>": days a list or range (Mon-Fri, Sat,Sun, Mon,Wed-Fri), hours from inclusive to exclusive (18-23 is
# 18:00 to 22:59; 22-2 runs past midnight and counts as the day it started). Empty or "always": always.
in_hours() {
  local spec=$1 day=$2 hour=$3 rule days hours from to part a b d prev
  [ -z "${spec// /}" ] || [ "${spec,,}" = always ] && return 0
  IFS=';' read -ra rules <<< "$spec"
  for rule in "${rules[@]}"; do
    read -r days hours <<< "$rule"
    [ -z "$days" ] && continue
    if [ -z "$hours" ]; then hours=0-24; fi
    from=${hours%-*}; to=${hours#*-}
    from=$((10#$from)); to=$((10#$to))
    prev=$(( day == 1 ? 7 : day - 1 ))
    IFS=',' read -ra parts <<< "$days"
    for part in "${parts[@]}"; do
      a=$(day_index "${part%-*}") || return 2
      b=$(day_index "${part#*-}") || return 2
      for ((d = a; ; d = d % 7 + 1)); do
        if [ "$from" -lt "$to" ]; then
          [ "$d" -eq "$day" ] && [ "$hour" -ge "$from" ] && [ "$hour" -lt "$to" ] && return 0
        else # past midnight: the evening of day d, or the early hours of the day after it
          [ "$d" -eq "$day" ] && [ "$hour" -ge "$from" ] && return 0
          [ "$d" -eq "$prev" ] && [ "$hour" -lt "$to" ] && return 0
        fi
        [ "$d" -eq "$b" ] && break
      done
    done
  done
  return 1
}

# box TEXT: "true"/"false" for the control panel's tick box whose text starts with TEXT, nothing if there's none
box() {
  local line
  line=$(grep -iE "^\s*[-*] \[[ xX]\] $1" <<< "${PANEL:-}" | head -n 1)
  [ -z "$line" ] && return 0
  grep -qE '\[[xX]\]' <<< "$line" && echo true || echo false
}

# The control panel: the open issue labelled claude-control (PANEL, its body). Its tick boxes win over the variables:
# "<name>'s Claude is on", "<name>: start the next issue right away", "Pick user stories too".
main() {
  local ok=true enabled hours tz day hour chain stories skip name=${NAME:-$WHO}
  enabled=$(box "$name's Claude is on"); [ -z "$enabled" ] && enabled=$(setting ENABLED true)
  chain=$(box "$name: start the next issue"); [ -z "$chain" ] && chain=$(setting CHAIN true)
  skip="$(setting SKIP_LABELS ""),claude-control"
  stories=$(box "Pick user stories too"); [ "$stories" = false ] && skip="$skip,story"
  hours=$(setting HOURS "")
  tz=$(setting TIMEZONE America/Chicago)
  day=$(TZ=$tz date +%u); hour=$(TZ=$tz date +%-H)
  if [ "${enabled,,}" = false ]; then
    ok=false; echo "::notice::$name's Claude is switched off (control panel issue, or CLAUDE_${WHO^^}_ENABLED)."
  elif [ -z "$GIVEN" ] && ! in_hours "$hours" "$day" "$hour"; then
    ok=false; echo "::notice::Outside $name's hours ($hours, $tz; now $(TZ=$tz date '+%a %H:%M'))."
  fi
  {
    echo "ok=$ok"
    max=$(setting MAX_USAGE 90)
    echo "max=$max"
    echo "week_max=$(setting WEEK_MAX_USAGE "$max")"
    echo "wait=$(setting WAIT_MINUTES 25)"
    echo "turns=$(setting MAX_TURNS 150)"
    echo "chain=$chain"
    echo "model=$(setting MODEL "")"
    echo "skip=$skip"
    echo "only=$(setting ONLY_LABELS "")"
    echo "priority=$(setting PRIORITY_LABELS "")"
  } >> "${GITHUB_OUTPUT:-/dev/stdout}"
}

[ "${BASH_SOURCE[0]}" = "$0" ] && main

#!/usr/bin/env bash
# The build and its tests. GitHub runs these same steps (.github/workflows/build.yml), so a Claude cloud session can
# run them in its own sandbox before it pushes, instead of waiting for GitHub.
#   ./ci.sh            the steps this branch's changes need (against origin/main, uncommitted work included)
#   ./ci.sh <step>...  only these: tracked selftest build tardis-world middle-earth-world, or a mod's folder (its GameTests)
#                      <mod>.<k> and middle-earth-world.<k> run one part of those (GitHub runs the parts side by side)
#   ./ci.sh plan       the steps GitHub runs for this branch, as JSON (build.yml's plan job)
# Logs: build/ci/<step>.log, and the game's GC log build/ci/<step>-gc.log
set -u
cd "$(dirname "$0")" || exit 1
mkdir -p build/ci

# every Gradle subproject but api, which has no GameTests of its own
all_mods=" $(echo $(grep '^include' settings.gradle | grep -oE "'[a-z_]+'" | tr -d "'" | grep -vx api)) "

# Parts that GitHub runs side by side, each on its own machine (2026-12-18: LOTR's GameTests took 8-10 minutes in one
# JVM and ran out of memory one run in seven; the Middle-earth world check took 10-12, 6 of them on the biome chunks).
# A mod's parts are batch-name patterns (api gametest/TestParts): part k runs the batches the k-th pattern matches, and
# the last part runs every batch that none of them match. Timings per batch: the "Running test batch" lines in a log.
declare -A PARTS=(
  [lotr]='weather;goblin_king_walk|delves|climate_.*|machines|wars'
)
ME_PARTS=3 # the Middle-earth world check: the biome chunks shared out over parts 0 and 1, the rest in part 2

# Every world check starts from this seed, so a check that passes keeps passing (random seeds failed it about one run
# in three on spots that differ by seed: Rivendell's fall, a corn field, tree leaves, 2026-12-08 to 12-18). CI_SEED=random
# for a new seed each run, or CI_SEED=<n> for another.
CI_SEED=${CI_SEED:--7069649666042699937}

# JVM options for every game run: stop at once on running out of memory (the server otherwise thrashes for up to 25
# minutes first), and log the heap after each collection (a file per JVM: Gradle's own JVMs pick these up too).
game_jvm() { # step (CI_GAME_JVM: more options for the game, e.g. a -D switch, from the Run workflow form)
  echo "-XX:+ExitOnOutOfMemoryError -Xlog:gc:file=$PWD/build/ci/$1-gc-%p.log:uptime ${CI_GAME_JVM:-}"
}

# Changed file names in, steps out. lotr also runs harness, whose GameTests load it (-PwithLotr).
steps_for() {
  local f steps=""
  while read -r f; do
    case $f in
      *.md) ;;
      api/* | gradle/* | gradlew | gradle.properties | settings.gradle | build.gradle | ci.sh | .github/workflows/build.yml)
        steps="$steps $all_mods tardis-world" ;;
      lotr/* | converter/*) steps="$steps lotr harness" ;;
      tardis/*) steps="$steps tardis tardis-world" ;;
      */*) case $all_mods in *" ${f%%/*} "*) steps="$steps ${f%%/*}" ;; esac ;;
    esac
  done
  echo tracked ${steps:+build $(printf '%s\n' $steps | sort -u)}
}

# Steps in (steps_for's), the steps GitHub runs out: a mod with parts as its parts, the Middle-earth world check's parts
# whenever LOTR's GameTests run, and without tracked and build (their own job).
expand() {
  local s k n out=""
  for s in $(cat); do
    case $s in
      tracked | build) ;;
      *)
        if [ -n "${PARTS[$s]:-}" ]; then
          n=$(($(tr -cd ';' <<< "${PARTS[$s]}" | wc -c) + 2))
          for ((k = 0; k < n; k++)); do out="$out $s.$k"; done
        else
          out="$out $s"
        fi
        if [ "$s" = lotr ]; then
          for ((k = 0; k < ME_PARTS; k++)); do out="$out middle-earth-world.$k"; done
        fi ;;
    esac
  done
  echo $out
}

# The steps GitHub runs for this commit (build.yml's plan job), as a JSON list: every step with "all" (main, and a run
# started by hand), else the steps the changes since the branch left origin/main need.
plan() { # "all", or nothing
  local steps base
  if [ "${1:-}" != all ] && base="$(git merge-base origin/main HEAD 2> /dev/null)"; then
    steps=$(git diff --name-only "$base" HEAD | steps_for)
  else
    steps=$(echo api/ | steps_for)
  fi
  printf '%s\n' $(echo "$steps" | expand) | jq -Rnc '[inputs | select(length > 0)]'
}

selftest() {
  [ "$(echo 'tracked build harness lotr tardis' | expand)" = \
    "harness lotr.0 lotr.1 lotr.2 middle-earth-world.0 middle-earth-world.1 middle-earth-world.2 tardis" ] || return 1
  [ "$(printf 'lotr/CLAUDE.md\ndocs/a.png\nREADME\n' | steps_for)" = "tracked" ] &&
    [ "$(printf 'tardis/build.gradle\n' | steps_for)" = "tracked build tardis tardis-world" ] &&
    [ "$(printf 'lotr/a.java\nringrealms/b.java\n' | steps_for)" = "tracked build harness lotr ringrealms" ] &&
    case "$(printf 'api/b.java\n' | steps_for) " in
      "tracked build "*"harness lotr "*"ringrealms "*"tardis tardis-world ") echo "selftest passed" ;;
      *) return 1 ;;
    esac
}

# We have no rights to LOTR's files (lotr/CLAUDE.md): the ones the port reads from the player's LOTR jar are
# gitignored (lotr/src/generated/resources/.gitignore, written by converter/LegacyAssetMap.java).
tracked() {
  local files
  files="$(git ls-files -ci --exclude-standard)" || return 1
  [ -z "$files" ] && return
  echo "::error::Tracked files that must not be committed:"
  echo "$files" | head -50
  return 1
}

# Every run starts from new worlds, as on a new GitHub runner. A run folder this script didn't make may hold someone's
# real worlds, so it is left alone and the step fails.
fresh_run() { # mod
  if [ -e "$1/run" ] && [ ! -e "$1/run/.ci" ]; then
    echo "$1/run was not made by ci.sh and may hold real worlds. Move it away, or use a new clone or worktree." >&2
    return 1
  fi
  rm -rf "$1/run/world" "$1/run/tardis-check" "$1/run/middle-earth-check"
  mkdir -p "$1/run" && touch "$1/run/.ci"
}

# The server can exit 0 after a mod loading crash, so in both of these the log has to say it passed.
# 8 GB heap: the default is a quarter of the RAM, and the LOTR tests ran out of 4 GB on 16 GB runners (2026-12-16).
# JAVA_TOOL_OPTIONS is added to, not replaced: a sandbox may keep its proxy settings there.
gametests() { # step (a mod, or <mod>.<k> for one part), Gradle arguments
  local step=$1 mod=${1%%.*} log=build/ci/$1.log filter=""
  shift
  case $step in *.*)
    local k=${step#*.} patterns i=0 p skip=""
    IFS=';' read -ra patterns <<< "${PARTS[$mod]:-}"
    if [ "$k" -lt "${#patterns[@]}" ]; then
      filter="-Dringbearer.gametest.only=${patterns[$k]}"
    elif [ "$k" -eq "${#patterns[@]}" ]; then
      for p in "${patterns[@]}"; do skip="${skip:+$skip|}$p"; done
      [ -n "$skip" ] && filter="-Dringbearer.gametest.skip=$skip"
    else
      echo "$mod has no part $k" >&2; return 2
    fi ;;
  esac
  fresh_run "$mod" || return
  heap_watch "$step" &
  local watch=$!
  stall_watch "$log" &
  local stall=$!
  JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Xmx8g $(game_jvm "$step") $filter" \
    ./gradlew ":$mod:runGameTestServer" "$@" --stacktrace 2>&1 | tee "$log"
  kill "$watch" "$stall" 2>/dev/null
  grep -E "gametest parts|harness-metrics" "$log"
  grep -E "All [0-9]+ required tests passed" "$log"
}

# With CI_HEAP_WATCH=1, the game JVM's biggest classes on the heap every 90 s (build/ci/<step>-heap.log), to find what
# fills it when a run runs out of memory. Each look is a full collection, so it slows the run a little.
heap_watch() { # step
  [ "${CI_HEAP_WATCH:-}" = 1 ] && command -v jcmd > /dev/null || return 0
  local out=build/ci/$1-heap.log pid
  while sleep 90; do
    for pid in $(jcmd -l | grep -vE "org\.gradle|sun\.tools|jdk\.jcmd" | cut -d' ' -f1); do
      { echo "=== $(date -u +%T) pid $pid"; jcmd "$pid" GC.class_histogram 2>&1 | head -22; } >> "$out"
    done
  done
}

world() { # step, mod, text that means it passed, JVM options, server.properties lines
  local step=$1 log=build/ci/$1.log mod=$2 passed=$3 jvm=$4 seed=""
  shift 4
  fresh_run "$mod" || return
  echo "eula=true" > "$mod/run/eula.txt"
  [ "$CI_SEED" != random ] && seed="level-seed=$CI_SEED"
  printf '%s\n' online-mode=false $seed "$@" > "$mod/run/server.properties"
  JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} $jvm $(game_jvm "$step")" ./gradlew ":$mod:runServer" --stacktrace 2>&1 | tee "$log"
  grep -E "\[worldcheck\]|WORLDCHECK|crash site" "$log"
  grep -q "$passed" "$log"
}

# When no new test batch has started for 3 minutes (a batch takes seconds), what the game is doing goes into the job's
# own log, which GitHub shows without downloading anything: the server thread's stack and the heap's biggest classes,
# again every 3 minutes while it stays stuck. (2026-12-18: one LOTR batch near road_works sometimes never ends, and the
# heap fills until the JVM runs out of memory 6 to 25 minutes later.)
stall_watch() { # log
  command -v jcmd > /dev/null || return 0
  local log=$1 seen=-1 n quiet=0 pid
  while sleep 30; do
    n=$(grep -c "Running test batch" "$log" 2>/dev/null); n=${n:-0}
    if [ "$n" != "$seen" ]; then seen=$n quiet=0; continue; fi
    [ "$n" -gt 0 ] || continue
    quiet=$((quiet + 30))
    [ $((quiet % 180)) -eq 0 ] || continue
    for pid in $(jcmd -l 2> /dev/null | grep -vE "org\.gradle|sun\.tools|jdk\.jcmd" | grep -oE "^[0-9]+"); do
      echo "[stall] no new test batch for ${quiet}s: $(grep "Running test batch" "$log" | tail -1 | grep -o "batch .*")"
      jcmd "$pid" Thread.print 2>&1 | awk '/^"Server thread"/{on=1} on&&/^$/{exit} on' | head -60 | sed 's/^/[stall] /'
      jcmd "$pid" GC.heap_info 2>&1 | head -8 | sed 's/^/[stall] /'
      jcmd "$pid" GC.class_histogram 2>&1 | head -25 | sed 's/^/[stall] /'
    done
  done
}

run_step() {
  case $1 in
    tracked | selftest) "$1" ;;
    build) ./gradlew build --stacktrace 2>&1 | tee build/ci/build.log; return "${PIPESTATUS[0]}" ;;
    # A horse pulling a real Aeronautics wagon on flat, uphill, downhill and side slopes, turning; the measurements are
    # in the log ([harness-metrics]) and in harness/run/harness-metrics/; -PwithLotr adds the LOTR animals
    harness) gametests harness -PwithLotr ;;
    # Ring Realms: phase 1 (a season unseen, starvation, rules, the 100-colonist budget) and phase 2 (research, machine
    # posts); with Create so its patch is tested too
    ringrealms) gametests ringrealms -PwithCreate ;;
    # with Ring Realms, as in the pack: some creatures take its colonists
    tardis) gametests tardis -PwithRingRealms ;;
    # A dedicated server: the crash site, its police box, and its interior in the interior dimension.
    tardis-world) world "$1" tardis "TARDIS WORLDCHECK PASSED" -Dtardis_rb.worldcheck=true level-name=tardis-check ;;
    # A new normal world on a dedicated server (Middle-earth is its own dimension and the start world): WorldCheck logs
    # the spawn and stops it. It generates ~200 far-apart chunks (side by side since 2026-11-28) plus structures in one
    # tick: watchdog off (max-tick-time=-1), 10 GB heap (6 GB ran out saving them once the world went up to y 640,
    # 2026-11-15; runners have 16 GB).
    middle-earth-world) world "$1" lotr "WORLDCHECK PASSED" "-Dlotr_port.worldcheck=true -Xmx10g" \
      level-name=middle-earth-check max-tick-time=-1 ;;
    # one part of it (lotr WorldCheck: the biome chunks are shared out over every part but the last, which does the rest)
    middle-earth-world.[0-9]*)
      [ "${1#*.}" -lt "$ME_PARTS" ] || { echo "The Middle-earth world check has $ME_PARTS parts" >&2; return 2; }
      world "$1" lotr "WORLDCHECK PASSED" "-Dlotr_port.worldcheck=true -Dlotr_port.worldcheck.part=${1#*.}/$ME_PARTS -Xmx10g" \
        level-name=middle-earth-check max-tick-time=-1 ;;
    harness.* | ringrealms.*) echo "Run $1 as ${1%%.*}: it has no parts" >&2; return 2 ;;
    *) case $all_mods in
        *" $1 "* | *" ${1%%.*} "*) gametests "$1" ;;
        *) echo "Unknown step: $1 (the list is at the top of ci.sh)" >&2; return 2 ;;
      esac ;;
  esac
}

if [ "${1:-}" = plan ]; then
  plan "${2:-}"
  exit
fi

if [ $# -eq 0 ]; then
  git fetch -q origin main || echo "Could not fetch origin/main: comparing with the copy here." >&2
  if base="$(git merge-base origin/main HEAD)"; then
    set -- $({ git diff --name-only "$base"; git ls-files -o --exclude-standard; } | steps_for)
  else # a shallow clone: no common commit to compare with
    set -- $(echo api/ | steps_for)
  fi
  echo "Steps: $*"
  case " $* " in *" lotr "*)
    echo "Left to GitHub: middle-earth-world (10 minutes and a 10 GB heap in one JVM; here: ./ci.sh middle-earth-world)" ;;
  esac
fi

# A download that the server refused or dropped (Maven Central answers 429 when a dozen jobs start at once) fails a
# step before any test runs; that step is run again, up to twice, a minute apart. A test that fails is never rerun.
download_failed() { # step
  grep -qE "status code (429|5[0-9][0-9])|Could not (GET|HEAD|download|resolve) .*(https?://|Connection|timed out)|Connection reset|Read timed out|Remote host terminated the handshake" \
    "build/ci/$1.log" 2>/dev/null && ! grep -qE "Running test|tests are now running|\[worldcheck\]" "build/ci/$1.log"
}

failed=""
for step in "$@"; do
  echo "=== $step"
  run_step "$step" && continue
  for wait in 60 60; do
    download_failed "$step" || break
    echo "=== $step: a download failed before any test ran, running it again in $wait s"
    sleep "$wait"
    run_step "$step" && continue 2
  done
  failed="$failed $step"
  [ "$step" = build ] && break # nothing after it can pass
done
[ -z "$failed" ] && echo "CI PASSED: $*" && exit
echo "CI FAILED:$failed (logs in build/ci/)"
exit 1

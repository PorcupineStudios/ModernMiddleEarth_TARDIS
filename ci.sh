#!/usr/bin/env bash
# The build and its tests. GitHub runs these same steps (.github/workflows/build.yml), so a Claude cloud session can
# run them in its own sandbox before it pushes, instead of waiting for GitHub.
#   ./ci.sh            the steps this branch's changes need (against origin/main, uncommitted work included)
#   ./ci.sh <step>...  only these: tracked selftest build tardis-world middle-earth-world, or a mod's folder (its GameTests)
# Logs: build/ci/<step>.log
set -u
cd "$(dirname "$0")" || exit 1
mkdir -p build/ci

# every Gradle subproject but api, which has no GameTests of its own
all_mods=" $(echo $(grep '^include' settings.gradle | grep -oE "'[a-z_]+'" | tr -d "'" | grep -vx api)) "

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

selftest() {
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
gametests() { # mod, Gradle arguments
  local mod=$1 log=build/ci/$1.log
  shift
  fresh_run "$mod" || return
  JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Xmx8g" ./gradlew ":$mod:runGameTestServer" "$@" --stacktrace 2>&1 | tee "$log"
  grep "harness-metrics" "$log"
  grep -E "All [0-9]+ required tests passed" "$log"
}

world() { # step, mod, text that means it passed, JVM options, server.properties lines
  local log=build/ci/$1.log mod=$2 passed=$3 jvm=$4
  shift 4
  fresh_run "$mod" || return
  echo "eula=true" > "$mod/run/eula.txt"
  printf '%s\n' online-mode=false "$@" > "$mod/run/server.properties"
  JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} $jvm" ./gradlew ":$mod:runServer" --stacktrace 2>&1 | tee "$log"
  grep -E "\[worldcheck\]|WORLDCHECK|crash site" "$log"
  grep -q "$passed" "$log"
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
    # A dedicated server: the crash site, its police box, and its interior in the interior dimension.
    tardis-world) world "$1" tardis "TARDIS WORLDCHECK PASSED" -Dtardis_rb.worldcheck=true level-name=tardis-check ;;
    # A new normal world on a dedicated server (Middle-earth is its own dimension and the start world): WorldCheck logs
    # the spawn and stops it. It generates ~200 far-apart chunks (side by side since 2026-11-28) plus structures in one
    # tick: watchdog off (max-tick-time=-1), 10 GB heap (6 GB ran out saving them once the world went up to y 640,
    # 2026-11-15; runners have 16 GB).
    middle-earth-world) world "$1" lotr "WORLDCHECK PASSED" "-Dlotr_port.worldcheck=true -Xmx10g" \
      level-name=middle-earth-check max-tick-time=-1 ;;
    *) case $all_mods in
        *" $1 "*) gametests "$1" ;;
        *) echo "Unknown step: $1 (the list is at the top of ci.sh)" >&2; return 2 ;;
      esac ;;
  esac
}

if [ $# -eq 0 ]; then
  git fetch -q origin main || echo "Could not fetch origin/main: comparing with the copy here." >&2
  if base="$(git merge-base origin/main HEAD)"; then
    set -- $({ git diff --name-only "$base"; git ls-files -o --exclude-standard; } | steps_for)
  else # a shallow clone: no common commit to compare with
    set -- $(echo api/ | steps_for)
  fi
  echo "Steps: $*"
  case " $* " in *" lotr "*)
    echo "Left to GitHub: middle-earth-world (about 9 minutes and a 10 GB heap; here: ./ci.sh middle-earth-world)" ;;
  esac
fi

failed=""
for step in "$@"; do
  echo "=== $step"
  run_step "$step" && continue
  failed="$failed $step"
  [ "$step" = build ] && break # nothing after it can pass
done
[ -z "$failed" ] && echo "CI PASSED: $*" && exit
echo "CI FAILED:$failed (logs in build/ci/)"
exit 1

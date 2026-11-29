# Scheduled Claude settings

## The easy way: the control panel issue

The pinned issue labelled `claude-control` ("Claude control panel") has tick boxes. Open it, click Edit (or tick the
boxes straight on the page, which works on the phone app too) and save; the next run follows them:

- `Nora's Claude is on` / `Aaron's Claude is on`: untick to pause that person's Claude.
- `Nora: start the next issue right away` / `Aaron: ...`: ticked, a finished issue starts the next one at once;
  unticked, it waits for the half-hour schedule.
- `Pick user stories too`: unticked, scheduled runs only take bugs and other non-story issues. A story still runs when
  you start it by hand: Actions > Claude (scheduled) > Run workflow, pick whose Claude, type its issue number.

A tick box overrides the matching variable below; delete a line and the variable (or its default) applies again.
Claude never picks the control panel itself.

## Every setting

`.github/workflows/claude-auto.yml` reads these repository variables on every run, so changes apply from the next run
without editing the workflow. Set one with `gh variable set NAME --body VALUE`, remove it with `gh variable delete NAME`,
or use Settings > Secrets and variables > Actions > Variables.

Each setting can be given for one person (`CLAUDE_OWNER_<KEY>` or `CLAUDE_FRIEND_<KEY>`) or for both (`CLAUDE_<KEY>`).
The person's own value wins, then the shared one, then the default.

| Key | Default | What it does |
|---|---|---|
| `ENABLED` | `true` | `false` switches that person's Claude off (runs still start, then stop at once). |
| `HOURS` | always | When scheduled runs may start, e.g. `Mon-Fri 18-23; Sat,Sun 9-22`. Rules split by `;`, each `<days> <from>-<to>` in whole hours, `to` not included; `22-2` runs past midnight. Days: `Mon-Fri`, `Sat,Sun`, `Mon,Wed-Fri`; no hours means all day. A run started by hand on an issue ignores this. |
| `TIMEZONE` | `America/Chicago` | The time zone `HOURS` is read in (any tz name, e.g. `Europe/London`). |
| `MAX_USAGE` | `90` | Start nothing while the 5-hour or weekly window is at this percent or more. |
| `WEEK_MAX_USAGE` | `MAX_USAGE` | A separate limit for the weekly window only; `MAX_USAGE` then covers the 5-hour one. |
| `WAIT_MINUTES` | `25` | If the blocking window resets within this many minutes, wait for it instead of skipping. |
| `MODEL` | the action's default | Model for the worker, e.g. `claude-sonnet-5-5`. |
| `MAX_TURNS` | `150` | Most turns the worker may take on one issue. |
| `CHAIN` | `true` | After a scheduled run works an issue, start the next run right away instead of waiting for the half hour. `false` waits. |
| `SKIP_LABELS` | none | Comma list: never pick an issue with any of these labels, e.g. `story,question`. |
| `ONLY_LABELS` | none | Comma list: pick only issues with at least one of these labels. |
| `PRIORITY_LABELS` | none | Comma list in order: issues with an earlier label go first, e.g. `crash,bug`. Reserved `for:<name>` issues still come before all of these. |

Other variables: `CLAUDE_OWNER_NAME`, `CLAUDE_FRIEND_NAME` (names on labels and PRs), `CLAUDE_ORGANIZER_MODEL`.

Examples:

```
gh variable set CLAUDE_FRIEND_HOURS --body "Mon-Fri 9-17"
gh variable set CLAUDE_OWNER_MAX_USAGE --body 75
gh variable set CLAUDE_PRIORITY_LABELS --body "crash,bug"
gh variable set CLAUDE_OWNER_ENABLED --body false
```

Test the rules: `bash tools/claude-auto/test.sh` (needs jq).

# northstar-mcp

The Northstar task list as an MCP server. It signs in **as you** with Firebase and talks to
Firestore over REST, so `firestore.rules` applies exactly as it does to the phone. There is no
service account and no `firebase-admin`.

Runtime rules it obeys:

- Only the fields `Codec.kt` writes are ever written. A test parses `Codec.encode(Task)` and fails
  when the app adds a field.
- Calendar dates are `yyyy-MM-dd`; due times are `HH:mm`; instants are ISO timestamps.
- Priority is **1–4, with 1 the highest and 4 = none** (the inverse of many tools).
- Trash is reversible for 30 days. No tool can hard-delete or empty the trash.
- Agents only see tasks tagged `#claude` (configurable), so opting in is a normal tag you can add
  and remove on the phone.

## Install

Requires Node ≥ 20.

```sh
cd mcp
npm ci
npm run build
```

## Sign in once

`login` asks for your email and password, signs in with the Firebase web key the Android app
already uses, and stores **only a long-lived refresh token**:

```sh
node dist/cli.js login
```

- Config: `~/.config/northstar-mcp/config.json`, mode `0600` (directory `0700`).
- Your password is never saved or logged.
- The token is revocable: change your password or sign out all devices, then run `login` again.
- The API key and project id are discovered from `android/app/google-services.json` (or
  `android/local.properties`); `NORTHSTAR_API_KEY` / `NORTHSTAR_PROJECT_ID` override them.

Check who you are and what is waiting:

```sh
node dist/cli.js check
```

It prints your account, open/overdue/Inbox counts, and every open task tagged for the agent,
marking which are on Today.

## Run

```sh
node dist/cli.js serve     # stdio, for a harness that launches a child process
node dist/cli.js http      # Streamable HTTP on 127.0.0.1:7341/mcp
node dist/cli.js smoke     # end-to-end probe that cleans up after itself
```

`smoke` creates a uniquely tagged task, reads it back, picks it, claims it twice, comments,
completes, trashes and restores it, checks the activity cap, then hard-deletes the probe. The
hard delete exists only in that cleanup path — no MCP tool exposes it.

### Environment

| Variable | Default | Meaning |
|---|---|---|
| `NORTHSTAR_MCP_CONFIG` | `~/.config/northstar-mcp/config.json` | Refresh-token file |
| `NORTHSTAR_API_KEY` | discovered | Firebase web API key |
| `NORTHSTAR_PROJECT_ID` | discovered | Firebase project id |
| `NORTHSTAR_AGENT` | `claude` | `device` name on Activity entries |
| `NORTHSTAR_TAG` | = agent | The ordinary tag that opts tasks in |
| `NORTHSTAR_TZ` | machine zone | **The calendar zone.** Set it in Docker |
| `NORTHSTAR_MCP_TOKEN` | — | Bearer token required by HTTP mode |
| `HOST` / `PORT` | `127.0.0.1` / `7341` | HTTP bind |

**Time zone matters.** "Today" is your local date. A container is UTC unless told otherwise, so
set `NORTHSTAR_TZ=Asia/Kolkata` (or `TZ`) or the agent's Today will disagree with the phone's
around midnight.

## Tools

Names are exposed by harnesses as `mcp__northstar__<tool>`. Every `id` accepts a unique prefix of
at least four characters; ambiguous prefixes list the matches.

### Read

| Tool | What it returns |
|---|---|
| `list_tasks` | The app's views: `today` (north star / from earlier / today / this evening / coming up), `inbox`, `upcoming`, `anytime`, `someday`, `logbook`, `trash`, `all`. Narrow by project, area, or any `FilterQuery` (`query: "@claude priority:>=p2"`). Compact rows. |
| `get_task` | The detail screen: Markdown notes, all dates, checklist, subtasks, recurrence described in words, reminders, attachment names, full Activity. |
| `search_tasks` | The app's own `FilterQuery`: words, `"phrases"`, `#project-or-area`, `@tag`, `priority:>=p2`, `due:<today`, `due:<=7d`, `start:`, `deadline:`, `is:open\|done\|someday\|…`, `has:checklist\|notes\|…`, `no:date`, `NOT`/`-`, `AND`, `OR`, parentheses. Or `filter: "<saved filter name>"` to run one of your saved filters (combined with `query` if both are given). Parse errors carry a position. |
| `list_structure` | Areas, projects (colour, deadline, sections, layout, open/done progress), saved filters, and tag counts. |
| `pick_task` | The agent queue in exactly the Today screen's order, filtered to your tag. `scope:"all"` adds Anytime and Inbox. Claimed tasks are skipped unless `include_claimed`. |

### Write

| Tool | What it does |
|---|---|
| `claim_task` | Appends `Claimed by <agent>` to Activity. Visible, not exclusive. Claiming twice is a no-op. |
| `release_task` | Appends `Released` (plus an optional comment). |
| `add_comment` | Appends a comment to Activity. Never changes state. |
| `complete_task` / `skip_task` | The app's completion. A recurring task advances the series: next due is created, `start`/`deadline` shift, checklist resets, `occurrences` increments. |
| `reopen_task` | Back to open, clears `completedAt`, logs `Reopened`. |
| `create_project` | Creates a project with area, colour, notes, deadline, layout (`list`/`board`/`calendar`) and ordered sections. Appends to Browse like the phone. |
| `create_task` | The New task screen's fields, including project/area/section, parent (one level of subtasks), tags, checklist, recurrence and reminders. Appends to the end of its list. |
| `update_task` | Those fields plus `move_to_today`/`move_to_tomorrow`, `clear_dates`, move to a project/area/section, add/remove tags, `someday`. |
| `recurrence_task` | Set a repeat (frequency, interval, schedule vs after-completion, weekdays, monthly day or nth weekday, end never/date/count), or `recurrence: null` to stop. |
| `reminder_task` | Replace reminders with relative (`before` minutes) or absolute (`date` + `time`) ones; `[]` clears them. |
| `checklist_task` | Add, rename, toggle, remove or replace checklist items (cap 200). |
| `trash_task` / `restore_task` | Reversible trash. `trash_task` requires `confirm:true`. |
| `set_north_star` | `id` makes it today's north star (replacing the current one; setting it again is a no-op); `clear:true` removes today's. |

## Pick my task

`pick_task` is `Views.todayView`, filtered. Eligibility: open, not Someday, not hidden by `start`,
and carrying the agent tag. Order:

1. North star
2. From earlier (due date, priority, order)
3. Today (`todayOrder`, priority, due time, order, creation)
4. This evening
5. Coming up (deadline within 2 days)

If tagged tasks exist but none are on Today, it returns a note (and counts for Inbox/Anytime/future
dates) instead of silently reaching into lists you did not offer; retry with `scope:"all"`.

`claim_task` makes a claim visible in Activity but does not reserve the task. Two agents on one
account can both claim it; single-agent use is the design.

## Registration

### DSH

Append to `~/.dsh/profiles/desktop/cordis.patch.yml` (restart DSH afterwards; profile config is not
hot-reloaded):

```yaml
- insert:
    - id: mcp-northstar
      name: '@deepseek-ai/dsh-mcp-client'
      config:
        serverName: northstar
        transport: stdio
        command: node
        args: ['/absolute/path/to/northstar/mcp/dist/cli.js']
        failOnStartupError: false
```

DSH scrubs environment variables matching `/KEY|PASSWORD|SECRET|TOKEN/i` from stdio children, so do
**not** rely on `NORTHSTAR_API_KEY` or `NORTHSTAR_MCP_TOKEN` reaching `serve`; the config file carries
the login and the key is discovered from the checkout. For the Docker variant use
`transport: streamable-http`, `url: http://127.0.0.1:7341/mcp`, and pass the bearer header.

### OpenCode

```jsonc
{
  "mcp": {
    "servers": {
      "northstar": {
        "type": "local",
        "command": ["node", "/absolute/path/to/northstar/mcp/dist/cli.js", "serve"],
        "enabled": true
      }
    }
  }
}
```

### Claude Code

```sh
# stdio
claude mcp add northstar --scope user -- node /absolute/path/to/northstar/mcp/dist/cli.js serve

# or the long-running HTTP server
claude mcp add northstar --scope user --transport http http://127.0.0.1:7341/mcp \
  --header "Authorization: Bearer $NORTHSTAR_MCP_TOKEN"
```

## Docker

```sh
cd mcp
printf 'NORTHSTAR_MCP_TOKEN=%s\n' "$(openssl rand -hex 32)" > .env
docker compose up -d --build
docker compose logs -f
curl -s http://127.0.0.1:7341/health
```

The container mounts `~/.config/northstar-mcp` read-only and writes credentials only on the host.
It listens on `0.0.0.0:7341` inside the container but is published on `127.0.0.1`, and every
`/mcp` request needs the bearer token. `/health` is open. `docker-compose.yml` sets
`NORTHSTAR_TZ`; change it to your zone.

## Tests

```sh
npm test
```

This compiles and runs `node:test`:

- the Kotlin↔TypeScript field parity tests (parses `Codec.encode(Task)` and `Codec.encode(Project)` out of `Codec.kt`);
- wire round-trips and tolerant decoding;
- Today/Inbox/Upcoming/Anytime/Logbook/Trash/Project views;
- recurrence stepping and wording, and `afterComplete`;
- `pick_task` ordering, claims and the "outside Today" note;
- the `FilterQuery` port, including error positions;
- TaskOps parity (create, complete/skip, trash/restore, north star, activity cap);
- narrow-write behaviour against a FakeDb with Firestore commit semantics;
- the tool handlers through an in-memory MCP client (create → pick → claim → update → complete,
  recurrence, trash/restore, structure moves, north star, bad input);
- `shared/domain-cases.json`, also run by `./gradlew :core:domain:test`.

## Troubleshooting

| Symptom | Fix |
|---|---|
| `No Northstar login found…` | `node dist/cli.js login` |
| `sign-in expired or was revoked` | Password changed or session revoked; run `login` again |
| `Firestore refused access` | The signed-in uid is not the account the task path expects; `check` prints the uid |
| Wrong "today" | Set `NORTHSTAR_TZ` (Docker defaults to UTC) |
| `pick_task` finds nothing | Put `#claude` on a task and schedule it for Today |
| DSH tools missing | Restart DSH; profile config is read at start |

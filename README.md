# Northstar

A task manager built around one question: *what is the next most important thing?* Today, Inbox,
Upcoming, Anytime, Someday and a Logbook, with projects, areas, tags, repeats, reminders and
Markdown notes.

> [!IMPORTANT]
> **This is a self-hosted template, not a hosted service.**
>
> I built Northstar for my own use and publish the source so you can run your own copy.
>
> - There is **no public instance**, no sign-up, and no account you can use.
> - I **do not provide** Firebase credentials, API keys, or access to my project.
> - I **do not publish an APK** for general use. You build the app yourself.
> - It is provided **as-is**: no uptime, support, or update guarantee.
>
> To use sync you need a **Firebase project you own**. There is also a demo build that runs
> entirely in memory, so you can try the UI without Firebase. The steps below cover both.

**Status:** personal project. Android app, macOS desktop app and an optional MCP server.

## What's inside

- **Views** — Today (with rollover and review), Inbox (Process), Upcoming (Plan a day), Anytime,
  Someday, Logbook, Trash, plus areas, projects and tags
- **Projects** — List, Board and Calendar layouts; sections; saved filters with a builder; full
  search
- **Tasks** — priorities, start/deadline dates, time, custom repeat editor, relative and absolute
  reminders, Markdown notes, subtasks, checklists and an activity log
- **Quick Add** — a natural-language parser with live token highlighting
- **Keyboard-first** — completion choreography, swipe actions, drag to reorder, multi-select and a
  bulk bar
- **Insights** — weekly review, streaks, growth and forecasts
- **Import/export** — a documented transfer format shared by the Android and Mac apps
- **Reminders** — local notifications on both platforms
- **MCP server** — optional; exposes tasks tagged `#claude` to an agent, using your own Firebase
  login and the same rules

## Architecture

```
Android app ──┐
              ├──► your Firebase project
macOS app ────┘      ├─ Authentication (email + password)
                     ├─ Cloud Firestore
                     └─ Cloud Storage (attachments, chunked)
        │
        └── optional: MCP server (`mcp/`) ──► Firestore REST (same rules, no admin key)
```

Both clients talk to the same Firestore documents. The MCP server signs in as you with a refresh
token; it never uses a service account.

## Requirements

| | Required | Notes |
|---|---|---|
| JDK | 17 | Bundled with Android Studio |
| Android Studio | Latest stable | Or the command-line SDK |
| Android device | 8.0+ (`minSdk` 26) | `targetSdk` 36 |
| Firebase project | Yes, for sync | Auth + Firestore + Storage |
| Node.js | 20+ | macOS app and MCP server |
| Rust | Stable | macOS app (Tauri) |
| Xcode command line tools | Yes | macOS app |

Firebase's free Spark plan covers personal use for Auth and Firestore. **Storage requires Blaze**
for new projects; attachments need it. See [Firebase pricing](https://firebase.google.com/pricing).

## Build the Android app

```bash
git clone https://github.com/muthhukumar/northstar-oss.git
cd northstar-oss/android

# Recommended: change app/build.gradle.kts
#   applicationId = "com.muthukumar.northstar"
# to something you own, and register that ID in Firebase.

./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

**Try it without Firebase** — the demo variant uses an in-memory store with sample data and
installs beside the real app under a `.demo` application id:

```bash
./gradlew assembleDebug -Pbackend=demo
```

Release build, signed with **your** key — create a git-ignored `android/keystore.properties`:

```properties
storeFile=your-release.keystore
storePassword=…
keyAlias=…
keyPassword=…
```

then `./gradlew assembleRelease`.

## Build the macOS app

```bash
cd northstar/desktop
npm install
npm run app          # produces a .app bundle
```

It reads the Firebase API key and project id from `../android/app/google-services.json`. Override
them with `NORTHSTAR_API_KEY` and `NORTHSTAR_PROJECT_ID` if you prefer. The app is unsigned; on
first launch, right-click → Open.

## Connect your own Firebase project

1. Create a project at <https://console.firebase.google.com>.
2. **Add an Android app** using your `applicationId`.
3. Add your debug and release SHA-1/SHA-256 (`cd android && ./gradlew signingReport`).
4. Download `google-services.json` to `android/app/google-services.json`. It is git-ignored.
5. Enable **Authentication → Email/Password**.
6. Create **Firestore** in production mode.
7. Enable **Storage** if you want attachments (requires Blaze).
8. Deploy the rules:

   ```bash
   firebase login
   firebase use --add
   firebase deploy --only firestore:rules,storage
   ```

9. Build again.

**Do not** reuse my project. Its rules only allow my account.

## Optional: MCP server

The MCP server lets an agent work with tasks you tag `#claude`. It signs in as you and obeys the
same Firestore rules.

```bash
cd northstar/mcp
npm ci && npm run build
node dist/cli.js login      # stores only a refresh token
```

See `mcp/README.md` for the Docker setup and the `NORTHSTAR_MCP_TOKEN` requirement.

## Configuration

| Setting | Where | Default | Notes |
|---|---|---|---|
| `applicationId` | `android/app/build.gradle.kts` | `com.muthukumar.northstar` | Change it; must match your Firebase Android app |
| Firebase config | `android/app/google-services.json` | none | Yours, git-ignored |
| Backend | `-Pbackend=demo` / `firebase` | `firebase` | Demo is in-memory, no network |
| Firestore rules | `firestore.rules` | single-user | Review before sharing |
| Storage rules | `storage.rules` | single-user | Needed for attachments |
| MCP config | `~/.config/northstar-mcp/config.json` | none | Refresh token only |

## Data ownership

- **You own your data.** Tasks, notes and attachments live in your Firebase project.
- I cannot see or recover anything. There is no server of mine in the path.
- Use the in-app export before switching projects; Firestore is not a backup service.
- Trash is reversible for 30 days, then purged.
- If you let other people use your Firebase project, their data is your responsibility.

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| App opens in demo mode | Built with `-Pbackend=demo` | Build without it |
| `File google-services.json is missing` | Firebase not configured | Add `android/app/google-services.json` |
| `No matching client found for package name` | `applicationId` ≠ Firebase app | Re-register or fix the ID |
| `PERMISSION_DENIED` | Rules not deployed | `firebase deploy --only firestore:rules,storage` |
| Attachments fail | Storage not enabled / no Blaze | Enable Storage and billing |
| Mac app cannot sign in | Missing `google-services.json` at build time | Build after adding it, or set `NORTHSTAR_API_KEY` / `NORTHSTAR_PROJECT_ID` |
| MCP server exits at start | No `NORTHSTAR_MCP_TOKEN` | Create `mcp/.env` with a random token |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Demo and real builds differ by id | Uninstall the other variant |

## License

MIT. See [LICENSE](LICENSE). Bundled third-party assets and their licenses are listed in
[NOTICE](NOTICE).

The license covers the code. If you publish your own build, please use a different app name and
icon so users do not confuse it with mine.

## Security

Please **do not open public issues for vulnerabilities**. Report them privately with GitHub's
[private vulnerability reporting](../../security/advisories/new). I do not run a public instance,
so reports should be about the code itself.

Your real security boundary is your Firestore and Storage rules, not the Firebase config. The
config is embedded in every APK and is not a secret; lock the rules to your UID.

## Contributing

This is a personal project published as a template. **I am not accepting pull requests or feature
requests**, and issues are not monitored. Fork it and make it your own. That is what it is for.

# Northstar for Mac

Tauri 2 + Svelte 5 client for Northstar with the same features as the Android app (see `../design/README.md`).

- **Layout:** a sidebar (about 244 px, `⌘\` toggles it), a list pane that stretches, and a right pane (340–460 px). The right pane shows the task detail when a task is selected. Otherwise it shows context for the view: a day timeline and tomorrow (Today), a month calendar (Upcoming), Process (Inbox), project info, deadlines, and this week. On wide windows, rows line up their details in columns (container query at 820 px), so extra width carries information. Text inputs and forms keep a sensible max width. Quick Add is a 640 px sheet. Below about 1080 px the detail becomes a drawer.
- **Firestore:** talks to the same Firestore as the phone through REST and the Firebase Auth REST API (no SDK). The API key and project come from `../android/app/google-services.json` at build time; `NORTHSTAR_API_KEY` / `NORTHSTAR_PROJECT_ID` override them.
- **Domain code:** `src/lib/domain/` is ported from `../mcp/src` and the Kotlin app.
  - `parser.ts` is checked against `../shared/nlp-cases.json` (`npm run test:parser`).
  - `transfer.ts` ports Transfer.kt (export and import).
  - `insights.ts`, `reminders.ts` and `links.ts` port the matching phone logic.
- **Features:**
  - Views: Today (with rollover and review), Inbox (Process), Upcoming (Plan a day), Anytime, Someday, Logbook, Trash (Empty), plus areas, projects (List / Board / Calendar, sections), tags, saved filters with a builder, full search, Weekly review, Insights and Settings.
  - Detail: reminders, a custom repeat editor, attachments (Firestore chunks up to 10 MB, like the phone), and a "this occurrence or the whole series" prompt when moving a repeating task.
  - Lists: multi-select (⌘/⇧-click) with a bulk bar, and drag and drop to reorder, onto sidebar lists, board columns and calendar days.
  - System: link titles (fetched by Rust via curl), macOS notifications for reminders and morning planning, and export/import.
  - Account: sign in, create an account, password reset.
- **Session:** sign in with email and password, or reuse the northstar-mcp login. Only the refresh token is stored (`session.json`, mode 0600). Settings are per device (`localStorage` `ns.settings`), like the phone.
- **Window:** closing the window hides it, so reminders keep firing; clicking the Dock icon reopens it. AeroSpace floats it (`dev.muthukumar.northstar`).

Keys:

| Group | Keys |
|---|---|
| Create and find | `N` new · `⌘K` palette · `⌘F` search · `⌘1–7` views · `⌘\` sidebar · `⌘,` settings |
| Move and select | `↑↓` move · `⇧↑↓` / `⌘A` select |
| Act on tasks | `Space` complete · `T E M S` today, evening, tomorrow, someday · `D` date · `⇧M` move · `1–4` priority · `.` north star |
| Edit and undo | `⌘D` duplicate · `⌘⌫` delete · `⌘Z` undo · `⌘R` sync |

```bash
npm install
npm run tauri dev
./scripts/install-macos.sh "Northstar"   # /Applications/Northstar.app
```

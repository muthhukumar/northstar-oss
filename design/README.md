# Design

- **Language:** Northstar (`design/system/`), palette **Northstar** (true black + star gold)
- **Accent:** `#F2C14E` (Daylight ink `#8A6100`)
- **Mark:** `design/brand/northstar-mark.svg`
- **Idea:** a calm desk with one floating dock — the same island as on Android holds every view, search and capture.

## Desktop (Mac) — sidebar, panes that stretch (revised 30 Nov 2026)
The first build used direction 01 "Island" (`design/directions/01-island.html`): no sidebar, fixed centred columns. The user rejected the centred look and asked for a sidebar.

- **Sidebar** (~240): search, New task, the views (Inbox, Today, Upcoming, Anytime, Someday, Logbook, Trash), then areas → projects, tags and saved filters, with Review/Insights/Settings at the foot.
- **Panes stretch.** List pane flexes; a right pane (~400) always shows something: the task being edited, otherwise context (Today's day timeline and stats, a project's info). On wide windows nothing sits idle.
- **Inputs never stretch.** Quick Add is a centred 640 px sheet; forms and text inputs have max widths.

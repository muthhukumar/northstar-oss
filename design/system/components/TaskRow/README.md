# TaskRow
A task in a list: the check, a title that wraps to 2 lines, and one quiet metadata line.

**Consumer provides:** the task (title, dates, project, tags, priority, recurrence), density (`comfortable` 56dp / `compact` 36px), and handlers for complete, open, select, drag and swipe.

**Metadata line**, in this fixed order, showing only what's present: priority flag (P1–P3) · date (gold `accent-ink` if today, `danger` if overdue, `text-secondary` otherwise) · recurrence glyph · deadline flag · project dot + name (hidden inside that project) · tags · checklist progress `2/5` · attachment/notes glyphs.

| State | Treatment |
|---|---|
| default | `canvas` ground, no border; rows are separated by space only |
| pressed | 10% layer, scale 0.98 |
| focused (keyboard/D-pad, or the Mac's selected row) | `surface` ground |
| selected (multi-select) | `accent-soft` ground and a gold check-style selection mark |
| north star | `accent-soft` ground, pinned top, label "North star" |
| dragging | `overlay` + `elev-drag`, scale 1.03 |
| completing | strike-through draws at 120ms; the row holds for 1.2s, then collapses (`dur-base`) |
| overdue | the date turns `danger` and the row sits under "From earlier". The title never turns red |
| skeleton | shown only after 400ms of loading, shimmer off under reduced motion |

**Gestures (Android):** swipe right = complete (gold track), left = schedule, long left = delete (with Undo); long-press 300ms = lift for drag, or enter multi-select if released without moving.

**Compose:** `NsTaskRow` inside `LazyColumn` with `Modifier.animateItem()`, `SwipeToDismissBox` with custom thresholds, `sharedElement(key = "task-$id")` on the title and check. **Svelte:** `<TaskRow>` in `{#each}` with `animate:flip`; `view-transition-name` on the title.

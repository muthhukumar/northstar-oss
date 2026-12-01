# Key user flows

The core loop is **capture → organise → plan the day → complete → review**. Screen IDs refer to `04-ia.md`.
⟡ marks where a haptic fires.

## 1. Capture (target: under 2 seconds)
1. From anywhere: tap the capture button in the nav bar, the Quick Add widget, long-press the launcher icon →
   "New task", or share text/links into Northstar. **E1** opens with the keyboard up (≤150ms).
2. Type `Pay rent every 1st at 9am #home !p1`. Tokens highlight as you type, and the preview line shows
   *Pay rent · Every 1st of the month, 9:00 AM · P1*, with the destination **Home** in the bottom bar.
3. Enter → saved ⟡ ContextClick. The field clears and stays open for the next task. Swipe down to close.
4. Nothing is required: "call bank" with no tokens goes to Inbox.

*Edge cases:* an ambiguous date ("5/6") follows your locale and shows the resolved date in the preview; tap a
token → "Keep as text". Offline: saves locally, and the Firestore cache syncs later.

## 2. Organise (Inbox processing, about once a day)
1. Inbox **B3** shows unprocessed tasks, oldest at the bottom with a quiet age label ("3 days").
2. Per task: swipe left → **D3** date sheet ⟡ GestureThresholdActivate, or tap → **D1**, or long-press ⟡ LongPress
   → multi-select → **E2** bulk bar: Date · Move · Tag · Priority · More.
3. Move to… **E5** is a searchable list of areas and projects, recently used first.
4. Each action shows a snackbar with Undo (no dialogs). An empty Inbox shows "Inbox zero" (**J5**).

## 3. Plan the day (morning, about 1 minute)
1. Optional notification at your planning time (default 8:00): "Plan your day · 3 from earlier, 5 today."
2. Today **B1** opens with **From earlier** at the top if anything is overdue: "3 from earlier · Move all to
   today · Review".
   - *Move all to today*: one tap, done, with Undo.
   - *Review* → **E4**: each task as a card with **Today / Tomorrow / Pick date / Someday / Done** (one tap each),
     and swipes for speed. Nothing is ever moved without you choosing; an automatic rollover is an opt-in
     setting.
3. Long-press a task → "Make north star" (one per day). It pins to the top on gold.
4. Drag to reorder ⟡ LongPress on pickup, ⟡ SegmentTick per slot, ⟡ GestureEnd on drop. Drag a task
   onto the "Upcoming" tab and hold to drop it on a date.
5. Pull from Anytime: the button in the Today empty state, or the Today menu → "Add from Anytime" (a picker sheet).

## 4. Complete
1. Tap the circle ⟡ Confirm. Fill, tick, sparkle, strike-through, a 1.2s hold, then the row collapses, and the
   snackbar shows "Completed · Undo". Or swipe right past the threshold ⟡ GestureThresholdActivate.
2. **Recurring:** completing generates the next occurrence immediately.
   - *Fixed schedule* (every 1st): the next one is on the next scheduled date, even if you finished late.
   - *After completion* (every 3 days after done): the next one is 3 days from when you finished.
   - *Complete early* (before its date): counts for the current occurrence; the next one follows the schedule.
   - *Skip* (menu or swipe left → Skip): marks this occurrence skipped (shown in the Logbook as skipped, not
     done) and moves to the next.
3. **From a notification D7:** the action buttons **Done**, **Snooze** (1 hour) and **Later…** (opens the snooze
   sheet **D6**) work without unlocking for Done.
4. When the last task in Today is completed: the ring closes and the star glows ⟡ Confirm, then **B2** "All clear for today".

## 5. Edit a recurring task
1. Change the date, title or reminder of a recurring task → **D5** asks once: **This task only** /
   **This and all future**. It's not a confirmation; it chooses scope. The last choice is preselected.
2. "This task only" detaches the occurrence (marked `↻ edited`) and the series continues unchanged.

## 6. Reminders & snooze
1. Add a reminder in **D1** → **D6**: at the due time, or 10 min / 1 h / 1 day before, or a custom time.
   Multiple reminders are allowed. Reminders are scheduled locally with exact alarms (permission requested in
   setup **A5**, with an explanation; if denied, WorkManager fires them within about 10 minutes).
2. Notification **D7** → Snooze options: *In 1 hour · This evening (6 PM) · Tomorrow morning (9 AM) · This
   weekend · Pick…*. Each shows the actual time it resolves to.
3. Overdue tasks don't get re-notified unless you snooze them. **No nagging.**

## 7. Find
1. Browse → Search **F1**: as-you-type results over titles, notes, checklists and the Logbook, grouped by view.
   Filter chips: Has deadline · P1–P2 · No date · Completed.
2. "Save as filter" → **F2**, the builder: conditions (field · operator · value) in AND/OR groups, mirrored as
   a text query (`due:<=7d AND priority:p1 AND #work`). Both edit the same filter.

## 8. Review (weekly, Sunday evening, about 5 minutes)
1. Notification (optional): "Your week in review."
2. **G2** Weekly review is a guided pass: 1) Celebrate (done this week, the constellation) → 2) Inbox to zero →
   3) Stale projects (no activity for 14 days: Keep / Someday / Complete) → 4) Someday: anything to activate? →
   5) Next week preview.
3. **G1** Insights at any time: completions trend, streak (pauses are neutral), best time of day, areas
   balance. The only comparison is with your own 4-week average.

## 9. Sync conflicts & offline
1. Offline: **J3** banner "You're offline. Changes are saved on this phone." Everything works, including
   reminders.
2. On reconnect, Firestore merges by field. Different fields edited on two devices merge silently.
3. The same field changed on both devices while one was offline → the conflict banner on the task and in Today →
   **J4** compare: both values side by side, with their device and time → Keep phone / Keep Mac / Keep both
   (duplicates the task).

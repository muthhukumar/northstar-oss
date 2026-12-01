# Design principles

Six principles, in priority order. When two conflict, the higher one wins.

## 1. Capture in two seconds

The thought has to be saved before it fades. Every other feature comes second to capture.

- **Do:** the capture button is always reachable; Quick Add opens with the keyboard already up;
  natural language ("Pay rent every 1st at 9am #home !p1") replaces form fields; Enter saves
  and keeps the composer open for the next item.
- **Don't:** require a project, date or any field to save; show a modal that asks "where should
  this go?"; animate the composer for longer than 220ms before it takes input.
- **Budget:** cold start to typing ≤ 1.2s (Android widget/shortcut); in-app tap to typing ≤ 150ms.

## 2. Calm over busy

The screen shows what matters now and nothing else. Black space is a feature.

- **Do:** one gold element per region; metadata in one quiet line; progressive disclosure
  (details live in Task Detail, not on the row); counts only where they help you decide.
- **Don't:** badges on every nav item, colored backgrounds per project, more than one accent,
  or a toolbar with more than 3 actions.

## 3. No guilt

The app is on your side. Unfinished work is information, not failure.

- **Do:** overdue tasks roll into Today under "From earlier", with a one-tap "Move all to today";
  Insights compare you only with your own recent average, celebrate streaks without
  punishing breaks ("streak paused" rather than "streak lost"), and count rest days as rest.
- **Don't:** red badge counts, "you failed" language, a red X on missed days, or nagging
  re-notifications beyond the snooze you chose.

## 4. Fast and precise

It should feel instant and exact, like Linear.

- **Do:** optimistic updates (the UI changes before the server answers); offline-first (Firestore
  cache, local reminders); every list scrolls at 120Hz; keyboard parity on Mac (every action has a
  shortcut); gestures with clear thresholds and haptic confirmation on Android.
- **Don't:** spinners for local actions, blocking loaders on navigation, or animations that
  delay input (every transition can be interrupted).

## 5. Undo, don't ask

Confirmation dialogs make you slower and teach you to click "OK" without reading. Make every action reversible instead.

- **Do:** delete, complete, move and bulk-edit act immediately and show an **Undo** snackbar
  for 6s (8s for bulk). Trash keeps items for 30 days.
- **Don't:** "Are you sure?" dialogs. The only exceptions are actions with no undo: emptying
  Trash, deleting your account, and replacing all data on import.

## 6. One system, two native homes

Android and Mac share the same tokens, so they look like the same product, while each platform
behaves the way its users expect.

- **Android:** gestures, haptics, bottom sheets, predictive back, widgets, touch targets ≥ 48dp.
- **Mac:** sidebar, multi-pane, hover states, Cmd+K, menu bar quick add, keyboard focus everywhere.
- **Never:** hover-dependent features on Android, or swipe-only actions on Mac.

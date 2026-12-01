Northstar is a calm personal task manager on true black, with star gold as its only accent. These rules apply to Northstar and to every future app built on this system: change the accent and the marks, and keep the rest.

## Content fundamentals

- Write plainly, in the second person, in short sentences. No exclamation marks, no emoji in the UI.
- Name the result, not the mechanism: "Move all to today", "Moved to Trash · Undo".
- Never blame or shame. Overdue is "From earlier"; a broken streak is "Streak paused".
- Errors say what happened, what the app is already doing, and what you can do: "Couldn't upload “lease.pdf”. It's kept on this phone and will retry automatically."
- Use sentence case everywhere except `overline` labels, which are uppercase.

## Colour

- Start every screen on `canvas` (true black on Night). Put cards and focused rows on `surface`, sheets and menus on `raised`, and dialogs and the palette on `overlay`.
- Set text in `text`, metadata in `text-secondary`, and placeholders and timestamps in `text-tertiary`. All three reach at least 4.5:1 on `canvas`, `surface` and `raised` in both themes.
- Use `accent` only as a fill (completed check, primary button, capture button, progress, Today star, P1 flag). Use `accent-ink` for gold text or thin icons. Text on gold is always `on-accent` (black).
- Show at most one gold fill per region. Gold means now, focus, done or most important, and nothing else.
- Use `accent-soft` for selected and "today" grounds and for the north-star row.
- `danger` and `info` are status colours, always paired with a word or icon. Overdue dates use `danger`; offline, syncing and conflicts use `info`. Never use them for decoration.
- Priorities: P1 = `priority-1` (gold, filled flag), P2 = `priority-2`, P3 = `priority-3` (outline flags), P4 = none.
- Show `project-*` colours only as 8px dots, board column marks and calendar bars.
- Elevation on Night is a lighter surface plus a 1px `line` edge (`elev-1`–`elev-3`). Only a dragged row gets a real shadow (`elev-drag`).
- The focus ring is a solid 2px `focus-ring` with a 2px gap in the ground colour (≥ 3:1 on every surface).

## Type

- Use one family, Geist (with Geist Mono for parsed tokens and shortcuts), bundled in both apps. Fallback: `system-ui`. See the Typeface card.
- Android uses the comfortable scale (`display` … `numeral`); Mac uses the compact scale (`d-title` … `d-mono`).
- Task titles are `body` / `d-body`; the metadata line is `footnote` / `d-meta`; group labels are `overline`.
- Every changing number uses tabular figures.

## Space, shape, density

- Use the 4-point scale (`space-1` = 4 … `space-18` = 72). The Android gutter is `space-4`; the Mac pane gutter is `space-6`.
- Rows: `row-comfortable` (56) on Android, `row-compact` (36) on Mac. Touch targets are never below `touch-min` (48).
- Radii by role: `radius-xs` tags · `radius-sm` buttons and inputs · `radius-md` cards and rows · `radius-lg` capture button and composer · `radius-xl` sheets · `radius-full` checks and pills.

## Motion

- Durations: `dur-instant` press, `dur-fast` small toggles, `dur-base` list changes, `dur-slow` screens, `dur-deliberate` only for completion and celebrations.
- Springs (`components/bundle.css`, and `NsMotion` in Compose): `snappy` for UI, `bouncy` only for the completion pop and capture button, `gentle` for sheets, screens and reorder, `drag` for anything under a finger.
- Every animation can be interrupted. Exits run about 30% faster than entrances. Under reduced motion, use crossfades or no motion, and keep haptics.

## Iconography

- Use Lucide icons at a 1.75 stroke, 20px in rows and 24px in navigation, coloured `text` or `text-secondary`.
- The star mark (`assets/Logos/northstar-mark.svg`) is reserved for Today, the north-star task, empty states, the loading twinkle and the completion sparkle.

## Haptics (Android)

Completion = `Confirm` · undo = `ToggleOff` · swipe threshold = `GestureThresholdActivate` · long-press and drag pickup = `LongPress` · drag over a slot = `SegmentTick` · drop = `GestureEnd` · detent snap = `SegmentTick` · scrubbing = `SegmentFrequentTick` · switches = `ToggleOn`/`ToggleOff` · Quick Add save = `ContextClick` · error = `Reject`. The full table is in the System spec section.

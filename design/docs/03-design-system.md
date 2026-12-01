# Design system

Northstar's design system is meant to be reused by future apps: swap the accent and the
brand marks, and everything else (structure, states, motion, haptics, platform mapping) carries over.

## 0. Versions assumed (checked 14 Nov 2026; re-check when the build starts)

| Layer | Version | Note |
|---|---|---|
| Kotlin | 2.4.0 | 2.5 is still beta |
| Jetpack Compose BOM | 2026.09.00 (Compose 1.12.x, Material 3 included) | Shared element transitions, `animateItem`, and `HapticFeedbackType.Confirm`/`ToggleOn`/`GestureThresholdActivate` are all stable |
| Firebase Android BoM | 35.1.0 | Auth (email/password), Firestore with persistent cache |
| Firebase JS SDK | 12.18.x | `persistentLocalCache` + multi-tab manager |
| Tauri | 2.11.x | macOS: tray/menu-bar, global shortcut, notification plugins |
| Svelte | 5.57.x (runes) | SvelteKit 3 in SPA/static mode inside Tauri |
| Tokens pipeline | Style Dictionary 5 (DTCG-native) | Custom formats for Compose and CSS |
| Fonts | Geist + Geist Mono (SIL OFL) | Chosen 14 Nov 2026 |
| Icons | Lucide (ISC licence) | Generated to Android vector drawables and Svelte components |

## 1. Token architecture

```
design/tokens/northstar.tokens.json        ← single source (W3C DTCG 2025.10)
        │  Style Dictionary 5 (build phase)
        ├── android/…/design/tokens/NorthstarTokens.kt   (Colors, NsType, NsSpace, NsRadius, NsMotion)
        └── mac/src/lib/design/tokens.css                (CSS custom properties, --ns-*)
```

- **Three tiers.** *Primitives* (raw values) → *semantic roles* (`surface`, `accent-ink`,
  `danger`) → *component tokens*. Components only reference roles, never hex values, so a future app
  can change its brand by editing only the primitive and role layers.
- **Themes as modes.** `$value` holds the Night value, and the Daylight value lives in
  `$extensions["app.northstar.modes"].daylight`. The generator emits `NightColors`/`DaylightColors`
  (Kotlin) and `:root` / `[data-theme="daylight"]` (CSS).
- **Springs** are custom tokens (`dampingRatio`, `stiffness`). Compose uses them directly. CSS gets a
  pre-computed `linear()` easing plus a settle duration, simulated from the same physics, so both
  platforms move the same way.
- Sample outputs live in `design/tokens/samples/`.

## 2. Color

**Stance:** dark-first, true black, one accent. Daylight is optional and set in Settings (System ·
Night · Daylight). The default is Night, regardless of the system setting.

| Role | Night | Daylight | Rule |
|---|---|---|---|
| canvas | #000000 | #F7F7F5 | Every screen's ground |
| surface | #141416 | #FFFFFF | Cards, focused row, input wells |
| raised | #1C1C1F | #FFFFFF | Sheets, menus, Mac sidebar |
| overlay | #242428 | #FFFFFF | Command palette, dialogs, lifted row |
| line-subtle / line / line-strong | #1E1E22 / #2A2A2F / #5C5C66 | #EDEDEA / #E2E2DE / #8E8E88 | Hairlines / card edges / control borders (3:1) |
| text / -secondary / -tertiary | #EDEDEF / #A1A1AA / #8A8A93 | #111113 / #55555D / #6B6B73 | All ≥ 4.5:1 on canvas, surface, raised |
| accent (fill) | #F2C14E | #F2C14E | Check fill, primary button, FAB, progress |
| accent-ink | #F2C14E | #8A6100 | Gold *text* or thin icons (Daylight darkens it for 5.2:1) |
| accent-soft | #2A2312 | #FCF1D2 | Today cell, selected nav, north-star row |
| on-accent | #000000 | #000000 | Always black on gold (12.5:1) |
| danger / info | #FF6B5E / #7AB8FF | #B83025 / #2463B8 | Status only, always paired with a word or icon |

**Rules**
- **Gold budget:** at most one gold *fill* visible per region (a list, a sheet, a toolbar). Gold
  text is reserved for "today/now" dates and the active nav item.
- **Elevation without shadows on Night.** Shadows are invisible on black, so elevation =
  a lighter surface plus a 1px `line` edge (`elev-1..3`). Daylight uses soft shadows.
  The lifted drag row is the only Night element with a real shadow, so it visibly leaves the list.
- **Priorities are neutral, apart from P1.** P1 = gold flag, P2 = bright neutral, P3 = dim neutral,
  P4 = none. *Why:* red and orange priorities make the list look like an alarm board. Priority is
  importance, which is what gold already means. The flag's fill (filled for P1, outline for P2/P3)
  shows priority without relying on color.
- **Project colors** (8, tuned for each theme) appear only as 8px dots, board column marks and calendar
  bars, never as large fills.
- **Dynamic color: off.** Brand colors are always used, and only the themed launcher icon follows the wallpaper.
  *Why:* identical to the Mac app, and the gold-on-black identity *is* the product.
- **Contrast:** every text pair is ≥ 4.5:1 in both themes, verified by script.
  Focus ring, control borders and project dots are ≥ 3:1.

## 3. Typography

One family on both platforms, bundled in each app (~280 KB for Geist variable + Geist Mono).
**Geist** (chosen): narrow enough that more fits in a row, crisp at small sizes, and Geist Mono pairs
naturally with it for parsed Quick Add tokens and shortcuts. Fallback stack: `system-ui` (Roboto on Android, SF Pro on Mac).

| Style | Android (sp) | Mac (px) | Use |
|---|---|---|---|
| display | 34/40 · 600 · −0.7 | — | View titles |
| title-1 | 28/34 · 600 | d-title 22/28 | Task title in detail |
| title-2 | 22/28 · 600 | — | Sheet titles, project headers |
| title-3 | 17/24 · 600 | d-heading 15/20 | Section headers |
| body | 15/22 · 400 | d-body 13/18 | Task titles, notes |
| footnote | 13/18 | d-meta 12/16 | Metadata line |
| caption | 12/16 · 500 | — | Chips, timestamps |
| overline | 11/14 · 600 · +0.9 caps | d-overline 10/14 | Group labels |
| mono | 14/20 · Geist Mono 500 | d-mono 12/16 | NLP tokens, shortcuts |
| numeral | 48/52 · 600 · tabular | — | Insights hero numbers |

- All numbers that can change (counts, times, stats) use `tabular-nums` / `fontFeatureSettings = "tnum"`.
- **Font scaling:** Android respects system font scale up to 200%. Rows grow taller (never truncate
  titles to one line above 130%), and metadata wraps below the title.
- Task titles wrap to 2 lines in lists and are shown in full in detail.

## 4. Space, size, density

4-point grid: `space-0-5` 2 · `1` 4 · `2` 8 · `3` 12 · `4` 16 · `5` 20 · `6` 24 · `8` 32 · `10` 40 · `14` 56 · `18` 72.

| | Comfortable (Android default) | Compact (Mac default; Android option) |
|---|---|---|
| Task row min height | 56dp | 36px (Android compact: 48dp, so touch stays ≥ 48) |
| Row padding | 16 h / 12 v | 12 h / 8 v |
| Check → title | 12 | 8 |
| Screen gutter | 16 | 24 (pane) |
| Type | mobile scale | desktop scale |

Touch targets are ≥ 48×48dp even when the visual is smaller (the 22dp check gets a 48dp hit area).

## 5. Radius & elevation

| Token | px | Used for |
|---|---|---|
| radius-xs | 6 | Tags, small chips, Mac sidebar selection |
| radius-sm | 10 | Buttons, inputs, menu items |
| radius-md | 14 | Cards, selected/focused rows, banners |
| radius-lg | 18 | FAB, Quick Add composer, calendar day cells |
| radius-xl | 28 | Bottom-sheet top corners, dialogs |
| radius-full | 999 | Task circle, pills, switches |

Elevation levels: `elev-1` cards/inputs · `elev-2` menus, popovers, snackbar · `elev-3` sheets, dialogs,
command palette · `elev-drag` lifted row.

## 6. Iconography

- **Set:** Lucide, 1.75px stroke, round caps and joins, on a 24px grid (drawn at 20px in rows, 24px in nav).
- **Custom glyphs**, drawn to match Lucide's stroke: the *star mark* (Today, north star), the *task
  circle*, *repeat-after-completion* (a circular arrow with a check), *deadline* (a flag on a pole with a
  base), *start date* (a sunrise arc).
- Icons are always `text` or `text-secondary`. Gold is used only for the Today star, the P1 flag and the
  active nav icon.
- Every icon-only control has a label for TalkBack and VoiceOver, and a tooltip on Mac.

## 7. Interaction states (shared model)

Every interactive component implements these, in this order of precedence:

| State | Visual | Android | Mac |
|---|---|---|---|
| Default | — | ✓ | ✓ |
| Hover | text colour layer at 5% | — (never) | ✓ `@media (hover:hover)` |
| Pressed | 10% layer + scale 0.98 (rows, buttons), `instant` in, `snappy` spring out | ✓ | ✓ (mousedown) |
| Focused | 2px `focus-ring` + 2px gap in the ground colour | keyboard / D-pad only | `:focus-visible` |
| Selected | `accent-soft` ground or gold check (multi-select) | ✓ | ✓ |
| Disabled | content at 38%, no layer, no haptic | ✓ | ✓ |
| Loading | label kept (width stays), star twinkle replaces the icon after 400ms | ✓ | ✓ |
| Error | `danger` outline + message below, `Reject` haptic | ✓ | ✓ |

## 8. Core components

Each component lists its anatomy, variants and states. Live previews are in the published design system.

| Component | Variants | Notes |
|---|---|---|
| **Button** | primary (gold fill, black label), secondary (surface + line), ghost, destructive (danger text) | Height 48 (Android) / 32 (Mac). One primary per screen. |
| **Icon button** | standard, toggle | 48dp target, 20px icon; tooltip on Mac |
| **Capture button (FAB)** | — | 56dp, radius-lg, gold. On scroll down it shrinks to 48dp, and it never hides. Long-press → voice capture. |
| **Task check** | P1–P4, recurring, checklist-square | Circle 22dp; P1 ring is gold. Completion: see Motion §9.4 |
| **Task row** | list, board card, calendar chip; comfortable/compact | States: default, pressed, focused, selected (multi), dragging, completing, completed, overdue, north-star, skeleton |
| **Chip** | date, tag, project, priority, filter, NLP token | 32dp high (touch padded to 48). Filter chips toggle with the `snappy` spring |
| **Text field** | single, multiline (notes), search | Well = surface; focus = 1px `accent` bottom edge + caret gold |
| **Quick Add composer** | sheet (Android), panel (Mac, menu bar) | Live token highlighting: date → accent-ink, #tag → project color, !p1 → priority, @area → text-secondary, recurrence → info. A preview line shows the parsed result. |
| **Switch** | — | Track off = `line-strong` outline; on = gold with a black thumb |
| **Segmented control** | 2–4 segments | View switcher (List · Board · Calendar). Indicator slides with `snappy` |
| **Bottom sheet** | partial (50%), full | Detents snap with `gentle`; tick haptic on each detent |
| **Menu / popover** | — | elev-2; Mac shows shortcuts in d-mono |
| **Snackbar** | info, undo | Bottom, above the nav; Undo in accent-ink; 6s; swipe to dismiss. Never stacks: the newer one replaces the older |
| **Banner** | offline, syncing, conflict, error | Inline at the top of the list, info-soft/danger-soft ground; dismissible |
| **Nav bar (Android)** | 4 items + capture | Inbox · Today · Upcoming · Browse. Active = gold icon + label, no pill |
| **Sidebar item (Mac)** | view, project, area, tag, filter | 28px rows; selected = surface + gold icon |
| **Empty state** | per view | Star over horizon, one line, one action |
| **Skeleton** | row, card | Only after 400ms; shimmer off under reduced motion |
| **Progress ring** | today progress | 2px gold arc around the Today star in the header |
| **Command palette (Mac)** | — | Cmd+K, elev-3, fuzzy search over commands + tasks + views |
| **Date picker** | sheet (Android), popover (Mac) | Shortcuts first (Today, Tomorrow, This weekend, Next week, Someday), then calendar |

## 9. Motion system

### 9.1 Tokens
| Duration | ms | Use | Easing | Curve | Use |
|---|---|---|---|---|---|
| instant | 90 | press, hover | standard | (0.2, 0, 0, 1) | within-screen moves |
| fast | 150 | chips, check stroke | enter | (0.05, 0.7, 0.1, 1) | arrivals |
| base | 220 | row collapse, insert, snackbar | exit | (0.3, 0, 0.8, 0.15) | departures |
| slow | 300 | screen transitions | linear | — | progress only |
| deliberate | 420 | completion sparkle, onboarding | | | |

| Spring | dampingRatio | stiffness | CSS settle | Use |
|---|---|---|---|---|
| snappy | 0.9 | 700 | 350ms | chips, toggles, indicators, press release |
| bouncy | 0.55 | 500 | 621ms | completion pop, FAB release (the only bouncy things) |
| gentle | 1.0 | 380 | 510ms | sheets, screen + shared element, reorder settle |
| drag | 0.8 | 1500 | 253ms | finger-follow: drag, swipe, sheet drag |

Exits are about 30% faster than entrances. Everything can be interrupted, and springs pick up from
their current velocity.

### 9.2 Screen transitions
- **Android drill-in** (list → Task Detail, Browse → Project): shared X axis, the incoming screen
  slides 8% and fades in on `gentle`, and the outgoing screen fades to 0 over 150ms. **Predictive back** reverses
  it with your finger: the screen scales to 0.92 with radius-xl corners as you drag.
- **Tabs** (nav bar): crossfade 150ms, no slide. Tabs are peers, not a hierarchy.
- **Mac:** the main pane crossfades 150ms, and the detail pane slides in 12px from the right on `gentle`.
  Sidebar changes never animate the sidebar itself.

### 9.3 Shared element: task row → Task Detail
The check circle, title and metadata chips move from the row into the detail header
(`SharedTransitionLayout` + `sharedElement()` in Compose; View Transitions API
`view-transition-name: task-<id>` in WKWebView on Mac). The title grows from body to title-1 on `gentle`.
Other detail content fades in 60ms later (enter, 220ms).

### 9.4 Task completion (the signature moment)
| t (ms) | What happens |
|---|---|
| 0 | Tap → **Confirm haptic**; circle fills gold from the centre (scale 0→1, `bouncy`); circle scales 1→1.12→1 |
| 40 | Check stroke draws (fast, 150ms, path trim) |
| 60 | Four-point sparkle: 4 rays expand 0→10dp and fade (deliberate, 420ms). Shown only if motion is allowed |
| 120 | Title strike-through draws left→right (base); title and metadata fade to text-tertiary |
| 120 | Snackbar "Completed · Undo" slides up (if the row leaves the view) |
| 1200 | **Hold period** for undo-by-tapping-again. Then the row collapses (height → 0, base, standard) and the rows below move up via `animateItem` |
| Reduced motion | Fill + check appear instantly, no sparkle, row fades out at 1200ms |

*Why the 1.2s hold:* an instant disappearance makes you doubt what you tapped, and a mis-tap is
easy to fix while the row is still visible.

### 9.5 List reorder & drag
- Long-press 300ms → lift: scale 1.03, `elev-drag`, overlay surface, **LongPress haptic**.
- Neighbours move out of the way on `drag` spring; crossing each slot → **SegmentTick**.
- Drop → settles with `gentle`, **GestureEnd haptic**. Dropping on a date/list target in the sidebar or
  calendar → the target pulses once (accent-soft, 220ms).
- Insertions and removals in lists: `animateItem(fadeIn = enter/base, placement = gentle)`;
  Svelte: `animate:flip={{duration: 220}}` + `transition:fade`.

### 9.6 Swipe actions (Android)
- Right swipe = **Complete** (gold track), left swipe = **Schedule** (info track), long left swipe =
  **Delete** (danger track).
- Threshold at 30% of the width: the icon scales 0.8→1 and the track saturates, with a **GestureThresholdActivate** haptic. Swiping back
  below the threshold → GESTURE_THRESHOLD_DEACTIVATE (View API).
- Release past the threshold commits; the row flies out on `drag` and an Undo snackbar appears.

### 9.7 Reduced motion
With Android "Remove animations" or macOS "Reduce motion": no sparkle, no slides, no
shimmer, springs → 0ms or 120ms crossfades, and the shared element becomes a crossfade.
Haptics stay (they're not motion).

## 10. Haptics (Android)

Compose `LocalHapticFeedback` (`HapticFeedbackType.*`, Compose 1.8+). Where Compose has no type,
call `View.performHapticFeedback(HapticFeedbackConstants.*)`.

| Interaction | Haptic | Why |
|---|---|---|
| Complete task | `Confirm` | The one satisfying "thunk". Reserved for completion |
| Un-complete / undo | `ToggleOff` | Lighter, says "reversed" |
| Swipe crosses threshold | `GestureThresholdActivate` | You feel the commit point before releasing |
| Swipe back below threshold | `GESTURE_THRESHOLD_DEACTIVATE` (View) | Confirms cancel |
| Long-press (enter multi-select, context menu) | `LongPress` | Standard Android expectation |
| Drag pickup | `LongPress` | Same gesture start as long-press |
| Drag over a new slot / date | `SegmentTick` | Counts positions without looking |
| Drag drop | `GestureEnd` | Closure |
| Sheet / picker detent snap | `SegmentTick` | Physical detent feel |
| Date/time scrubbing, slider | `SegmentFrequentTick` | Fine-grained, quieter |
| Switch on / off | `ToggleOn` / `ToggleOff` | Matches state |
| Quick Add save | `ContextClick` | Light acknowledgement; doesn't compete with completion |
| NLP token recognised | none | Would buzz while typing; the highlight is enough |
| Error (invalid input, failed action) | `Reject` | Distinct double pulse |
| All of Today completed | `Confirm` + 420ms star glow | The one celebration |
| Disabled control tapped | none | |

Settings → Haptics: **Full** (default) · **Subtle** (only Confirm, Reject, LongPress) · **Off**.
The system's touch-feedback setting is always respected.

## 11. Accessibility

- **Contrast:** script-verified (see §2). Gold is never the only signal. P1 also has a filled flag
  and the label "Priority 1".
- **Targets:** ≥ 48dp on Android, ≥ 24px with ≥ 8px spacing on Mac.
- **TalkBack:** rows are announced as one node: "Pay rent. Due today at 9 AM. Home. Priority 1.
  Recurring monthly." Custom actions: Complete, Schedule, Move, Delete. Swipe and drag both have
  equivalent custom actions.
- **VoiceOver (Mac):** same labels; every action is reachable from the keyboard; focus order follows sidebar → list →
  detail.
- **Font scale** up to 200% (see §3). **Reduced motion** (see §9.7).
- Live regions announce the snackbar text and sync status changes politely.

## 12. Platform mapping

| Token / concept | Compose | Svelte / CSS |
|---|---|---|
| Colors | `NorthstarColors` via `CompositionLocal`, `NsTheme.colors.accent` | `var(--ns-accent)`; theme via `data-theme` on `<html>` |
| Material bridge | `darkColorScheme(primary = accent, background = canvas, surface = surface, …)` so stock M3 widgets inherit | — |
| Type | `NsType.body` (`TextStyle`), bundled `FontFamily(Font(R.font.geist_variable))` | `.ns-text-body` / `font: var(--ns-…)`; `@font-face` from bundled woff2 |
| Space / radius | `NsSpace.space4` (Dp), `RoundedCornerShape(NsRadius.radiusMd)` | `var(--ns-space-4)`, `var(--ns-radius-md)` |
| Elevation | `Modifier.border(1.dp, colors.line)` + surface color on Night; `shadow()` on Daylight | `box-shadow: var(--ns-elev-2)` |
| Duration / easing | `tween(NsMotion.baseMs, easing = NsMotion.standard)` | `transition: … var(--ns-dur-base) var(--ns-ease-standard)` |
| Spring | `NsMotion.gentleSpring()` | `var(--ns-spring-gentle-dur) var(--ns-spring-gentle)` (`linear()`), or `svelte/motion` `Spring` for drag |
| State layers | `Modifier.indication(NsIndication)` custom `IndicationNodeFactory` | `.ns-interactive:hover::after { opacity: var(--ns-state-hover) }` |
| Focus ring | `Modifier.focusRing()` (only when focus came from keyboard) | `:focus-visible { outline: 2px solid var(--ns-focus-ring); outline-offset: 2px }` |
| Shared element | `SharedTransitionLayout` / `sharedElement()` | View Transitions API (`document.startViewTransition`) |
| List animation | `LazyColumn` + `Modifier.animateItem()` | `{#each}` + `animate:flip` + `transition:fade` |
| Haptics | `LocalHapticFeedback.current.performHapticFeedback(...)` wrapped in `NsHaptics` (respects setting) | — (Mac: none; trackpad haptics only for drag snap via `NSHapticFeedbackManager` through a Tauri command, optional) |
| Reduced motion | `Settings.Global.ANIMATOR_DURATION_SCALE == 0` → `LocalReducedMotion` | `@media (prefers-reduced-motion: reduce)` |

## 13. Known weak spots (to watch)

- True black can **smear** when scrolling on some OLED panels. Mitigation: canvas stays #000, but
  scrolling content sits on surface cards in Board view. Revisit after testing on a real device.
- **Gold on Daylight** needs two golds (fill vs ink), which consumers can mix up. The token names say which is which.
- **CSS springs** are pre-baked curves. They can't pick up velocity from an interrupted gesture, so
  drag uses `svelte/motion` springs instead.
- **Geist** covers Latin, Latin Extended and Cyrillic only. Tasks in other scripts fall back to the system font for those characters.

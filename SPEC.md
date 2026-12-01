# Northstar — Spec (design phase)

## Context
Northstar is a personal, single-user task manager (Android first, then macOS) that also sets the
design and quality benchmark for future apps, so its design system has to be reusable. This phase
produces **design deliverables only**. The app gets built later, after review. Stage 0 is done: the
moodboard at https://claude.ai/artifact/Y9vqBxtBNMKXhZymRqAzvn settled the color direction.

## Problem & who it's for
Capture, plan and complete personal tasks quickly and calmly, at Linear's speed, Things 3's calm and
Todoist's power, without guilt-driven UI. The only user is you, on an Android phone and a Mac.

## Decisions from the interview
| Decision | Choice | Reason |
|---|---|---|
| Theme | **Dark default, true black `#000`**, plus an optional light "Daylight" theme in Settings | You want it mostly black. True black suits OLED, and a light option helps in bright rooms |
| Accent | **Star gold `#F2C14E`**, used sparingly (Today, focus, P1, completion) | 12.5:1 contrast, calm, and distinct from blue or violet task apps. The "north star" carried by color, not by literal stars |
| Dynamic color | **Off**: always brand colors. Only the themed launcher icon follows the wallpaper | Keeps the identity and keeps Android and Mac identical |
| Typeface | **One bundled open font** in both apps. **Geist** + Geist Mono (chosen 14 Nov) | Identical rendering on both platforms |
| Sign-in | **Email + password** (Firebase Auth): sign in, create account, reset password, verify email | Your choice. Onboarding and account screens are designed around it |
| Delivery | **Staged, with a review after each stage** | Feedback on the foundations reaches every later screen |
| Location | Repo `~/workspace/northstar` is the source of truth, plus private claude.ai pages | Kept with the future code, and viewable on your phone |
| Versions | Latest stable versions are checked by web search at the start of Stage 1 and stated in the doc | Not guessed from memory |

## Deliverables by stage (each stage is published, then you review)
**Stage 1: Foundations**
- `design/docs/01-brand.md`: concept, icon direction, wordmark, tagline, where the north star shows up subtly.
- `design/docs/02-principles.md`: 5 principles, each with do/don't examples.
- `design/tokens/northstar.tokens.json` (W3C DTCG format): color (dark and Daylight), type scale, spacing,
  radii, elevation, motion, density. Plus hand-written **sample outputs** showing the generated
  `Theme.kt`/`Tokens.kt` and `tokens.css`. The generator itself is built in the build phase.
- `design/docs/03-design-system.md`: components with every state, the motion system (curves, durations,
  springs, shared-element, reorder, completion), the Android haptics table, iconography, a11y rules,
  and the Compose ↔ Svelte/CSS mapping for each token and component.
- Published as a **Design System artifact** with live component previews, including the font comparison.

**Stage 2: Structure and Android screens**
- `04-ia.md` (navigation for Android and Mac, screen inventory) and `05-flows.md` (capture → organize → plan → complete → review).
- `design/site/android-screens.html`: hi-fi screens for the whole inventory (about 30), covering views, layouts,
  project/area/tag, task detail, quick add, recurrence, reminders/snooze, search/filters, bulk edit,
  insights, widgets, settings, onboarding/auth, import/export, and the empty, loading, error, offline
  and sync-conflict states. Each screen carries annotations explaining the non-obvious decisions.

**Stage 3: Clickable prototype**
- `design/site/prototype/`: 5 linked Android screens (Today, Quick Add with live natural-language
  token highlighting, Task Detail, Upcoming/Calendar, Insights) in a mobile viewport, with real micro-animations
  (150–300 ms, springs), a reduced-motion variant, and a haptic marker that shows where haptics fire.

**Stage 4: Mac**
- `design/site/mac-screens.html`: sidebar plus multi-pane layout, Cmd+K command palette, menu bar quick add,
  hover and focus states, keyboard shortcut map, and native notifications.

## Non-goals for this phase
No app code, no Firebase setup, no token generator, no Figma files. No collaboration features.

## Also
- Save the spec as `SPEC.md` in the repo at the start of Stage 1.
- Following your global rule, create `~/Sefira Library/Northstar — Architecture.md` in Stage 1 (design
  architecture, token pipeline, key decisions, weak spots) and update it after each stage.

## Open questions (to settle on the Stage 1 page)
- How strong the Daylight theme's gold should be (gold on white needs a darker gold for contrast).

## Verification after each stage
Each page is checked once at phone and desktop width, contrast ratios are computed for every token
pair used (WCAG AA minimum, AAA for body text), touch targets are at least 48dp, and the link is sent
to you for review before the next stage starts.

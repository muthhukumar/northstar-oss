# Brand

## The concept

Sailors steered by Polaris because it stays put while everything else turns. Northstar does the
same job for your day. However much is on your plate, it shows one calm, fixed answer to the
question **"what matters next?"**

That idea drives three product choices:

1. **One direction at a time.** Today is a short, ordered list, not a dashboard. You can mark a
   single task as the day's *north star* (it sits at the top on a soft gold ground).
2. **Light in the dark.** The UI is true black, and star gold is the only color with an opinion.
   Gold is rare, so wherever it appears, it means something.
3. **Steady, never alarming.** The star doesn't flash. Overdue work rolls forward quietly,
   priorities show importance rather than urgency, and insights look back at what you've done
   instead of keeping score.

## Name, tagline, voice

- **Name:** Northstar. Written in lowercase in the wordmark, title case in prose.
- **Tagline:** *Know what's next.*
  Alternates for other contexts: *Steer by what matters.* (onboarding) and *Calm, clear, done.* (store listing).
- **Voice:** plain, short, second person, warm without being cute. No exclamation marks, no
  emoji in the UI, no guilt.

| Situation | Write | Don't write |
|---|---|---|
| Overdue | "3 from earlier · Move to today" | "You have 3 overdue tasks!" |
| Empty Today | "Nothing planned. Enjoy the open sky." | "No tasks! 🎉" |
| Completed all | "All clear for today." | "Amazing job, you crushed it!!" |
| Error | "Couldn't save the attachment. It's kept on this phone and will retry when you're online." | "Oops! Something went wrong." |
| Delete | "Moved to Trash · Undo" | "Are you sure you want to delete?" |

## App icon direction

- **Ground:** true black squircle (Android adaptive icon background `#000000`, macOS squircle).
- **Mark:** a single four-point star in star gold `#F2C14E`. The **north ray is about 30% longer** than the
  other three, so it reads as a star and a compass needle at once. That long upward ray is the
  brand's signature.
- **Placement:** the star sits slightly above optical center, rising.
- **Android:** adaptive foreground is the star alone (safe zone 66dp); the background is black. The
  **themed (monochrome) icon** is the star silhouette, the one place where Material You may tint
  Northstar.
- **macOS:** the same star on a black squircle, with a faint inner hairline (`#2A2A2F`) so it doesn't
  disappear in a dark Dock. No gradients and no glow.
- **Small sizes (16–24px):** the north ray is shortened to 20% so the mark stays crisp.

```
          ▲            the mark: four rays, long north ray
          █
     ◄────✦────►
          █
          ▼ (short)
```

## Wordmark

- `northstar` in **Geist SemiBold**, lowercase, tracking −3%.
- Lockup: the star mark to the left, at cap height, gap = 0.4 × cap height.
- On black, the wordmark is `text` (#EDEDEF) and the mark is gold. The wordmark itself is never gold:
  gold belongs to the star only.

## Where the north star shows up in the UI (subtly, and nowhere else)

| Place | How |
|---|---|
| **Today** | The Today view's icon is the star. It's the only gold icon in navigation. |
| **The day's north star** | One optional pinned task per day on an `accent-soft` ground with a thin gold star. Set it with a long-press on a task → "Make north star". |
| **Completion** | When you complete a task, a small four-point sparkle appears from the check for 420ms, then fades. |
| **Loading** | Instead of a spinner, the star mark twinkles (opacity 0.4 → 1, 900ms). Only after 400ms, so fast loads show nothing. |
| **Empty states** | One small star above a thin horizon line. No illustrations of people. |
| **Insights** | The past 12 weeks drawn as a *constellation*: each day a dot, and brighter means more done. Missed days are simply dark sky, never red. |
| **Focus ring** | Keyboard focus is a gold ring: wherever you are, the star marks it. |

Avoid literal stars as decoration, starfield backgrounds, space-themed copy ("Houston…"),
and gold used for anything that doesn't mean *now*, *focus*, *done* or *most important*.

# QuickAdd
The capture composer: one text field that understands natural language, highlights what it recognises as you type, and previews the task before you save it.

**Consumer provides:** the projects, areas and tags the parser can match, a default destination (Inbox, or the current list), `onSave(parsedTask)`, and `onDismiss`.

**Grammar** (the parser is shared by both apps, so tokens behave the same everywhere):

| Token | Example | Becomes | Highlight |
|---|---|---|---|
| Date | today, tomorrow, fri, next week, in 3 days, this weekend, someday | start/when date | `accent-ink` on `accent-soft` |
| Time | 9am, at 18:30 | reminder time | same as date |
| Recurrence | every day / weekday / 1st / other fri, *after completion* | repeat rule | `info` on `info-soft` |
| Deadline | by fri | deadline (hard date) | `danger` on `danger-soft` |
| Priority | !p1 … !p4 | priority | `accent-ink` bold |
| Project/area | #home | destination (shown in the bottom bar) | project colour |
| Tag | @bills | tag | `text-secondary` on `surface` |

- **Behaviour:** Enter saves, clears the field and keeps the composer open (capture several in a row). Escape or a swipe down dismisses it; an unsaved draft is kept for 24h.
- Recognised tokens are removed from the title in the preview. Tapping a highlighted token in the field offers "Keep as text" (for titles like "Read *Tomorrow* by Gabrielle Zevin").
- **Haptics:** save = `ContextClick`; an invalid or ambiguous token never buzzes while you type.
- Opens on Android as a bottom sheet with the keyboard up in ≤150ms; on Mac as a centred panel (⌘N) or the menu-bar popover (⌥Space).

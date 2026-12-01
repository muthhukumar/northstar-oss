# NavBar
Android's main navigation: four destinations and the capture button.

**Consumer provides:** the destinations (fixed: Inbox, Today, Upcoming, Browse), the current one, and the capture handler.

- Active: icon in `accent`, label in `text`, with a 1px lift on the `bouncy` spring. No pill indicator, which keeps it calm; the gold icon is enough.
- **Today's icon is the star.** It's the only place the mark appears in navigation.
- The capture button sits *inside* the bar on the right (not floating over content), always in thumb reach, so it never covers the last task in the list.
- No badge counts. Inbox shows a small dot only when there are unprocessed items older than 2 days.
- Height 72dp + gesture inset; tabs crossfade (150ms), they don't slide.

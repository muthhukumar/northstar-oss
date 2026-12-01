# CommandPalette
⌘K on Mac: one fuzzy search over actions, views, projects and tasks, so every feature can be reached from the keyboard.

**Consumer provides:** the command registry (label, shortcut, availability given the current selection), plus task and project search results.

- `overlay` + `elev-3`, 560px wide, centred in the top third. Opens in 150ms (fade + 4px rise on `enter`); Escape closes instantly.
- Groups: Actions (context-aware: they act on the current selection), Tasks, Go to. Matched letters are shown in `text` semibold.
- ↑↓ to move, Enter to run, ⌘Enter to run and keep the palette open. Recently used commands rank first.

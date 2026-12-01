# Chip
Compact labels for dates, projects, tags, priority and recurrence, plus toggleable filter chips.

**Consumer provides:** a label, an optional leading icon or project dot, and for filters, `pressed` + `onToggle`.

- Height 32dp, with touch padding to 48dp. Pill radius. `surface` + `line` at rest.
- **Date chips** carry meaning in their colour: today = `accent-ink`, overdue = `danger` + alert icon, otherwise `text-secondary`.
- **Filter chips:** pressed = `accent-soft` ground, `accent` edge, `accent-ink` label; they toggle on the `snappy` spring with a `ToggleOn`/`ToggleOff` haptic.
- Never more than one row of chips in a list row. Overflow goes into Task Detail.

**Compose:** `FilterChip`/`AssistChip` restyled through `NsChipDefaults`. **Svelte:** `<Chip>` → `.ns-chip`.

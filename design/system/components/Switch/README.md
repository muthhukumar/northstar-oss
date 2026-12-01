# Switch
An on/off setting that takes effect immediately (no Save button).

**Consumer provides:** a label (and optional description) in the same row, `checked`, and `onCheckedChange`. The whole row is the touch target.

- Off: a 2px `line-strong` outline (3:1) with a `text-secondary` thumb. On: an `accent` track with an `on-accent` thumb that grows from 16 to 24 as it slides (`snappy`).
- Haptic: `ToggleOn` / `ToggleOff`.

**Compose:** M3 `Switch` with `NsSwitchColors`. **Svelte:** `button[role=switch]`.

# TextField
A single-line or multi-line text input on a `surface` well.

**Consumer provides:** a visible label (never placeholder-only), a value, an optional helper or error text, and an input type.

- Rest: `surface` + 1px `line`. Focus: the edge becomes `accent-ink`, the caret is gold. Error: `danger` edge plus a message that says how to fix it. Disabled: 38%.
- Height 48dp; padding 13/16. Notes in Task Detail use the multiline variant with Markdown shortcuts (headings, lists, checkboxes, links), which renders when you leave the field.
- The error haptic (`Reject`) fires on submit, never on each keystroke.

**Compose:** `BasicTextField` + `NsFieldDecoration`. **Svelte:** `<TextField>` → `input.ns-input`.

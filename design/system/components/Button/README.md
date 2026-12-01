# Button
Buttons trigger an action; Northstar uses at most one primary (gold) button per screen.

**Consumer provides:** a label (verb first: "Plan my day", "Move all to today"), a variant, and an `onClick`. Optional leading icon.

| Variant | Use |
|---|---|
| `primary` | The one action the screen exists for. Gold `accent` fill, `on-accent` label. |
| `secondary` | Other useful actions. `surface` + 1px `line`. |
| `ghost` | Low-emphasis actions inside sheets and banners. |
| `destructive` | Only for actions that cannot be undone (Empty Trash). Uses `danger` text, never a red fill. |

**States:** pressed = 10% layer + scale 0.98 (snappy spring on release) · focused = 2px `focus-ring`, 2px offset · disabled = 38% opacity, no haptic · loading = label stays (no width jump), the star twinkles in place of the icon after 400ms.

**Sizes:** 48dp (Android), 32px `--sm` (Mac compact).

- Do write the result, not the mechanism ("Move all to today", not "Submit").
- Don't add confirmation dialogs behind a button. Make the action undoable instead.

**Compose:** `NsButton(variant, onClick)` built on `Surface` + `NsIndication`. **Svelte:** `<Button variant>` → `.ns-btn.ns-btn--primary`.

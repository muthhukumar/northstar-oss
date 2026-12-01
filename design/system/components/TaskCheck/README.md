# TaskCheck
The task circle completes a task. It is the most-used control in the app and carries the signature completion animation.

**Consumer provides:** `checked`, `priority` (1–4), `kind` (`task` circle | `checklist` square), `onToggle`, and an accessible label that includes the task title ("Complete Pay rent").

**Anatomy:** a 22dp ring (`text-tertiary`; P1 `accent`; P2 `priority-2`) inside a 48dp hit area. When checked, an `accent` fill and an `on-accent` tick.

**Completion sequence:** 0ms Confirm haptic, fill scales 0→1 on `bouncy` and the ring scales to 1.12 → 40ms tick draws (`dur-fast`) → 60ms sparkle, 4 rays (`dur-deliberate`, skipped under reduced motion) → the row handles the strike-through and the 1.2s hold before collapsing (see TaskRow).

- Checklist items (inside Task Detail) use the square variant. They're lighter: no sparkle, and the haptic is `ToggleOn`.
- Never put a priority color fill inside the ring. Priority shows only on the ring edge and the row's flag.

**Compose:** `NsTaskCheck(checked, priority, onCheckedChange)`, `Modifier.toggleable(role = Role.Checkbox)`, `Animatable` with `NsMotion.bouncySpring()`. **Svelte:** `<TaskCheck bind:checked>` → `button[aria-pressed]`.

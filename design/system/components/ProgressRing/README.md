# ProgressRing
A thin gold arc around the Today star that shows how much of today is done.

**Consumer provides:** `done` and `total` for today.

- 2px arc in `accent` on a `line` track; it animates on the `gentle` spring. There's no percentage and no number inside the ring.
- When everything is done, the ring closes and the star glows once (`dur-deliberate`), with a `Confirm` haptic: the day's one celebration.
- Tasks added later grow the total, so the arc can move backwards. That's intentional and never framed as failure.

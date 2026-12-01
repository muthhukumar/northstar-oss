# BottomSheet
A surface that slides up from the bottom of the screen (Android) for focused, short tasks: snooze, date picking, move-to, bulk edit, Quick Add.

**Consumer provides:** a title (what you're acting on, quoted), content, and its detents (`partial` ≈ 50% or `full`).

- `raised` + `elev-3`, `radius-xl` top corners, a 36×4 grab handle in `line-strong`. Scrim = `scrim`.
- Opens and snaps between detents on the `gentle` spring and follows the finger on `drag`; every detent snap gives a `SegmentTick`. Predictive back and a swipe down dismiss it.
- Lists of options show their resolved value on the right ("Sat 10:00 AM"), so you never have to work out what "This weekend" means.
- On Mac, the same content appears as a popover anchored to the control.

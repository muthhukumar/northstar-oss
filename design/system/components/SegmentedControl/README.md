# SegmentedControl
Switches between 2–4 peer views of the same content, such as a project's List · Board · Calendar layouts.

**Consumer provides:** the segment labels, the selected index, and `onSelect`.

- The `overlay` indicator slides on the `snappy` spring; the content below crossfades in 150ms (it never slides, because the layouts are peers).
- Haptic: `SegmentTick`. Each segment is ≥ 48dp wide on Android.

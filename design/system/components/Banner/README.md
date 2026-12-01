# Banner
Inline status at the top of a list for conditions that last longer than a moment: offline, syncing, sync conflict, failed upload.

**Consumer provides:** a tone (`info` | `danger`), an icon, a message (what happened, what the app is doing about it, what you can do), and up to 3 actions.

- Grounds: `info-soft` / `danger-soft`; icons in `info` / `danger`. Text stays `text`, so contrast never depends on the tint.
- **Offline is not an error:** it's info-toned, and it says what still works.
- **Sync conflicts:** Firestore resolves most conflicts by last write wins, field by field. The banner appears only when the *same field* changed on two devices within the same offline window. It shows both values and lets you pick one or compare.
- Banners push content down (they never cover it) and animate height on `gentle`.

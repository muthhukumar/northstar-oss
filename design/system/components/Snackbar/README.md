# Snackbar
A brief confirmation at the bottom of the screen with an Undo. Northstar uses it instead of confirmation dialogs.

**Consumer provides:** a message in past tense ("Moved to Trash", "3 tasks moved to Tomorrow"), an optional action (almost always Undo), and a duration (6s; 8s for bulk actions).

- `overlay` + `elev-2`, enters on the `gentle` spring from 24dp below. A thin countdown ring shows the time left.
- Only one at a time: a new snackbar replaces the current one. It sits above the nav bar and the FAB and can be swiped away.
- Undo restores the exact previous state, including position and selection. Haptic on Undo: `ToggleOff`.
- TalkBack/VoiceOver announce it politely; it stays until dismissed while a screen reader is on.

# SidebarItem
A row in the Mac sidebar: a view, area, project, tag or saved filter.

**Consumer provides:** an icon or project dot, a label, an optional count, `current`, and a drop target handler (tasks can be dropped onto any item).

- 28px rows on `raised`. Hover = 5% layer. Current = `surface` + `line` edge + `accent` icon. Counts in `text-tertiary`, tabular.
- Areas are group headers (overline style); projects sit under their area. Logbook and Trash are pinned to the bottom.
- Drag a task over an item → the item highlights in `accent-soft`; drop → it pulses once.
- Shortcuts: ⌘1–⌘5 for the views, ⌘⇧F to focus filters.

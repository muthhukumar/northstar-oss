import type { Task } from './domain/model.js'
import { titleLink } from './domain/links.js'
import { app } from './state.svelte.js'
import { ui, type MenuItem } from './ui.svelte.js'
import { invoke } from '@tauri-apps/api/core'

export function openLink(url: string) {
  if ('__TAURI_INTERNALS__' in window) void invoke('open_url', { url })
  else window.open(url, '_blank')
}

/** The context menu for one task or a multi-selection. */
export function taskMenu(tasks: Task[]): MenuItem[] {
  if (!tasks.length) return []
  const one = tasks.length === 1 ? tasks[0] : null
  if (tasks.every((t) => t.status === 'trashed')) {
    return [
      { label: 'Restore', icon: 'restore', run: () => (one ? app.restore(one) : app.commit(tasks.map((t) => ({ before: t, after: app.ops.restore(t) })), `Restored ${tasks.length}`)) },
      { sep: true },
      { label: 'Delete forever', icon: 'trash', danger: true, run: () => ui.open({ kind: 'confirm', title: `Delete ${one ? `“${one.title}”` : `${tasks.length} tasks`} for good?`, body: 'This can be undone for a few seconds, then it’s gone.', action: 'Delete forever', danger: true, done: () => (one ? app.deleteForever(one) : app.commit(tasks.map((t) => ({ before: t, after: null })), `Deleted ${tasks.length} for good`)) }) },
    ]
  }
  const open = tasks.filter((t) => t.status === 'open')
  const items: MenuItem[] = []
  if (one) items.push({ label: one.status === 'open' ? 'Complete' : 'Reopen', icon: 'circlecheck', kbd: 'Space', run: () => app.toggleComplete(one) })
  else items.push({ label: `Complete ${open.length}`, icon: 'circlecheck', kbd: 'Space', disabled: !open.length, run: () => app.bulkComplete(open) })
  if (one?.recurrence && one.status === 'open') items.push({ label: 'Skip this occurrence', icon: 'skip', run: () => app.toggleComplete(one, true) })
  items.push(
    { sep: true },
    { label: 'Today', icon: 'star', kbd: 'T', run: () => app.scheduleMany(tasks, 'today') },
    { label: 'This evening', icon: 'moon', kbd: 'E', run: () => app.scheduleMany(tasks, 'evening') },
    { label: 'Tomorrow', icon: 'sun', kbd: 'M', run: () => app.scheduleMany(tasks, 'tomorrow') },
    { label: 'Pick a date…', icon: 'cal', kbd: 'D', run: () => ui.open({ kind: 'date', ids: tasks.map((t) => t.id) }) },
    { label: 'Someday', icon: 'archive', kbd: 'S', run: () => app.scheduleMany(tasks, 'someday') },
  )
  if (tasks.some((t) => t.due || t.someday)) items.push({ label: 'Clear date', icon: 'x', run: () => app.scheduleMany(tasks, 'clear') })
  items.push(
    { sep: true },
    { label: 'Move to…', icon: 'folder', kbd: '⇧M', run: () => ui.open({ kind: 'move', ids: tasks.map((t) => t.id) }) },
    { label: 'Priority…', icon: 'flag', kbd: '1–4', run: () => ui.open({ kind: 'priority', ids: tasks.map((t) => t.id) }) },
  )
  if (one) {
    items.push(
      { label: one.northStarOn === app.today ? 'Clear north star' : 'Make today’s north star', icon: 'star', kbd: '.', run: () => app.toggleNorthStar(one) },
      { label: 'Duplicate', icon: 'copy', kbd: '⌘D', run: () => app.duplicate(one) },
    )
    const url = titleLink(one.title)
    if (url) items.push({ label: 'Open link', icon: 'link', run: () => openLink(url) })
  } else {
    items.push({ label: 'Select none', icon: 'x', run: () => app.selection.clear() })
  }
  items.push({ sep: true }, { label: one ? 'Delete' : `Delete ${tasks.length}`, icon: 'trash', kbd: '⌘⌫', danger: true, run: () => (one ? app.trash(one) : app.bulkTrash(tasks)) })
  return items
}

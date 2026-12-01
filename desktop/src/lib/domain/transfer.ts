/**
 * Port of data/Transfer.kt. Export (JSON = full backup, CSV = spreadsheet, Markdown = readable) and
 * import (Northstar JSON, Todoist CSV, TickTick CSV, Northstar CSV, plain text / Markdown checklists).
 * Pure: import returns a Plan the UI previews before applying. Files are byte-compatible with the phone.
 */
import { dateInZone } from './dates.js'
import { readFields, type FValue, type Fields } from './firestore.js'
import {
  decodeArea,
  decodeFilter,
  decodeProject,
  decodeTask,
  defaultTask,
  encodeArea,
  encodeFilter,
  encodeProject,
  encodeTask,
  statusOf,
  type Area,
  type ChecklistItem,
  type Project,
  type SavedFilter,
  type Task,
} from './model.js'
import { QuickAddParser } from './parser.js'
import { describe } from './recurrences.js'
import { isInbox } from './views.js'

export interface Data {
  tasks: Task[]
  areas: Area[]
  projects: Project[]
  filters: SavedFilter[]
}

const plain = (f: Fields) => readFields(f) ?? {}

// ================================================================ export

export function exportJson(d: Data, now: string): string {
  const withId = (id: string, m: Record<string, unknown>) => ({ id, ...m })
  return JSON.stringify(
    {
      app: 'northstar',
      format: 1,
      exportedAt: now,
      areas: d.areas.map((a) => withId(a.id, plain(encodeArea(a)))),
      projects: d.projects.map((p) => withId(p.id, plain(encodeProject(p)))),
      filters: d.filters.map((f) => withId(f.id, plain(encodeFilter(f)))),
      tasks: [...d.tasks].sort((a, b) => a.createdAt.localeCompare(b.createdAt)).map((t) => withId(t.id, plain(encodeTask(t)))),
    },
    null,
    2,
  )
}

const CSV_COLUMNS = ['title', 'status', 'priority', 'due', 'time', 'start', 'deadline', 'evening', 'someday', 'area', 'project', 'section', 'tags', 'repeat', 'notes', 'checklist', 'created', 'completed']

const localDateTime = (iso: string, zone: string) => {
  const d = new Date(iso)
  const p = new Intl.DateTimeFormat('en-GB', { timeZone: zone, hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23' }).format(d)
  return `${dateInZone(iso, zone)}T${p}`
}

export function exportCsv(d: Data, zone: string): string {
  const projects = new Map(d.projects.map((p) => [p.id, p]))
  const areas = new Map(d.areas.map((a) => [a.id, a]))
  const rows = d.tasks
    .filter((t) => t.status !== 'trashed')
    .sort((a, b) => a.createdAt.localeCompare(b.createdAt))
    .map((t) => {
      const p = t.projectId ? projects.get(t.projectId) : undefined
      return [
        t.title, t.status, t.priority < 4 ? `p${t.priority}` : '', t.due ?? '', t.dueTime ?? '', t.start ?? '', t.deadline ?? '',
        t.evening ? 'yes' : '', t.someday ? 'yes' : '', areas.get(t.areaId ?? p?.areaId ?? '')?.name ?? '', p?.name ?? '',
        p?.sections.find((s) => s.id === t.sectionId)?.name ?? '', t.tags.join(' '), t.recurrence ? describe(t.recurrence) : '', t.notes,
        t.checklist.map((c) => (c.done ? '[x] ' : '[ ] ') + c.text).join('\n'),
        localDateTime(t.createdAt, zone), t.completedAt ? localDateTime(t.completedAt, zone) : '',
      ]
    })
  return [CSV_COLUMNS, ...rows].map((r) => r.map(csvCell).join(',')).join('\r\n') + '\r\n'
}

export function exportMarkdown(d: Data, today: string): string {
  const out: string[] = []
  const open = d.tasks.filter((t) => t.status === 'open' && t.parentId == null)
  const subtasks = new Map<string, Task[]>()
  for (const t of d.tasks) if (t.status === 'open' && t.parentId) subtasks.set(t.parentId, [...(subtasks.get(t.parentId) ?? []), t])
  out.push('# Northstar', '', `_Exported ${today}_`)
  const line = (t: Task, indent = '') => {
    const meta = [
      t.due ? `due ${t.due}${t.dueTime ? ' ' + t.dueTime : ''}` : null,
      t.deadline ? `by ${t.deadline}` : null,
      t.recurrence ? describe(t.recurrence).toLowerCase() : null,
      t.priority < 4 ? `!p${t.priority}` : null,
      ...t.tags.map((x) => `@${x}`),
    ].filter(Boolean)
    out.push(`${indent}- [ ] ${t.title}${meta.length ? ' — ' + meta.join(' · ') : ''}`)
    for (const l of t.notes.split('\n')) if (l.trim()) out.push(`${indent}  > ${l}`)
    for (const c of t.checklist) out.push(`${indent}  - [${c.done ? 'x' : ' '}] ${c.text}`)
    for (const s of subtasks.get(t.id) ?? []) line(s, indent + '  ')
  }
  const byOrder = (a: { order: number }, b: { order: number }) => a.order - b.order
  const block = (title: string, tasks: Task[]) => {
    if (!tasks.length) return
    out.push('', `## ${title}`, '')
    tasks.sort(byOrder).forEach((t) => line(t))
  }
  block('Inbox', open.filter(isInbox))
  block('No project', open.filter((t) => !isInbox(t) && t.areaId == null && t.projectId == null))
  const areaIds: (string | null)[] = [...[...d.areas].sort(byOrder).map((a) => a.id), null]
  for (const aid of areaIds) {
    const area = d.areas.find((a) => a.id === aid)
    const projects = d.projects.filter((p) => p.areaId === aid && !p.completed).sort(byOrder)
    const areaTasks = aid == null ? [] : open.filter((t) => t.areaId === aid && t.projectId == null).sort(byOrder)
    if (!projects.some((p) => open.some((t) => t.projectId === p.id)) && !areaTasks.length) continue
    if (area) out.push('', `## ${area.name}`)
    if (areaTasks.length) out.push('')
    areaTasks.forEach((t) => line(t))
    for (const p of projects) {
      const pt = open.filter((t) => t.projectId === p.id)
      if (!pt.length) continue
      out.push('', `${area ? '###' : '##'} ${p.name}`)
      if (p.notes.trim()) out.push('', ...p.notes.split('\n').map((l) => `> ${l}`))
      const loose = pt.filter((t) => t.sectionId == null).sort(byOrder)
      if (loose.length) out.push('')
      loose.forEach((t) => line(t))
      for (const s of [...p.sections].sort(byOrder)) {
        const st = pt.filter((t) => t.sectionId === s.id).sort(byOrder)
        if (st.length) {
          out.push('', `**${s.name}**`, '')
          st.forEach((t) => line(t))
        }
      }
    }
  }
  return out.join('\n') + '\n'
}

// ================================================================ import

export type Source = 'Northstar backup' | 'Northstar CSV' | 'Todoist CSV' | 'TickTick CSV' | 'Text list'

export interface Plan {
  source: Source
  tasks: Task[]
  areas: Area[]
  projects: Project[]
  filters: SavedFilter[]
  skipped: number
}

export class ImportError extends Error {}

export const TODOIST_PROJECT = 'Todoist import'

export function plan(text: string, fileName: string | null, existing: Data, today: string, now: string, newId: () => string): Plan {
  const trimmed = text.replace(/^﻿/, '').trim()
  if (!trimmed) throw new ImportError('The file is empty.')
  let result: Plan
  if (trimmed.startsWith('{')) result = planJson(trimmed, existing)
  else if ((fileName ?? '').toLowerCase().endsWith('.csv') || looksLikeCsv(trimmed)) {
    const rows = parseCsv(trimmed)
    const todoist = rows.findIndex((r) => r.some((c) => c.toUpperCase() === 'TYPE') && r.some((c) => c.toUpperCase() === 'CONTENT'))
    const tick = rows.findIndex((r) => r.includes('List Name') && r.includes('Title'))
    if (todoist >= 0) result = planTodoist(rows.slice(todoist), existing, now, newId)
    else if (tick >= 0) result = planTickTick(rows.slice(tick), existing, now, newId)
    else if (rows[0]?.[0] === 'title') result = planOwnCsv(rows, existing, now, newId)
    else throw new ImportError('This CSV isn’t one we know. Northstar reads Todoist and TickTick exports, and its own CSV.')
  } else result = planText(trimmed, existing, today, now, newId)
  // Todoist exports one project per file and leave its name out: use the file's name.
  const base = fileName?.replace(/\.[^.]*$/, '').trim()
  if (base) result.projects = result.projects.map((p) => (p.name === TODOIST_PROJECT ? { ...p, name: base } : p))
  return result
}

function looksLikeCsv(t: string): boolean {
  const first = t.split('\n')[0]
  return (first.match(/,/g)?.length ?? 0) >= 3 && !first.trimStart().startsWith('-')
}

function toFv(v: unknown): FValue {
  if (v == null) return { nullValue: null }
  if (typeof v === 'string') return { stringValue: v }
  if (typeof v === 'boolean') return { booleanValue: v }
  if (typeof v === 'number') return Number.isInteger(v) ? { integerValue: String(v) } : { doubleValue: v }
  if (Array.isArray(v)) return { arrayValue: { values: v.map(toFv) } }
  if (typeof v === 'object') return { mapValue: { fields: toFields(v as Record<string, unknown>) } }
  return { stringValue: String(v) }
}

function toFields(m: Record<string, unknown>): Fields {
  const out: Fields = {}
  for (const [k, v] of Object.entries(m)) out[k] = toFv(v)
  return out
}

function planJson(text: string, existing: Data): Plan {
  let root: Record<string, unknown>
  try {
    root = JSON.parse(text)
  } catch {
    throw new ImportError('This JSON file couldn’t be read.')
  }
  if (root.app !== 'northstar') throw new ImportError('This JSON isn’t a Northstar backup.')
  let skipped = 0
  const each = <T,>(k: string, f: (id: string, fields: Fields) => T): T[] => {
    const arr = Array.isArray(root[k]) ? (root[k] as unknown[]) : []
    return arr.flatMap((o) => {
      if (!o || typeof o !== 'object') return []
      const m = o as Record<string, unknown>
      if (typeof m.id !== 'string' || !m.id) {
        skipped++
        return []
      }
      try {
        return [f(m.id, toFields(m))]
      } catch {
        skipped++
        return []
      }
    })
  }
  // A backup restores by id: same id = replace, so importing twice doesn't duplicate.
  return {
    source: 'Northstar backup',
    tasks: each('tasks', decodeTask).filter((t) => t.title.trim()),
    areas: each('areas', decodeArea),
    projects: each('projects', decodeProject),
    filters: each('filters', decodeFilter).filter((f) => !existing.filters.some((x) => x.id === f.id)),
    skipped,
  }
}

class Builder {
  areas: Area[] = []
  projects: Project[] = []
  tasks: Task[] = []
  skipped = 0
  private order = 0
  constructor(readonly existing: Data, readonly now: string, readonly newId: () => string) {}

  area(name: string): Area | null {
    const n = name.trim()
    if (!n) return null
    const found = [...this.existing.areas, ...this.areas].find((a) => a.name.toLowerCase() === n.toLowerCase())
    if (found) return found
    const a: Area = { id: this.newId(), name: n, color: 'slate', order: Math.max(0, ...this.existing.areas.map((x) => x.order)) + this.areas.length + 1 }
    this.areas.push(a)
    return a
  }

  project(name: string, areaId: string | null = null): Project | null {
    const n = name.trim()
    if (!n || n.toLowerCase() === 'inbox') return null
    const found = [...this.existing.projects, ...this.projects].find((p) => p.name.toLowerCase() === n.toLowerCase() && !p.completed)
    if (found) return found
    const p: Project = {
      id: this.newId(), name: n, areaId, color: 'slate', notes: '', deadline: null, sections: [],
      order: Math.max(0, ...this.existing.projects.map((x) => x.order)) + this.projects.length + 1, completed: false, layout: 'list',
    }
    this.projects.push(p)
    return p
  }

  section(p: Project, name: string): string | null {
    const n = name.trim()
    if (!n) return null
    const i = this.projects.findIndex((x) => x.id === p.id)
    const cur = i >= 0 ? this.projects[i] : this.existing.projects.find((x) => x.id === p.id)
    if (!cur) return null
    const hit = cur.sections.find((s) => s.name.toLowerCase() === n.toLowerCase())
    if (hit) return hit.id
    const s = { id: this.newId(), name: n, order: cur.sections.length, collapsed: false }
    const updated = { ...cur, sections: [...cur.sections, s] }
    if (i >= 0) this.projects[i] = updated
    else this.projects.push(updated)
    return s.id
  }

  add(t: Partial<Task>): Task {
    const task: Task = {
      ...defaultTask(), ...t, id: this.newId(),
      createdAt: t.createdAt && t.createdAt !== '1970-01-01T00:00:00.000Z' ? t.createdAt : this.now,
      updatedAt: this.now, order: this.order++,
    }
    this.tasks.push(task)
    return task
  }

  plan(source: Source): Plan {
    return { source, tasks: this.tasks, areas: this.areas, projects: this.projects, filters: [], skipped: this.skipped }
  }
}

function planTodoist(rows: string[][], existing: Data, now: string, newId: () => string): Plan {
  const h = rows[0].map((c) => c.trim().toUpperCase())
  const col = (r: string[], name: string) => (h.indexOf(name) >= 0 ? r[h.indexOf(name)] ?? '' : '').trim()
  const b = new Builder(existing, now, newId)
  let section: string | null = null
  const parents = new Map<number, string>()
  const project = b.project(TODOIST_PROJECT)
  for (const r of rows.slice(1)) {
    if (r.every((c) => !c.trim())) continue
    const content = col(r, 'CONTENT')
    const type = col(r, 'TYPE').toLowerCase()
    if (type === 'section') section = project ? b.section(project, content) : null
    else if (type === 'task') {
      if (!content.trim()) {
        b.skipped++
        continue
      }
      const indent = Number(col(r, 'INDENT')) || 1
      const [title, tags] = splitLabels(content)
      const due = parseLooseDate(col(r, 'DATE'))
      const t = b.add({
        title, notes: col(r, 'DESCRIPTION'),
        priority: ({ '4': 1, '3': 2, '2': 3 } as Record<string, number>)[col(r, 'PRIORITY')] ?? 4,
        due: due?.[0] ?? null, dueTime: due?.[1] ?? null, tags, projectId: project?.id ?? null, sectionId: section,
        parentId: indent > 1 ? parents.get(indent - 1) ?? null : null,
      })
      parents.set(indent, t.id)
    } else if (type !== 'note' && type !== '') b.skipped++
  }
  return b.plan('Todoist CSV')
}

function planTickTick(rows: string[][], existing: Data, now: string, newId: () => string): Plan {
  const h = rows[0].map((c) => c.trim())
  const col = (r: string[], name: string) => (h.indexOf(name) >= 0 ? r[h.indexOf(name)] ?? '' : '').trim()
  const b = new Builder(existing, now, newId)
  for (const r of rows.slice(1)) {
    if (r.every((c) => !c.trim())) continue
    const title = col(r, 'Title')
    if (!title) {
      b.skipped++
      continue
    }
    const area = b.area(col(r, 'Folder Name'))
    const project = b.project(col(r, 'List Name'), area?.id ?? null)
    const content = col(r, 'Content')
    const isChecklist = col(r, 'Is Check list').toUpperCase() === 'Y' || col(r, 'Kind').toUpperCase() === 'CHECKLIST'
    const checklist: ChecklistItem[] = isChecklist
      ? content.split('\n').flatMap((l) => {
          const m = /^\s*[▪•\-*]?\s*\[( |x|X)?]\s*(.+)$/.exec(l)
          return m ? [{ id: newId(), text: m[2].trim(), done: (m[1] ?? '').toLowerCase() === 'x' }] : []
        })
      : []
    const due = parseLooseDate(col(r, 'Due Date'))
    const start = parseLooseDate(col(r, 'Start Date'))
    const done = col(r, 'Status') === '1' || col(r, 'Status') === '2'
    b.add({
      title, notes: checklist.length ? '' : content,
      priority: ({ '5': 1, '3': 2, '1': 3 } as Record<string, number>)[col(r, 'Priority')] ?? 4,
      due: due?.[0] ?? null, dueTime: due?.[1] ?? null, start: start && start[0] !== due?.[0] ? start[0] : null,
      tags: col(r, 'Tags').split(/[, ]/).map((x) => x.trim().replace(/^#/, '')).filter(Boolean),
      projectId: project?.id ?? null, areaId: project ? null : area?.id ?? null, checklist,
      status: done ? 'done' : 'open', completedAt: done ? parseLooseInstant(col(r, 'Completed Time')) ?? now : null,
      createdAt: parseLooseInstant(col(r, 'Created Time')) ?? undefined,
    })
  }
  return b.plan('TickTick CSV')
}

function planOwnCsv(rows: string[][], existing: Data, now: string, newId: () => string): Plan {
  const h = rows[0]
  const col = (r: string[], name: string) => (h.indexOf(name) >= 0 ? r[h.indexOf(name)] ?? '' : '')
  const b = new Builder(existing, now, newId)
  const date = (s: string) => (/^\d{4}-\d{2}-\d{2}$/.test(s.trim()) ? s.trim() : null)
  for (const r of rows.slice(1)) {
    const title = col(r, 'title').trim()
    if (!title) {
      if (r.some((c) => c.trim())) b.skipped++
      continue
    }
    const area = b.area(col(r, 'area'))
    const project = b.project(col(r, 'project'), area?.id ?? null)
    let status = statusOf(col(r, 'status'))
    if (status === 'trashed') status = 'open'
    const time = /^\d{2}:\d{2}$/.test(col(r, 'time')) ? col(r, 'time') : null
    b.add({
      title, notes: col(r, 'notes'), status,
      priority: Math.min(4, Math.max(1, Number(col(r, 'priority').replace(/^p/, '')) || 4)),
      due: date(col(r, 'due')), dueTime: time, start: date(col(r, 'start')), deadline: date(col(r, 'deadline')),
      evening: col(r, 'evening') === 'yes', someday: col(r, 'someday') === 'yes',
      projectId: project?.id ?? null, areaId: project ? null : area?.id ?? null,
      sectionId: project ? b.section(project, col(r, 'section')) : null,
      tags: col(r, 'tags').split(' ').filter((x) => x.trim()),
      checklist: col(r, 'checklist').split('\n').flatMap((l) => {
        const m = /^\[( |x)] (.+)$/.exec(l)
        return m ? [{ id: newId(), text: m[2], done: m[1] === 'x' }] : []
      }),
      completedAt: status !== 'open' ? parseLooseInstant(col(r, 'completed')) ?? now : null,
      createdAt: parseLooseInstant(col(r, 'created')) ?? undefined,
    })
  }
  return b.plan('Northstar CSV')
}

function planText(text: string, existing: Data, today: string, now: string, newId: () => string): Plan {
  const b = new Builder(existing, now, newId)
  const parser = new QuickAddParser(today, () => false)
  let project: Project | null = null
  let section: string | null = null
  let last: Task | null = null
  let headingLevel = 1
  const bullet = /^(\s*)(?:[-*•+]|\d+[.)])\s+(?:\[( |x|X)]\s+)?(.*)$/
  const box = /^(\s*)\[( |x|X)]\s+(.*)$/
  const patch = (id: string, f: (t: Task) => Task) => {
    b.tasks = b.tasks.map((t) => (t.id === id ? f(t) : t))
  }
  for (const raw of text.split('\n')) {
    const line = raw.trimEnd()
    if (!line.trim()) continue
    const heading = /^(#{1,6})\s+(.+)$/.exec(line.trim())
    if (heading) {
      const level = heading[1].length
      const name = heading[2].trim()
      if (project && level > headingLevel) section = b.section(project, name)
      else {
        project = b.project(name)
        section = null
        headingLevel = level
      }
      last = null
      continue
    }
    if (!/^[ \t]/.test(line) && line.endsWith(':') && !bullet.test(line)) {
      project = b.project(line.slice(0, -1))
      section = null
      headingLevel = 1
      last = null
      continue
    }
    if (line.trim().startsWith('>')) {
      if (last) {
        const extra = line.trim().slice(1).trim()
        patch(last.id, (t) => ({ ...t, notes: `${t.notes}\n${extra}`.trim() }))
      }
      continue
    }
    const m = bullet.exec(line) ?? box.exec(line)
    const indent = m?.[1]?.length ?? 0
    const checked = (m?.[2] ?? '').toLowerCase() === 'x'
    const content = (m?.[3] ?? line).trim()
    if (!content) continue
    if (indent >= 2 && last) {
      const item = { id: newId(), text: content, done: checked }
      patch(last.id, (t) => ({ ...t, checklist: [...t.checklist, item] }))
      continue
    }
    const p = parser.parse(content)
    if (!p.title.trim()) {
      b.skipped++
      continue
    }
    last = b.add({
      title: p.title, priority: p.priority ?? 4, due: p.due, dueTime: p.dueTime, start: p.start, deadline: p.deadline,
      evening: p.evening, someday: p.someday, recurrence: p.recurrence, tags: p.tags,
      projectId: project?.id ?? null, sectionId: section, status: checked ? 'done' : 'open', completedAt: checked ? now : null,
    })
  }
  return b.plan('Text list')
}

// ================================================================ helpers

function splitLabels(content: string): [string, string[]] {
  const re = /(^|\s)@([\p{L}\p{N}_-]+)/gu
  const tags = [...content.matchAll(re)].map((m) => m[2])
  const title = content.replace(re, '$1').replace(/\s+/g, ' ').trim()
  return [title || content, tags]
}

export function parseLooseDate(s: string): [string, string | null] | null {
  const m = /^(\d{4}-\d{2}-\d{2})(?:[T ](\d{1,2}):(\d{2}))?/.exec(s.trim())
  if (!m) return null
  const time = m[2] ? `${String(Number(m[2]) % 24).padStart(2, '0')}:${String(Number(m[3]) % 60).padStart(2, '0')}` : null
  // TickTick marks all-day items with 00:00.
  return [m[1], time === '00:00' ? null : time]
}

function parseLooseInstant(s: string): string | null {
  const t = s.trim()
  if (!t) return null
  const fixed = t.replace(/([+-]\d{2})(\d{2})$/, '$1:$2')
  const ms = Date.parse(fixed)
  if (!Number.isNaN(ms)) return new Date(ms).toISOString()
  const d = parseLooseDate(t)
  if (!d) return null
  const [y, mo, da] = d[0].split('-').map(Number)
  const [hh, mm] = (d[1] ?? '12:00').split(':').map(Number)
  return new Date(y, mo - 1, da, hh, mm).toISOString()
}

function csvCell(s: string): string {
  return /[,"\n\r]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s
}

export function parseCsv(text: string): string[][] {
  const rows: string[][] = []
  let row: string[] = []
  let cell = ''
  let quoted = false
  for (let i = 0; i < text.length; i++) {
    const ch = text[i]
    if (quoted) {
      if (ch === '"') {
        if (text[i + 1] === '"') {
          cell += '"'
          i++
        } else quoted = false
      } else cell += ch
    } else if (ch === '"') quoted = true
    else if (ch === ',') {
      row.push(cell)
      cell = ''
    } else if (ch === '\r') {
      // skip
    } else if (ch === '\n') {
      row.push(cell)
      cell = ''
      rows.push(row)
      row = []
    } else cell += ch
  }
  if (cell || row.length) {
    row.push(cell)
    rows.push(row)
  }
  return rows
}

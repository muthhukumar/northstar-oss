import { isDate, isTime } from './dates.js'
import { fv, type Fields, type FValue, type Doc, val } from './firestore.js'

export type TaskStatus = 'open' | 'done' | 'skipped' | 'trashed'
export type Frequency = 'daily' | 'weekly' | 'monthly' | 'yearly'
export type RepeatMode = 'schedule' | 'after'
export type MonthDay = { day: number } | { n: number; weekday: number }
export type RepeatEnd = { date: string } | { count: number }

export interface Recurrence {
  freq: Frequency
  interval: number
  mode: RepeatMode
  /** Monday = 1 … Sunday = 7. */
  weekdays: number[]
  monthDay: MonthDay | null
  end: RepeatEnd | null
  occurrences: number
  anchor: string | null
}

export interface ChecklistItem {
  id: string
  text: string
  done: boolean
}

export interface Attachment {
  id: string
  name: string
  size: number
  mime: string
  path: string | null
}

export interface ActivityEntry {
  at: string
  text: string
  device: string
}

export type Reminder = { before: number } | { date: string; time: string }

export interface Task {
  id: string
  title: string
  notes: string
  status: TaskStatus
  /** 1 = highest, 4 = none. */
  priority: number
  due: string | null
  dueTime: string | null
  start: string | null
  deadline: string | null
  evening: boolean
  someday: boolean
  areaId: string | null
  projectId: string | null
  sectionId: string | null
  /** Set on subtasks (one level only). */
  parentId: string | null
  tags: string[]
  checklist: ChecklistItem[]
  recurrence: Recurrence | null
  reminders: Reminder[]
  snoozedUntil: string | null
  order: number
  todayOrder: number | null
  northStarOn: string | null
  attachments: Attachment[]
  activity: ActivityEntry[]
  createdAt: string
  updatedAt: string
  completedAt: string | null
  trashedAt: string | null
  trashedFrom: TaskStatus | null
  detached: boolean
}

export interface Area {
  id: string
  name: string
  color: string
  order: number
}

export interface Section {
  id: string
  name: string
  order: number
  collapsed: boolean
}

export interface Project {
  id: string
  name: string
  areaId: string | null
  color: string
  notes: string
  deadline: string | null
  sections: Section[]
  order: number
  completed: boolean
  layout: string
}

export interface SavedFilter {
  id: string
  name: string
  query: string
  order: number
}

/** Exactly the keys Codec.encode(Task) puts, in the same order. */
export const TASK_FIELD_KEYS = [
  'title',
  'notes',
  'status',
  'priority',
  'due',
  'dueTime',
  'start',
  'deadline',
  'evening',
  'someday',
  'areaId',
  'projectId',
  'sectionId',
  'parentId',
  'tags',
  'checklist',
  'recurrence',
  'reminders',
  'snoozedUntil',
  'order',
  'todayOrder',
  'northStarOn',
  'attachments',
  'activity',
  'createdAt',
  'updatedAt',
  'completedAt',
  'trashedAt',
  'trashedFrom',
  'detached',
] as const

export const PROJECT_FIELD_KEYS = [
  'name',
  'areaId',
  'color',
  'notes',
  'deadline',
  'sections',
  'order',
  'completed',
  'layout',
] as const

export const TASK_STATUSES: TaskStatus[] = ['open', 'done', 'skipped', 'trashed']

export function newId(): string {
  return crypto.randomUUID().replace(/-/g, '').slice(0, 20)
}

export function statusOf(value: unknown): TaskStatus {
  return value === 'done' || value === 'skipped' || value === 'trashed' ? value : 'open'
}

const EPOCH = '1970-01-01T00:00:00.000Z'

function s(value: FValue | undefined): string | undefined {
  const v = val(value)
  return typeof v === 'string' ? v : undefined
}

function n(value: FValue | undefined): number | undefined {
  const v = val(value)
  return typeof v === 'number' && Number.isFinite(v) ? v : undefined
}

function b(value: FValue | undefined): boolean {
  return val(value) === true
}

function maps(value: FValue | undefined): Record<string, unknown>[] {
  const v = val(value)
  return Array.isArray(v)
    ? v.filter((x): x is Record<string, unknown> => !!x && typeof x === 'object' && !Array.isArray(x))
    : []
}

function strings(value: FValue | undefined): string[] {
  const v = val(value)
  return Array.isArray(v) ? v.filter((x): x is string => typeof x === 'string') : []
}

function dateOrNull(value: FValue | undefined): string | null {
  const v = s(value)
  return v && isDate(v) ? v : null
}

function timeOrNull(value: FValue | undefined): string | null {
  const v = s(value)
  return v && isTime(v) ? v : null
}

export function decodeTask(id: string, f: Fields): Task {
  return {
    id,
    title: s(f.title) ?? '',
    notes: s(f.notes) ?? '',
    status: statusOf(s(f.status)),
    priority: Math.min(4, Math.max(1, Math.trunc(n(f.priority) ?? 4))),
    due: dateOrNull(f.due),
    dueTime: timeOrNull(f.dueTime),
    start: dateOrNull(f.start),
    deadline: dateOrNull(f.deadline),
    evening: b(f.evening),
    someday: b(f.someday),
    areaId: s(f.areaId) ?? null,
    projectId: s(f.projectId) ?? null,
    sectionId: s(f.sectionId) ?? null,
    parentId: s(f.parentId) ?? null,
    tags: strings(f.tags).filter(Boolean),
    checklist: maps(f.checklist)
      .filter((m) => typeof m.id === 'string' && typeof m.text === 'string')
      .map((m) => ({ id: String(m.id), text: String(m.text), done: m.done === true })),
    recurrence: decodeRule(f.recurrence),
    reminders: maps(f.reminders).flatMap((m): Reminder[] => {
      if (typeof m.before === 'number') return [{ before: m.before }]
      if (typeof m.date === 'string' && typeof m.time === 'string' && isDate(m.date) && isTime(m.time)) {
        return [{ date: m.date, time: m.time }]
      }
      return []
    }),
    snoozedUntil: s(f.snoozedUntil) ?? null,
    order: n(f.order) ?? 0,
    todayOrder: n(f.todayOrder) ?? null,
    northStarOn: dateOrNull(f.northStarOn),
    attachments: maps(f.attachments).map((m) => ({
      id: typeof m.id === 'string' ? m.id : '',
      name: typeof m.name === 'string' ? m.name : '',
      size: typeof m.size === 'number' ? m.size : 0,
      mime: typeof m.mime === 'string' ? m.mime : '',
      path: typeof m.path === 'string' ? m.path : null,
    })),
    activity: maps(f.activity).flatMap((m) => {
      const at = typeof m.at === 'string' ? m.at : undefined
      if (!at) return []
      return [{ at, text: typeof m.text === 'string' ? m.text : '', device: typeof m.device === 'string' ? m.device : '' }]
    }),
    createdAt: s(f.createdAt) ?? EPOCH,
    updatedAt: s(f.updatedAt) ?? EPOCH,
    completedAt: s(f.completedAt) ?? null,
    trashedAt: s(f.trashedAt) ?? null,
    trashedFrom: s(f.trashedFrom) == null ? null : statusOf(s(f.trashedFrom)),
    detached: b(f.detached),
  }
}

export function decodeRule(value: FValue | undefined): Recurrence | null {
  const raw = val(value)
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return null
  const m = raw as Record<string, unknown>
  const freq = m.freq
  if (freq !== 'daily' && freq !== 'weekly' && freq !== 'monthly' && freq !== 'yearly') return null
  const interval = typeof m.interval === 'number' ? Math.max(1, Math.trunc(m.interval)) : 1
  const monthDay = (() => {
    const md = m.monthDay
    if (!md || typeof md !== 'object' || Array.isArray(md)) return null
    const x = md as Record<string, unknown>
    if (typeof x.day === 'number') return { day: Math.trunc(x.day) }
    if (typeof x.n === 'number' && typeof x.weekday === 'number') {
      return { n: Math.trunc(x.n), weekday: Math.trunc(x.weekday) }
    }
    return null
  })()
  const end = (() => {
    const e = m.end
    if (!e || typeof e !== 'object' || Array.isArray(e)) return null
    const x = e as Record<string, unknown>
    if (typeof x.date === 'string' && isDate(x.date)) return { date: x.date }
    if (typeof x.count === 'number') return { count: Math.trunc(x.count) }
    return null
  })()
  return {
    freq,
    interval,
    mode: m.mode === 'after' ? 'after' : 'schedule',
    weekdays: Array.isArray(m.weekdays)
      ? [...new Set(m.weekdays.filter((d): d is number => typeof d === 'number' && d >= 1 && d <= 7))].sort((a, b) => a - b)
      : [],
    monthDay,
    end,
    occurrences: typeof m.occurrences === 'number' ? Math.trunc(m.occurrences) : 0,
    anchor: typeof m.anchor === 'string' && isDate(m.anchor) ? m.anchor : null,
  }
}

export function encodeRule(rule: Recurrence): Fields {
  return {
    freq: fv.str(rule.freq),
    interval: fv.int(rule.interval),
    mode: fv.str(rule.mode),
    weekdays: fv.arr(rule.weekdays.map(fv.int)),
    monthDay:
      rule.monthDay == null
        ? fv.nul()
        : 'day' in rule.monthDay
          ? fv.map({ day: fv.int(rule.monthDay.day) })
          : fv.map({ n: fv.int(rule.monthDay.n), weekday: fv.int(rule.monthDay.weekday) }),
    end:
      rule.end == null
        ? fv.nul()
        : 'date' in rule.end
          ? fv.map({ date: fv.str(rule.end.date) })
          : fv.map({ count: fv.int(rule.end.count) }),
    occurrences: fv.int(rule.occurrences),
    anchor: fv.optStr(rule.anchor),
  }
}

export function encodeReminder(reminder: Reminder): Fields {
  return 'before' in reminder
    ? { before: fv.int(reminder.before) }
    : { date: fv.str(reminder.date), time: fv.str(reminder.time) }
}

export function encodeChecklistItem(item: ChecklistItem): Fields {
  return { id: fv.str(item.id), text: fv.str(item.text), done: fv.bool(item.done) }
}

export function encodeActivity(entry: ActivityEntry): Fields {
  return { at: fv.ts(entry.at), text: fv.str(entry.text), device: fv.str(entry.device) }
}

/** The exact wire shape Codec.encode(Task) produces. */
export function encodeTask(t: Task): Fields {
  return {
    title: fv.str(t.title),
    notes: fv.str(t.notes),
    status: fv.str(t.status),
    priority: fv.int(t.priority),
    due: fv.optStr(t.due),
    dueTime: fv.optStr(t.dueTime),
    start: fv.optStr(t.start),
    deadline: fv.optStr(t.deadline),
    evening: fv.bool(t.evening),
    someday: fv.bool(t.someday),
    areaId: fv.optStr(t.areaId),
    projectId: fv.optStr(t.projectId),
    sectionId: fv.optStr(t.sectionId),
    parentId: fv.optStr(t.parentId),
    tags: fv.strArr(t.tags),
    checklist: fv.arr(t.checklist.map((i) => fv.map(encodeChecklistItem(i)))),
    recurrence: t.recurrence ? fv.map(encodeRule(t.recurrence)) : fv.nul(),
    reminders: fv.arr(t.reminders.map((r) => fv.map(encodeReminder(r)))),
    snoozedUntil: fv.optTs(t.snoozedUntil),
    order: fv.dbl(t.order),
    todayOrder: t.todayOrder == null ? fv.nul() : fv.dbl(t.todayOrder),
    northStarOn: fv.optStr(t.northStarOn),
    attachments: fv.arr(
      t.attachments.map((a) =>
        fv.map({
          id: fv.str(a.id),
          name: fv.str(a.name),
          size: fv.int(a.size),
          mime: fv.str(a.mime),
          path: fv.optStr(a.path),
        }),
      ),
    ),
    activity: fv.arr(t.activity.map((a) => fv.map(encodeActivity(a)))),
    createdAt: fv.ts(t.createdAt),
    updatedAt: fv.ts(t.updatedAt),
    completedAt: fv.optTs(t.completedAt),
    trashedAt: fv.optTs(t.trashedAt),
    trashedFrom: fv.optStr(t.trashedFrom),
    detached: fv.bool(t.detached),
  }
}

export function defaultTask(): Task {
  return {
    id: newId(),
    title: '',
    notes: '',
    status: 'open',
    priority: 4,
    due: null,
    dueTime: null,
    start: null,
    deadline: null,
    evening: false,
    someday: false,
    areaId: null,
    projectId: null,
    sectionId: null,
    parentId: null,
    tags: [],
    checklist: [],
    recurrence: null,
    reminders: [],
    snoozedUntil: null,
    order: 0,
    todayOrder: null,
    northStarOn: null,
    attachments: [],
    activity: [],
    createdAt: EPOCH,
    updatedAt: EPOCH,
    completedAt: null,
    trashedAt: null,
    trashedFrom: null,
    detached: false,
  }
}

export function encodeProject(p: Project): Fields {
  return {
    name: fv.str(p.name),
    areaId: fv.optStr(p.areaId),
    color: fv.str(p.color),
    notes: fv.str(p.notes),
    deadline: fv.optStr(p.deadline),
    sections: fv.arr(
      p.sections.map((s) =>
        fv.map({
          id: fv.str(s.id),
          name: fv.str(s.name),
          order: fv.dbl(s.order),
          collapsed: fv.bool(s.collapsed),
        }),
      ),
    ),
    order: fv.dbl(p.order),
    completed: fv.bool(p.completed),
    layout: fv.str(p.layout),
  }
}

export function encodeArea(a: Area): Fields {
  return { name: fv.str(a.name), color: fv.str(a.color), order: fv.dbl(a.order) }
}

export function encodeFilter(f: SavedFilter): Fields {
  return { name: fv.str(f.name), query: fv.str(f.query), order: fv.dbl(f.order) }
}

export const PROJECT_COLORS = ['sky', 'mint', 'lilac', 'rose', 'sand', 'sage', 'coral', 'slate'] as const

export function decodeArea(id: string, f: Fields): Area {
  return {
    id,
    name: s(f.name) ?? '',
    color: s(f.color) ?? 'slate',
    order: n(f.order) ?? 0,
  }
}

export function decodeProject(id: string, f: Fields): Project {
  return {
    id,
    name: s(f.name) ?? '',
    areaId: s(f.areaId) ?? null,
    color: s(f.color) ?? 'slate',
    notes: s(f.notes) ?? '',
    deadline: dateOrNull(f.deadline),
    sections: maps(f.sections).map((m) => ({
      id: typeof m.id === 'string' ? m.id : '',
      name: typeof m.name === 'string' ? m.name : '',
      order: typeof m.order === 'number' ? m.order : 0,
      collapsed: m.collapsed === true,
    })),
    order: n(f.order) ?? 0,
    completed: b(f.completed),
    layout: s(f.layout) ?? 'list',
  }
}

export function decodeFilter(id: string, f: Fields): SavedFilter {
  return { id, name: s(f.name) ?? '', query: s(f.query) ?? '', order: n(f.order) ?? 0 }
}

export function docToTask(doc: Doc): Task {
  return decodeTask(doc.id, doc.fields)
}

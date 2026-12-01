import { isDate } from './dates.js'
import type { Area, Project, Task, TaskStatus } from './model.js'
import { isInbox } from './views.js'

/**
 * A port of android/core/domain/.../FilterQuery.kt: the same language Search and saved filters use.
 *
 *   query := or
 *   or    := and ("OR" and)*
 *   and   := unary (["AND"] unary)*        juxtaposition means AND
 *   unary := ("NOT" | "-") unary | "(" or ")" | atom
 *   atom  := field ":" [op] value | "#name" | "@tag" | word | "quoted phrase"
 */

export type Node =
  | { type: 'all' }
  | { type: 'and'; parts: Node[] }
  | { type: 'or'; parts: Node[] }
  | { type: 'not'; inner: Node }
  | { type: 'field'; field: string; op: string; value: string }
  | { type: 'ref'; name: string; tagOnly: boolean }
  | { type: 'text'; text: string }

export class ParseError extends Error {
  constructor(message: string, readonly position: number) {
    super(message)
    this.name = 'ParseError'
  }
}

export interface Context {
  today: string
  projects: Project[]
  areas: Area[]
  subtaskParents: Set<string>
}

const FIELDS = new Set(['priority', 'p', 'due', 'start', 'deadline', 'is', 'has', 'no'])
const IS = new Set(['open', 'done', 'someday', 'repeating', 'inbox', 'evening', 'trashed'])
const HAS = new Set(['deadline', 'reminder', 'notes', 'date', 'time', 'subtasks', 'start', 'checklist'])
const NO = new Set(['date', 'project', 'tags', 'deadline'])
const OPS = ['<=', '>=', '<', '>', '=']

type Tok =
  | { kind: 'word'; text: string; quoted: boolean; pos: number }
  | { kind: 'lparen'; pos: number }
  | { kind: 'rparen'; pos: number }

function tokenize(input: string): Tok[] {
  const out: Tok[] = []
  let i = 0
  while (i < input.length) {
    const ch = input[i]
    if (ch === ' ' || ch === '\t' || ch === '\n' || ch === '\r') {
      i++
    } else if (ch === '(') {
      out.push({ kind: 'lparen', pos: i++ })
    } else if (ch === ')') {
      out.push({ kind: 'rparen', pos: i++ })
    } else if (ch === '"') {
      const end = input.indexOf('"', i + 1)
      if (end < 0) throw new ParseError('Missing closing quote', i)
      out.push({ kind: 'word', text: input.slice(i + 1, end), quoted: true, pos: i })
      i = end + 1
    } else {
      const start = i
      while (i < input.length && input[i] !== ' ' && input[i] !== '\t' && input[i] !== '\n' && input[i] !== '\r' && input[i] !== '(' && input[i] !== ')') {
        if (input[i] === '"') {
          const end = input.indexOf('"', i + 1)
          if (end < 0) throw new ParseError('Missing closing quote', i)
          i = end + 1
        } else {
          i++
        }
      }
      out.push({ kind: 'word', text: input.slice(start, i), quoted: false, pos: start })
    }
  }
  return out
}

export function parse(query: string): Node {
  const toks = tokenize(query)
  if (!toks.length) return { type: 'all' }
  let p = 0
  const peek = () => toks[p]
  const isKw = (t: Tok | undefined, kw: string) => t?.kind === 'word' && !t.quoted && t.text === kw

  const unary = (): Node => {
    const t = peek()
    if (!t) throw new ParseError('Expected a condition', query.length)
    const pos = t.pos
    if (isKw(t, 'NOT')) {
      p++
      return { type: 'not', inner: unary() }
    }
    if (t.kind === 'word' && !t.quoted && t.text.startsWith('-') && t.text.length > 1) {
      p++
      return { type: 'not', inner: atom({ ...t, text: t.text.slice(1), pos: t.pos + 1 }) }
    }
    if (t.kind === 'lparen') {
      p++
      const inner = orExpr()
      const close = peek()
      if (close?.kind !== 'rparen') throw new ParseError('Missing )', close?.pos ?? query.length)
      p++
      return inner
    }
    if (t.kind === 'rparen') throw new ParseError('Unexpected )', t.pos)
    if (t.kind === 'word' && !t.quoted && (t.text === 'AND' || t.text === 'OR')) {
      throw new ParseError(`${t.text} needs a condition before it`, t.pos)
    }
    if (t.kind !== 'word') throw new ParseError('Expected a condition', pos)
    p++
    return atom(t)
  }

  const andExpr = (): Node => {
    const parts = [unary()]
    while (true) {
      const t = peek()
      if (!t || t.kind === 'rparen' || isKw(t, 'OR')) break
      if (isKw(t, 'AND')) {
        p++
        if (!peek()) throw new ParseError('AND needs a condition after it', t.pos)
      }
      parts.push(unary())
    }
    return parts.length === 1 ? parts[0] : { type: 'and', parts }
  }

  const orExpr = (): Node => {
    const parts = [andExpr()]
    while (isKw(peek(), 'OR')) {
      const at = peek()!.pos
      p++
      if (!peek()) throw new ParseError('OR needs a condition after it', at)
      parts.push(andExpr())
    }
    return parts.length === 1 ? parts[0] : { type: 'or', parts }
  }

  const node = orExpr()
  const trailing = peek()
  if (trailing) throw new ParseError(trailing.kind === 'rparen' ? 'Unexpected )' : 'Unexpected text', trailing.pos)
  return node
}

function atom(w: Extract<Tok, { kind: 'word' }>): Node {
  const text = w.text
  if (w.quoted) return { type: 'text', text }
  if (text.startsWith('#') && text.length > 1) return { type: 'ref', name: text.slice(1).replace(/^"|"$/g, ''), tagOnly: false }
  if (text.startsWith('@') && text.length > 1) return { type: 'ref', name: text.slice(1).replace(/^"|"$/g, ''), tagOnly: true }
  const colon = text.indexOf(':')
  if (colon > 0) {
    const field = text.slice(0, colon).toLowerCase()
    if (FIELDS.has(field)) {
      let rest = text.slice(colon + 1)
      const op = OPS.find((candidate) => rest.startsWith(candidate)) ?? '='
      if (rest.startsWith(op)) rest = rest.slice(op.length)
      if (!rest) throw new ParseError(`${field}: needs a value`, w.pos + colon + 1)
      const normalised = field === 'p' ? 'priority' : field
      validate(normalised, op, rest.toLowerCase(), w.pos)
      return { type: 'field', field: normalised, op, value: rest.toLowerCase() }
    }
  }
  return { type: 'text', text }
}

function validate(field: string, op: string, value: string, pos: number): void {
  if (field === 'priority' && priorityOf(value) == null) throw new ParseError('Priority is p1 to p4', pos)
  if (field === 'due' || field === 'start' || field === 'deadline') {
    if (value !== 'none' && value !== 'any' && value !== 'overdue' && dateOf(value, '2000-01-01') == null) {
      throw new ParseError('Use today, tomorrow, overdue, none, 7d or a date like 2026-12-01', pos)
    }
  }
  if (field === 'is' && (!IS.has(value) || op !== '=')) {
    throw new ParseError(`is: takes ${[...IS].join(', ')}`, pos)
  }
  if (field === 'has' && (!HAS.has(value) || op !== '=')) {
    throw new ParseError(`has: takes ${[...HAS].join(', ')}`, pos)
  }
  if (field === 'no' && (!NO.has(value) || op !== '=')) {
    throw new ParseError(`no: takes ${[...NO].join(', ')}`, pos)
  }
}

function priorityOf(value: string): number | null {
  const n = Number(value.replace(/^p/, ''))
  return Number.isInteger(n) && n >= 1 && n <= 4 ? n : null
}

function dateOf(value: string, today: string): string | null {
  if (value === 'today') return today
  if (value === 'tomorrow') return addDays(today, 1)
  if (value === 'yesterday') return addDays(today, -1)
  const days = /^(-?\d+)d$/.exec(value)
  if (days) return addDays(today, Number(days[1]))
  const weeks = /^(-?\d+)w$/.exec(value)
  if (weeks) return addDays(today, Number(weeks[1]) * 7)
  return isDate(value) ? value : null
}

function addDays(date: string, n: number): string {
  const d = new Date(`${date}T00:00:00Z`)
  d.setUTCDate(d.getUTCDate() + n)
  return d.toISOString().slice(0, 10)
}

export function matches(node: Node, t: Task, ctx: Context): boolean {
  switch (node.type) {
    case 'all':
      return true
    case 'and':
      return node.parts.every((part) => matches(part, t, ctx))
    case 'or':
      return node.parts.some((part) => matches(part, t, ctx))
    case 'not':
      return !matches(node.inner, t, ctx)
    case 'text':
      return (
        !node.text.trim() ||
        [t.title, t.notes].some((s) => s.toLowerCase().includes(node.text.toLowerCase())) ||
        t.checklist.some((i) => i.text.toLowerCase().includes(node.text.toLowerCase()))
      )
    case 'ref':
      return refMatches(node.name, node.tagOnly, t, ctx)
    case 'field':
      return fieldMatches(node.field, node.op, node.value, t, ctx)
  }
}

function refMatches(raw: string, tagOnly: boolean, t: Task, ctx: Context): boolean {
  const name = raw.replace(/-/g, ' ')
  const same = (a: string) =>
    a.toLowerCase() === raw.toLowerCase() ||
    a.toLowerCase() === name.toLowerCase() ||
    a.replace(/ /g, '-').toLowerCase() === raw.toLowerCase()
  if (!tagOnly) {
    const project = ctx.projects.find((p) => same(p.name))
    const area = ctx.areas.find((a) => same(a.name))
    if (project || area) {
      return (
        (project != null && t.projectId === project.id) ||
        (area != null && (t.areaId === area.id || ctx.projects.some((p) => p.id === t.projectId && p.areaId === area.id)))
      )
    }
  }
  return t.tags.some(same)
}

function fieldMatches(field: string, op: string, value: string, t: Task, ctx: Context): boolean {
  if (field === 'priority') {
    const want = priorityOf(value)
    if (want == null) return false
    // "Higher" priority is a smaller number: priority:>=p2 means p1 or p2.
    if (op === '=') return t.priority === want
    if (op === '<') return t.priority > want
    if (op === '<=') return t.priority >= want
    if (op === '>') return t.priority < want
    return t.priority <= want
  }
  if (field === 'due' || field === 'start' || field === 'deadline') {
    const d = field === 'due' ? t.due : field === 'start' ? t.start : t.deadline
    if (value === 'none') return d == null
    if (value === 'any') return d != null
    if (value === 'overdue') return d != null && d < ctx.today && t.status === 'open'
    const target = dateOf(value, ctx.today)
    if (target == null || d == null) return false
    if (op === '<') return d < target
    if (op === '<=') return d <= target
    if (op === '>') return d > target
    if (op === '>=') return d >= target
    return d === target
  }
  if (field === 'is') {
    switch (value) {
      case 'open': return t.status === 'open'
      case 'done': return t.status === 'done'
      case 'trashed': return t.status === 'trashed'
      case 'someday': return t.someday
      case 'repeating': return t.recurrence != null
      case 'inbox': return isInbox(t)
      case 'evening': return t.evening
      default: return false
    }
  }
  if (field === 'has') {
    switch (value) {
      case 'deadline': return t.deadline != null
      case 'reminder': return t.reminders.length > 0
      case 'notes': return t.notes.trim().length > 0
      case 'date': return t.due != null
      case 'time': return t.dueTime != null
      case 'start': return t.start != null
      case 'checklist': return t.checklist.length > 0
      case 'subtasks': return ctx.subtaskParents.has(t.id)
      default: return false
    }
  }
  if (field === 'no') {
    switch (value) {
      case 'date': return t.due == null && !t.someday
      case 'project': return t.projectId == null && t.areaId == null
      case 'tags': return t.tags.length === 0
      case 'deadline': return t.deadline == null
      default: return false
    }
  }
  return false
}

/** Does the query mention completion state? If not, results show open tasks only. */
export function mentionsStatus(node: Node): boolean {
  if (node.type === 'and' || node.type === 'or') return node.parts.some(mentionsStatus)
  if (node.type === 'not') return mentionsStatus(node.inner)
  return node.type === 'field' && node.field === 'is' && ['open', 'done', 'trashed'].includes(node.value)
}

export function run(query: string, tasks: Task[], ctx: Context): Task[] {
  const node = parse(query)
  const status = mentionsStatus(node)
  return tasks
    .filter(
      (t) =>
        (status || t.status === 'open') &&
        (t.status !== 'trashed' || status) &&
        matches(node, t, ctx),
    )
    .sort(
      (a, b) =>
        Number(a.status !== 'open') - Number(b.status !== 'open') ||
        (a.due ?? '9999-12-31').localeCompare(b.due ?? '9999-12-31') ||
        a.priority - b.priority ||
        a.order - b.order,
    )
}

export function subtaskParents(tasks: Task[]): Set<string> {
  return new Set(tasks.map((t) => t.parentId).filter((id): id is string => !!id))
}

// keep TaskStatus imported for the sorted comparison type above
export type { TaskStatus }

// ---------------------------------------------------------------- builder model (FilterQuery.Builder)

export interface Condition {
  field: string
  op: string
  value: string
  negate: boolean
}

const quoteIfNeeded = (s: string) => (/\s/.test(s) ? `"${s}"` : s)

export function conditionText(c: Condition): string {
  const atom =
    c.field === 'project' ? '#' + quoteIfNeeded(c.value)
    : c.field === 'tag' ? '@' + quoteIfNeeded(c.value)
    : c.field === 'text' ? (/\s/.test(c.value) ? `"${c.value}"` : c.value)
    : `${c.field}:${c.op === '=' ? '' : c.op}${c.value}`
  return c.negate ? '-' + atom : atom
}

export function builderText(any: boolean, conds: Condition[]): string {
  return conds.map(conditionText).join(any ? ' OR ' : ' AND ')
}

/** The builder can show a query when it is one flat AND or OR of simple conditions; null otherwise. */
export function toBuilder(query: string): { any: boolean; conditions: Condition[] } | null {
  let node: Node
  try {
    node = parse(query)
  } catch {
    return null
  }
  const cond = (n: Node): Condition | null => {
    if (n.type === 'field') return { field: n.field === 'p' ? 'priority' : n.field, op: n.op, value: n.value, negate: false }
    if (n.type === 'ref') return { field: n.tagOnly ? 'tag' : 'project', op: '=', value: n.name, negate: false }
    if (n.type === 'text') return { field: 'text', op: '=', value: n.text, negate: false }
    if (n.type === 'not') {
      const c = cond(n.inner)
      return c && !c.negate ? { ...c, negate: true } : null
    }
    return null
  }
  if (node.type === 'all') return { any: false, conditions: [] }
  if (node.type === 'and' || node.type === 'or') {
    const cs = node.parts.map(cond)
    return cs.every(Boolean) ? { any: node.type === 'or', conditions: cs as Condition[] } : null
  }
  const c = cond(node)
  return c ? { any: false, conditions: [c] } : null
}

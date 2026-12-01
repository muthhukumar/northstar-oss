import { timingSafeEqual } from 'node:crypto'
import { createServer, type IncomingMessage } from 'node:http'
import { McpServer } from '@modelcontextprotocol/sdk/server/mcp.js'
import { StdioServerTransport } from '@modelcontextprotocol/sdk/server/stdio.js'
import { StreamableHTTPServerTransport } from '@modelcontextprotocol/sdk/server/streamableHttp.js'
import { z } from 'zod'
import { loadSettings, type Settings } from './config.js'
import { addDays, isDate, isTime, todayInZone } from './dates.js'
import { FirestoreClient } from './firestore.js'
import * as Filter from './filter.js'
import {
  defaultTask,
  newId,
  type ActivityEntry,
  type Area,
  type ChecklistItem,
  type Project,
  type Recurrence,
  type Reminder,
  type SavedFilter,
  type Task,
  type TaskStatus,
} from './model.js'
import { TaskOps } from './ops.js'
import { describe as describeRecurrence } from './recurrences.js'
import { activeClaim, describePriority, normalizeTag, pick, type Scope } from './select.js'
import { resolveArea, resolveProject, resolveTask, Store, type Snapshot } from './store.js'
import * as Views from './views.js'

/* ------------------------------------------------------------------ shared schema bits */

const idArg = z
  .string()
  .min(4)
  .describe('Task id, or a unique prefix of at least 4 characters')
const dateArg = z.string().refine(isDate, 'Use a calendar date like 2026-11-14')
const timeArg = z.string().refine(isTime, 'Use a 24-hour time like 09:30')
const nullableDate = z.union([dateArg, z.null()])
const nullableTime = z.union([timeArg, z.null()])
const priorityArg = z.number().int().min(1).max(4)
const weekdayArg = z.union([
  z.number().int().min(1).max(7),
  z.enum(['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun']),
])

const recurrenceArg = z
  .object({
    frequency: z.enum(['daily', 'weekly', 'monthly', 'yearly']),
    interval: z.number().int().min(1).max(365).optional().describe('Every N days/weeks/months/years'),
    mode: z.enum(['schedule', 'after']).optional().describe('schedule = fixed dates; after = N after completion'),
    weekdays: z.array(weekdayArg).optional().describe('Weekly days, or daily = every chosen weekday'),
    month_day: z.number().int().min(-1).max(31).optional().describe('Monthly day; -1 = last day'),
    month_nth: z
      .object({ n: z.number().int().min(-1).max(5), weekday: weekdayArg })
      .optional()
      .describe('Monthly nth weekday, e.g. the 2nd Monday or -1 = last'),
    end: z
      .object({ date: dateArg.optional(), count: z.number().int().min(1).optional() })
      .optional()
      .describe('Until a date, or after N occurrences'),
  })
  .describe('A repeat rule in the app’s own shape')

const reminderArg = z.union([
  z.object({ before: z.number().int().min(0).max(100_000).describe('Minutes before due date+time (or the default time)') }),
  z.object({ date: dateArg, time: timeArg }),
])

const checklistArg = z
  .array(
    z.union([
      z.string(),
      z.object({ text: z.string(), done: z.boolean().optional() }),
    ]),
  )
  .max(200)

/* ------------------------------------------------------------------ output shaping */

const json = (value: unknown) => ({
  content: [{ type: 'text' as const, text: JSON.stringify(value, null, 2) }],
})

async function tool(body: () => Promise<unknown>) {
  try {
    return json(await body())
  } catch (error) {
    const message =
      error instanceof Filter.ParseError
        ? `${error.message} (at character ${error.position})`
        : (error as Error).message
    return { content: [{ type: 'text' as const, text: message }], isError: true }
  }
}

function projectOf(t: Task, snap: Snapshot): Project | undefined {
  return t.projectId ? snap.projects.find((p) => p.id === t.projectId) : undefined
}

function areaOf(t: Task, snap: Snapshot): Area | undefined {
  const project = projectOf(t, snap)
  const id = t.areaId ?? project?.areaId ?? null
  return id ? snap.areas.find((a) => a.id === id) : undefined
}

function filterContext(snap: Snapshot, today: string): Filter.Context {
  return { today, projects: snap.projects, areas: snap.areas, subtaskParents: Filter.subtaskParents(snap.tasks) }
}

function resolveFilter(snap: Snapshot, key: string): SavedFilter {
  const q = key.trim().toLowerCase()
  const found =
    snap.filters.find((f) => f.id === key.trim()) ?? snap.filters.find((f) => f.name.trim().toLowerCase() === q)
  if (!found) {
    const names = snap.filters.map((f) => f.name).join(', ')
    throw new Error(`No saved filter "${key}".${names ? ` Saved filters: ${names}.` : ' There are no saved filters.'}`)
  }
  return found
}

function row(t: Task, snap: Snapshot) {
  const project = projectOf(t, snap)
  const area = areaOf(t, snap)
  const claim = activeClaim(t)
  return {
    id: t.id,
    title: t.title,
    status: t.status,
    priority: t.priority,
    priorityLabel: describePriority(t.priority),
    due: t.due,
    dueTime: t.dueTime,
    start: t.start,
    deadline: t.deadline,
    evening: t.evening,
    someday: t.someday,
    project: project?.name ?? null,
    area: area?.name ?? null,
    tags: t.tags,
    checklist: { done: t.checklist.filter((i) => i.done).length, total: t.checklist.length },
    hasNotes: t.notes.trim().length > 0,
    repeating: t.recurrence ? describeRecurrence(t.recurrence) : null,
    claimedBy: claim?.agent ?? null,
    parentId: t.parentId,
    subtasks: snap.tasks.filter((x) => x.parentId === t.id && x.status !== 'trashed').length,
    updatedAt: t.updatedAt,
  }
}

function detail(t: Task, snap: Snapshot) {
  const project = projectOf(t, snap)
  const area = areaOf(t, snap)
  const section = project?.sections.find((s) => s.id === t.sectionId)
  const parent = t.parentId ? snap.tasks.find((x) => x.id === t.parentId) : undefined
  return {
    ...row(t, snap),
    notes: t.notes,
    checklist: t.checklist,
    section: section?.name ?? null,
    parent: parent ? { id: parent.id, title: parent.title } : null,
    subtasks: snap.tasks
      .filter((x) => x.parentId === t.id && x.status !== 'trashed')
      .map((x) => ({ id: x.id, title: x.title, status: x.status, done: x.status === 'done' })),
    recurrence: t.recurrence ? { description: describeRecurrence(t.recurrence), ...t.recurrence } : null,
    reminders: t.reminders,
    attachments: t.attachments.map((a) => ({ name: a.name, size: a.size, mime: a.mime })),
    activity: t.activity.slice(-50),
    createdAt: t.createdAt,
    updatedAt: t.updatedAt,
    completedAt: t.completedAt,
    trashedAt: t.trashedAt,
    trashedFrom: t.trashedFrom,
    northStarOn: t.northStarOn,
    todayOrder: t.todayOrder,
    order: t.order,
    detached: t.detached,
  }
}

function normaliseTags(tags: string[]): string[] {
  const seen = new Set<string>()
  const out: string[] = []
  for (const raw of tags) {
    const tag = raw.trim().replace(/^#/, '')
    if (!tag) continue
    const key = tag.toLowerCase()
    if (seen.has(key)) continue
    seen.add(key)
    out.push(tag)
  }
  return out
}

function checkTitle(title: string): string {
  const value = title.trim()
  if (!value) throw new Error('A task needs a title.')
  if (value.length > 2000) throw new Error('A title can be at most 2000 characters.')
  return value
}

function checkNotes(notes: string): string {
  if (notes.length > 100_000) throw new Error('Notes can be at most 100000 characters.')
  return notes
}

function recurrenceFromInput(input: z.infer<typeof recurrenceArg>, today: string): Recurrence {
  if (input.month_day != null && input.month_nth != null) {
    throw new Error('Use month_day or month_nth, not both.')
  }
  if (input.end?.date && input.end?.count) throw new Error('Use end.date or end.count, not both.')
  const weekdays = [...new Set((input.weekdays ?? []).map((d) => (typeof d === 'number' ? d : ['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun'].indexOf(d) + 1)))].sort((a, b) => a - b)
  const monthDay = input.month_day != null
    ? { day: input.month_day }
    : input.month_nth != null
      ? {
          n: input.month_nth.n,
          weekday:
            typeof input.month_nth.weekday === 'number'
              ? input.month_nth.weekday
              : ['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun'].indexOf(input.month_nth.weekday) + 1,
        }
      : null
  const end = input.end?.date ? { date: input.end.date } : input.end?.count ? { count: input.end.count } : null
  return {
    freq: input.frequency,
    interval: input.interval ?? 1,
    mode: input.mode ?? 'schedule',
    weekdays,
    monthDay,
    end,
    occurrences: 0,
    anchor: null,
  }
}

/* ------------------------------------------------------------------ tool context */

export interface Ctx {
  store: Store
  ops: TaskOps
  settings: Settings
  today(): string
}

function makeTask(input: {
  title: string
  notes?: string
  due?: string | null
  dueTime?: string | null
  start?: string | null
  deadline?: string | null
  evening?: boolean
  someday?: boolean
  priority?: number
  project?: string | null
  area?: string | null
  section?: string | null
  parent?: string | null
  tags?: string[]
  checklist?: z.infer<typeof checklistArg>
  recurrence?: z.infer<typeof recurrenceArg> | null
  reminders?: z.infer<typeof reminderArg>[]
}, snap: Snapshot, ctx: Ctx): Task {
  const today = ctx.today()
  const project = input.project ? resolveProject(snap.projects, input.project) : undefined
  const area = input.area ? resolveArea(snap.areas, input.area) : undefined
  let sectionId: string | null = null
  if (input.section) {
    if (!project) throw new Error('A section needs a project.')
    const section = project.sections.find((s) => s.id === input.section || s.name.toLowerCase() === input.section!.toLowerCase())
    if (!section) throw new Error(`Project "${project.name}" has no section "${input.section}".`)
    sectionId = section.id
  }
  let parentId: string | null = null
  if (input.parent) {
    const parent = resolveTask(snap.tasks, input.parent)
    if (parent.parentId) throw new Error('Subtasks are one level deep: that task is already a subtask.')
    parentId = parent.id
  }

  const recurrence = input.recurrence ? recurrenceFromInput(input.recurrence, today) : null
  const someday = input.someday ?? false
  const due = someday ? null : input.due ?? (recurrence ? today : null)
  const dueTime = due == null && !recurrence ? null : input.dueTime ?? null
  const reminders: Reminder[] = (input.reminders ?? []).map((r) => ('before' in r ? { before: r.before } : { date: r.date, time: r.time }))
  const base = defaultTask()
  return {
    ...base,
    title: checkTitle(input.title),
    notes: checkNotes(input.notes ?? ''),
    priority: input.priority ?? 4,
    due,
    dueTime,
    start: input.start ?? null,
    deadline: input.deadline ?? null,
    evening: due == null ? false : input.evening ?? false,
    someday,
    projectId: project?.id ?? null,
    areaId: input.area ? area!.id : project?.areaId ?? null,
    sectionId,
    parentId,
    tags: normaliseTags(input.tags ?? []),
    checklist: (input.checklist ?? []).map((item) =>
      typeof item === 'string'
        ? { id: newId(), text: item, done: false }
        : { id: newId(), text: item.text, done: item.done ?? false },
    ),
    recurrence,
    reminders: reminders.length || !(due && dueTime) ? reminders : [{ before: 0 }],
    order: Date.now(),
    createdAt: ctx.ops.now(),
    updatedAt: ctx.ops.now(),
  }
}

/* ------------------------------------------------------------------ server */

export function buildServer(ctx: Ctx): McpServer {
  const { store, ops, settings } = ctx
  const agent = settings.agent
  const tag = settings.tag

  const server = new McpServer(
    { name: 'northstar', version: '0.1.0' },
    {
      instructions: [
        `Northstar is the user's task list. You act as "${agent}"; tasks tagged #${tag} are offered to you.`,
        `Priority is 1–4 with 1 highest and 4 = none. Dates are calendar dates "yyyy-MM-dd"; times are "HH:mm".`,
        `Call pick_task to get the next task in exactly the order the Today screen uses. Use scope="all" to include Anytime and Inbox.`,
        `Read the brief with get_task (notes, checklist, subtasks, activity); comment with add_comment as you go, because the user reads Activity on their phone.`,
        `claim_task makes the claim visible in Activity; it is not exclusive. release_task hands a task back.`,
        `Do not invent fields. The phone rewrites whole documents, so only the fields these tools use survive.`,
        `Never hard-delete: trash_task needs confirm:true and is reversible for 30 days.`,
        `Completing or skipping a recurring task advances the series (the next occurrence is created), like the phone.`,
        `Keep changes narrow and say what you did. If something is ambiguous, comment and ask instead of guessing.`,
      ].join('\n'),
    },
  )

  server.registerTool(
    'list_tasks',
    {
      title: 'List tasks',
      description:
        "The app's own views: today (north star / from earlier / today / this evening / coming up), inbox, upcoming, anytime, someday, logbook, trash, all.",
      inputSchema: {
        view: z
          .enum(['today', 'inbox', 'upcoming', 'anytime', 'someday', 'logbook', 'trash', 'all'])
          .default('today'),
        project: z.string().optional().describe('Project id or exact name'),
        area: z.string().optional().describe('Area id or exact name (includes its projects)'),
        query: z
          .string()
          .optional()
          .describe('Narrow the view with the FilterQuery language (see search_tasks), e.g. "@claude priority:>=p2"'),
        limit: z.number().int().min(1).max(200).default(50).optional(),
      },
      annotations: { readOnlyHint: true },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const today = ctx.today()
        let groups: { name: string; tasks: Task[] }[]
        if (a.view === 'today') {
          const v = Views.todayView(snap.tasks, today)
          groups = [
            { name: 'North star', tasks: v.northStar ? [v.northStar] : [] },
            { name: 'From earlier', tasks: v.fromEarlier },
            { name: 'Today', tasks: v.today },
            { name: 'This evening', tasks: v.evening },
            { name: 'Coming up', tasks: v.comingUp },
          ]
        } else if (a.view === 'inbox') {
          groups = [{ name: 'Inbox', tasks: Views.inboxView(snap.tasks) }]
        } else if (a.view === 'upcoming') {
          groups = Views.upcomingView(snap.tasks, today).map((g) => ({
            name: g.kind === 'day' ? g.date : g.kind === 'week' ? `Week of ${g.date}` : g.month,
            tasks: g.tasks,
          }))
        } else if (a.view === 'anytime') {
          groups = Views.anytimeView(snap.tasks, snap.areas, snap.projects, today).map((g) => ({
            name: [g.area?.name, g.project?.name].filter(Boolean).join(' / ') || 'No area',
            tasks: g.tasks,
          }))
        } else if (a.view === 'someday') {
          groups = [{ name: 'Someday', tasks: Views.somedayView(snap.tasks) }]
        } else if (a.view === 'logbook') {
          groups = Views.logbookView(snap.tasks, settings.timeZone).map((g) => ({ name: g.date, tasks: g.tasks }))
        } else if (a.view === 'trash') {
          groups = [{ name: 'Trash', tasks: Views.trashView(snap.tasks) }]
        } else {
          groups = [
            {
              name: 'All',
              tasks: [...snap.tasks].sort(
                (x, y) =>
                  Number(x.status !== 'open') - Number(y.status !== 'open') ||
                  (x.due ?? '9999-12-31').localeCompare(y.due ?? '9999-12-31') ||
                  x.priority - y.priority ||
                  x.order - y.order,
              ),
            },
          ]
        }

        const project = a.project ? resolveProject(snap.projects, a.project) : undefined
        const area = a.area ? resolveArea(snap.areas, a.area) : undefined
        // The view already decides status (Logbook = done, Trash = trashed), so the query is matched
        // as-is rather than through Filter.run, which would add its own open-only default.
        const node = a.query?.trim() ? Filter.parse(a.query) : null
        const filterCtx = filterContext(snap, today)
        const keep = (t: Task) => {
          if (project && t.projectId !== project.id) return false
          if (area && t.areaId !== area.id && projectOf(t, snap)?.areaId !== area.id) return false
          return node ? Filter.matches(node, t, filterCtx) : true
        }

        const limit = a.limit ?? 50
        let left = limit
        let total = 0
        const out: { name: string; tasks: ReturnType<typeof row>[] }[] = []
        for (const group of groups) {
          const filtered = group.tasks.filter(keep)
          total += filtered.length
          if (left <= 0) continue
          const rows = filtered.slice(0, left).map((t) => row(t, snap))
          if (rows.length) out.push({ name: group.name, tasks: rows })
          left -= rows.length
        }
        return { view: a.view, today, total, returned: limit - Math.max(0, left), groups: out }
      }),
  )

  server.registerTool(
    'get_task',
    {
      title: 'Get task',
      description:
        'Everything the detail screen shows: Markdown notes, dates, checklist, subtasks, recurrence in words, reminders, attachment names and the full activity log.',
      inputSchema: { id: idArg },
      annotations: { readOnlyHint: true },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        return detail(resolveTask(snap.tasks, a.id), snap)
      }),
  )

  server.registerTool(
    'search_tasks',
    {
      title: 'Search tasks',
      description: [
        'Search with the app’s FilterQuery language (the same one Search and saved filters use), or run a saved filter by name.',
        'Terms: words and "quoted phrases" (title, notes, checklist); #project-or-area; @tag;',
        'priority:p1 (also p:1; priority:>=p2 means p2 or higher, i.e. p1 or p2); due:/start:/deadline: with today, tomorrow, yesterday, overdue, none, any, 7d, 2w or yyyy-MM-dd, and an optional <, <=, >, >= (e.g. due:<today, due:<=7d);',
        'is:open|done|trashed|someday|repeating|inbox|evening; has:deadline|reminder|notes|date|time|subtasks|start|checklist; no:date|project|tags|deadline;',
        'NOT or -, AND (or just a space), OR, parentheses. Only open tasks are returned unless the query mentions is:done/open/trashed.',
      ].join(' '),
      inputSchema: {
        query: z.string().optional().describe('e.g. "#home @errand due:<today -is:someday"'),
        filter: z.string().optional().describe('A saved filter’s id or name (see list_structure); combined with query when both are given'),
        limit: z.number().int().min(1).max(200).default(50).optional(),
      },
      annotations: { readOnlyHint: true },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const saved = a.filter ? resolveFilter(snap, a.filter) : undefined
        const parts = [saved?.query, a.query].filter((q): q is string => !!q?.trim())
        if (!parts.length) throw new Error('Pass a query, a saved filter, or both.')
        const query = parts.length === 2 ? `(${parts[0]}) (${parts[1]})` : parts[0]
        const found = Filter.run(query, snap.tasks, filterContext(snap, ctx.today()))
        const limit = a.limit ?? 50
        return {
          query,
          ...(saved ? { filter: saved.name } : {}),
          total: found.length,
          tasks: found.slice(0, limit).map((t) => row(t, snap)),
        }
      }),
  )

  server.registerTool(
    'list_structure',
    {
      title: 'List structure',
      description: 'Areas, projects (colour, deadline, sections, layout, open/done progress), saved filters, and tags with open-task counts.',
      inputSchema: {},
      annotations: { readOnlyHint: true },
    },
    () =>
      tool(async () => {
        const snap = await store.snapshot()
        const progress = Views.allProjectProgress(snap.tasks)
        const open = snap.tasks.filter((t) => t.status === 'open')
        const tagCounts = new Map<string, number>()
        for (const t of open) for (const tag of t.tags) tagCounts.set(tag, (tagCounts.get(tag) ?? 0) + 1)
        return {
          today: ctx.today(),
          areas: snap.areas
            .slice()
            .sort((a, b) => a.order - b.order)
            .map((a) => ({ id: a.id, name: a.name, color: a.color })),
          projects: snap.projects
            .slice()
            .sort((a, b) => a.order - b.order)
            .map((p) => ({
              id: p.id,
              name: p.name,
              area: p.areaId ? snap.areas.find((a) => a.id === p.areaId)?.name ?? null : null,
              color: p.color,
              deadline: p.deadline,
              layout: p.layout,
              completed: p.completed,
              progress: progress.get(p.id) ?? { done: 0, total: 0 },
              sections: [...p.sections]
                .sort((a, b) => a.order - b.order)
                .map((s) => ({
                  id: s.id,
                  name: s.name,
                  open: open.filter((t) => t.projectId === p.id && t.sectionId === s.id && t.parentId == null).length,
                })),
            })),
          tags: [...tagCounts.entries()]
            .sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]))
            .map(([name, count]) => ({ tag: name, open: count })),
          filters: snap.filters
            .slice()
            .sort((a, b) => a.order - b.order)
            .map((f) => ({ id: f.id, name: f.name, query: f.query })),
        }
      }),
  )

  server.registerTool(
    'create_project',
    {
      title: 'Create a project',
      description:
        'Creates a project like Browse → +. Fields match Codec.encode(Project); sections are created in the order given, and the project appends to the end of Browse.',
      inputSchema: {
        name: z.string().min(1),
        area: z.string().optional().describe('Area id or exact name'),
        color: z.enum(['sky', 'mint', 'lilac', 'rose', 'sand', 'sage', 'coral', 'slate']).default('slate'),
        notes: z.string().optional(),
        deadline: dateArg.optional(),
        layout: z.enum(['list', 'board', 'calendar']).default('list'),
        sections: z.array(z.string().min(1)).max(50).optional().describe('Section names, top to bottom'),
      },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const name = a.name.trim()
        if (!name) throw new Error('A project name is required.')
        if (snap.projects.some((p) => p.name.trim().toLowerCase() === name.toLowerCase())) {
          throw new Error(`A project named "${name}" already exists.`)
        }
        const area = a.area ? resolveArea(snap.areas, a.area) : undefined
        const project: Project = {
          id: newId(),
          name,
          areaId: area?.id ?? null,
          color: a.color,
          notes: a.notes?.trim() ?? '',
          deadline: a.deadline ?? null,
          sections: (a.sections ?? [])
            .map((s) => s.trim())
            .filter(Boolean)
            .map((s, i) => ({ id: newId(), name: s, order: i + 1, collapsed: false })),
          order: Date.now(),
          completed: false,
          layout: a.layout,
        }
        await store.createProject(project)
        return {
          project: {
            id: project.id,
            name: project.name,
            area: area?.name ?? null,
            color: project.color,
            notes: project.notes,
            deadline: project.deadline,
            layout: project.layout,
            sections: project.sections.map((s) => ({ id: s.id, name: s.name, order: s.order })),
          },
        }
      }),
  )

  server.registerTool(
    'pick_task',
    {
      title: 'Pick my next task',
      description:
        'The agent queue in exactly the Today screen’s order, filtered to your tag. scope="all" adds Anytime and Inbox. Claimed tasks are skipped unless include_claimed.',
      inputSchema: {
        tag: z.string().optional().describe(`Tag to opt tasks in (default ${tag})`),
        scope: z.enum(['today', 'all']).default('today'),
        include_claimed: z.boolean().optional(),
      },
      annotations: { readOnlyHint: true },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const chosenTag = a.tag ?? tag
        const result = pick(snap.tasks, snap.areas, snap.projects, {
          tag: chosenTag,
          today: ctx.today(),
          scope: a.scope as Scope,
          includeClaimed: a.include_claimed,
        })
        if (!result) {
          return {
            found: false,
            message: `No open task is tagged #${normalizeTag(chosenTag)} and visible in ${a.scope === 'today' ? 'Today' : 'Today/Anytime/Inbox'}.`,
          }
        }
        if (!result.task) return { found: false, message: result.note }
        return {
          found: true,
          today: ctx.today(),
          why: result.section,
          task: row(result.task, snap),
          candidates: result.candidates,
          ...(result.note ? { note: result.note } : {}),
        }
      }),
  )

  server.registerTool(
    'claim_task',
    {
      title: 'Claim a task',
      description:
        'Appends "Claimed by <agent>" to Activity so the claim is visible. Changes no task state; claiming twice is a no-op.',
      inputSchema: { id: idArg, comment: z.string().optional() },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const task = resolveTask(snap.tasks, a.id)
        if (task.status !== 'open') throw new Error(`"${task.title}" is ${task.status}, not open.`)
        const claim = activeClaim(task)
        const next = ops.claim(task, agent, a.comment)
        if (!next) return { alreadyClaimed: true, task: row(task, snap) }
        await store.apply(task, next)
        return {
          claimed: true,
          warning: claim ? `Visible claim by "${claim.agent}"; claims are not exclusive.` : undefined,
          task: row(next, snap),
        }
      }),
  )

  server.registerTool(
    'release_task',
    {
      title: 'Release a task',
      description: 'Appends "Released" (plus an optional comment) to Activity.',
      inputSchema: { id: idArg, comment: z.string().optional() },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const task = resolveTask(snap.tasks, a.id)
        let next = ops.log(task, 'Released')
        if (a.comment?.trim()) next = ops.log(next, `Comment: ${a.comment.trim()}`)
        await store.apply(task, next)
        return { released: true, task: row(next, snap) }
      }),
  )

  server.registerTool(
    'add_comment',
    {
      title: 'Comment on a task',
      description: 'Appends a comment to Activity. Never changes task state. The user reads it on the phone.',
      inputSchema: { id: idArg, text: z.string().min(1).max(2000) },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const task = resolveTask(snap.tasks, a.id)
        const next = ops.log(task, `Comment: ${a.text.trim()}`)
        await store.apply(task, next)
        return { task: row(next, snap) }
      }),
  )

  const completeOrSkip = (skip: boolean) => async (a: { id: string; comment?: string }) => {
    const snap = await store.snapshot()
    const task = resolveTask(snap.tasks, a.id)
    if (task.status === 'done' || task.status === 'skipped') {
      throw new Error(`"${task.title}" is already ${task.status}.`)
    }
    if (task.status === 'trashed') throw new Error(`"${task.title}" is in the trash. Restore it first.`)
    // The comment explains the completion, so it goes in Activity before "Completed"/"Skipped".
    const commented = a.comment?.trim() ? ops.log(task, `Comment: ${a.comment.trim()}`) : task
    const writes = ops.complete(commented, skip)
    await store.applyAll([
      { before: task, after: writes[0] },
      ...writes.slice(1).map((after) => ({ before: undefined, after })),
    ])
    return {
      [skip ? 'skipped' : 'completed']: row(writes[0], snap),
      next: writes[1] ? row(writes[1], snap) : null,
    }
  }

  server.registerTool(
    'complete_task',
    {
      title: 'Complete a task',
      description:
        'Marks it done and logs "Completed". A recurring task also creates its next occurrence, exactly like the phone.',
      inputSchema: { id: idArg, comment: z.string().optional() },
    },
    (a) => tool(() => completeOrSkip(false)(a)),
  )

  server.registerTool(
    'skip_task',
    {
      title: 'Skip a task',
      description: 'Marks it skipped and logs "Skipped". A recurring task also advances the series.',
      inputSchema: { id: idArg, comment: z.string().optional() },
    },
    (a) => tool(() => completeOrSkip(true)(a)),
  )

  server.registerTool(
    'reopen_task',
    {
      title: 'Reopen a task',
      description: 'Back to open, clears completedAt and logs "Reopened".',
      inputSchema: { id: idArg },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const task = resolveTask(snap.tasks, a.id)
        if (task.status === 'open') return { alreadyOpen: true, task: row(task, snap) }
        if (task.status === 'trashed') throw new Error('Restore it from the trash instead.')
        const next = ops.uncomplete(task)
        await store.apply(task, next)
        return { task: row(next, snap) }
      }),
  )

  server.registerTool(
    'create_task',
    {
      title: 'Create a task',
      description:
        "The New task screen's fields. Appends to the end of its list like the phone. A task with no dates, project, area or parent lands in Inbox.",
      inputSchema: {
        title: z.string(),
        notes: z.string().optional(),
        due: dateArg.optional(),
        due_time: timeArg.optional(),
        start: dateArg.optional(),
        deadline: dateArg.optional(),
        evening: z.boolean().optional(),
        someday: z.boolean().optional(),
        priority: priorityArg.optional(),
        project: z.string().optional().describe('Project id or exact name'),
        area: z.string().optional().describe('Area id or exact name'),
        section: z.string().optional().describe('Section id or name inside the project'),
        parent: z.string().optional().describe('Parent task id (subtasks are one level deep)'),
        tags: z.array(z.string()).optional(),
        checklist: checklistArg.optional(),
        recurrence: recurrenceArg.optional(),
        reminders: z.array(reminderArg).optional(),
      },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const task = makeTask({ ...a, dueTime: a.due_time }, snap, ctx)
        const created = ops.create(task)
        await store.apply(undefined, created)
        return { task: row(created, snap) }
      }),
  )

  server.registerTool(
    'update_task',
    {
      title: 'Update a task',
      description:
        'Edit the New task screen fields, plus do-today/tomorrow, clear dates, move to a project/area, add/remove tags and Someday.',
      inputSchema: {
        id: idArg,
        title: z.string().optional(),
        notes: z.string().optional(),
        due: nullableDate.optional(),
        due_time: nullableTime.optional(),
        start: nullableDate.optional(),
        deadline: nullableDate.optional(),
        priority: priorityArg.optional(),
        evening: z.boolean().optional(),
        someday: z.boolean().optional(),
        project: z.union([z.string(), z.null()]).optional(),
        area: z.union([z.string(), z.null()]).optional(),
        section: z.union([z.string(), z.null()]).optional(),
        parent: z.union([z.string(), z.null()]).optional(),
        tags: z.array(z.string()).optional().describe('Replace the tag list'),
        add_tags: z.array(z.string()).optional(),
        remove_tags: z.array(z.string()).optional(),
        move_to_today: z.boolean().optional(),
        move_to_tomorrow: z.boolean().optional(),
        clear_dates: z.boolean().optional(),
      },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const before = resolveTask(snap.tasks, a.id)
        let next: Task = { ...before }
        let what = 'Edited'

        if (a.title != null) next.title = checkTitle(a.title)
        if (a.notes != null) next.notes = checkNotes(a.notes)
        if (a.priority != null) next.priority = a.priority
        if (a.start !== undefined) next.start = a.start
        if (a.deadline !== undefined) next.deadline = a.deadline
        if (a.due !== undefined) {
          next.due = a.due
          if (a.due == null) {
            next.dueTime = null
            next.evening = false
          } else {
            // Picking a date takes the task out of Someday, as the date sheet does.
            next.someday = false
          }
          what = 'Date changed'
        }
        if (a.due_time !== undefined) {
          next.dueTime = next.due == null ? null : a.due_time
          what = 'Date changed'
        }
        if (a.evening != null) next.evening = next.due == null ? false : a.evening
        if (a.someday != null) {
          next.someday = a.someday
          if (a.someday) {
            next.due = null
            next.dueTime = null
            next.evening = false
          }
          what = a.someday ? 'Moved to Someday' : 'Edited'
        }

        if (a.project !== undefined || a.area !== undefined) {
          if (a.project) {
            const project = resolveProject(snap.projects, a.project)
            next.projectId = project.id
            next.areaId = project.areaId
          } else if (a.project === null) {
            next.projectId = null
          }
          if (a.area) {
            const area = resolveArea(snap.areas, a.area)
            next.areaId = area.id
            next.projectId = null
          } else if (a.area === null) {
            next.areaId = null
          }
          if (a.project !== undefined) next.sectionId = null
          what = 'Moved'
        }
        if (a.section !== undefined) {
          if (a.section == null) next.sectionId = null
          else {
            const project = next.projectId ? snap.projects.find((p) => p.id === next.projectId) : undefined
            if (!project) throw new Error('A section needs a project.')
            const section = project.sections.find((s) => s.id === a.section || s.name.toLowerCase() === a.section!.toLowerCase())
            if (!section) throw new Error(`Project "${project.name}" has no section "${a.section}".`)
            next.sectionId = section.id
          }
          what = 'Moved'
        }

        if (a.parent !== undefined) {
          if (a.parent == null) next.parentId = null
          else {
            const parent = resolveTask(snap.tasks, a.parent)
            if (parent.id === before.id) throw new Error('A task cannot be its own parent.')
            if (parent.parentId) throw new Error('Subtasks are one level deep: that task is already a subtask.')
            if (snap.tasks.some((t) => t.parentId === before.id && t.status !== 'trashed')) {
              throw new Error('This task has subtasks, so it cannot become a subtask itself.')
            }
            next.parentId = parent.id
          }
        }

        if (a.tags) next.tags = normaliseTags(a.tags)
        if (a.add_tags) next.tags = normaliseTags([...next.tags, ...a.add_tags])
        if (a.remove_tags) {
          const drop = new Set(a.remove_tags.map((t) => normalizeTag(t)))
          next.tags = next.tags.filter((t) => !drop.has(normalizeTag(t)))
        }

        if (a.move_to_today) {
          next.due = ctx.today()
          next.someday = false
          what = 'Moved to today'
        }
        if (a.move_to_tomorrow) {
          next.due = addDays(ctx.today(), 1)
          next.someday = false
          next.evening = false
          what = 'Moved to tomorrow'
        }
        if (a.clear_dates) {
          next.due = null
          next.dueTime = null
          next.start = null
          next.deadline = null
          next.evening = false
          what = 'Date changed'
        }

        const changed = JSON.stringify({ ...before, updatedAt: '' }) !== JSON.stringify({ ...next, updatedAt: '' })
        if (!changed) return { unchanged: true, task: row(before, snap) }
        const logged = ops.edit(before, next, what)
        await store.apply(before, logged)
        return { task: row(logged, snap) }
      }),
  )

  server.registerTool(
    'recurrence_task',
    {
      title: 'Set a repeat',
      description: 'Set a repeat using the app’s rule shape, or pass recurrence:null to stop repeating. Setting one on an undated task gives it due = today.',
      inputSchema: {
        id: idArg,
        recurrence: z.union([recurrenceArg, z.null()]),
      },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const before = resolveTask(snap.tasks, a.id)
        const rule = a.recurrence == null ? null : recurrenceFromInput(a.recurrence, ctx.today())
        const due = rule ? before.due ?? ctx.today() : before.due
        const next = ops.edit(
          before,
          { ...before, recurrence: rule, due },
          rule ? 'Repeats ' + lowerFirst(describeRecurrence(rule)) : 'Stopped repeating',
        )
        await store.apply(before, next)
        return { task: row(next, snap) }
      }),
  )

  server.registerTool(
    'reminder_task',
    {
      title: 'Set reminders',
      description:
        'Replace the reminders: relative minutes before due (+ time, else the default time) or an absolute date+time. An empty list clears them.',
      inputSchema: {
        id: idArg,
        reminders: z.array(reminderArg),
      },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const before = resolveTask(snap.tasks, a.id)
        const reminders: Reminder[] = a.reminders.map((r) =>
          'before' in r ? { before: r.before } : { date: r.date, time: r.time },
        )
        const next = ops.edit(before, { ...before, reminders, snoozedUntil: null }, 'Reminders changed')
        await store.apply(before, next)
        return { task: row(next, snap) }
      }),
  )

  server.registerTool(
    'checklist_task',
    {
      title: 'Edit the checklist',
      description: 'Add, rename, toggle, remove or replace checklist items. The app caps the list at 200.',
      inputSchema: {
        id: idArg,
        action: z.enum(['add', 'rename', 'toggle', 'remove', 'replace']),
        item_id: z.string().optional(),
        text: z.string().optional(),
        done: z.boolean().optional(),
        items: checklistArg.optional(),
      },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const before = resolveTask(snap.tasks, a.id)
        let checklist: ChecklistItem[] = before.checklist.map((i) => ({ ...i }))
        if (a.action === 'replace') {
          checklist = (a.items ?? []).map((item) =>
            typeof item === 'string'
              ? { id: newId(), text: item, done: false }
              : { id: newId(), text: item.text, done: item.done ?? false },
          )
        } else {
          const item = a.item_id ? checklist.find((i) => i.id === a.item_id) : undefined
          if (a.action !== 'add' && !item) throw new Error(`No checklist item "${a.item_id ?? ''}".`)
          if (a.action === 'add') {
            if (!a.text?.trim()) throw new Error('Adding an item needs text.')
            checklist.push({ id: newId(), text: a.text.trim(), done: false })
          } else if (a.action === 'rename') {
            if (!a.text?.trim()) throw new Error('Renaming needs text.')
            checklist = checklist.map((i) => (i.id === item!.id ? { ...i, text: a.text!.trim() } : i))
          } else if (a.action === 'toggle') {
            checklist = checklist.map((i) => (i.id === item!.id ? { ...i, done: a.done ?? !i.done } : i))
          } else if (a.action === 'remove') {
            checklist = checklist.filter((i) => i.id !== item!.id)
          }
        }
        if (checklist.length > 200) throw new Error('A checklist can have at most 200 items.')
        const next = ops.edit(before, { ...before, checklist }, 'Checklist updated')
        await store.apply(before, next)
        return { checklist: next.checklist, task: row(next, snap) }
      }),
  )

  server.registerTool(
    'trash_task',
    {
      title: 'Move to trash',
      description: 'Reversible for 30 days. Requires confirm:true. The agent can never hard-delete.',
      inputSchema: { id: idArg, confirm: z.boolean().optional() },
    },
    (a) =>
      tool(async () => {
        if (a.confirm !== true) throw new Error('Pass confirm:true to move a task to the trash.')
        const snap = await store.snapshot()
        const before = resolveTask(snap.tasks, a.id)
        if (before.status === 'trashed') return { alreadyTrashed: true, task: row(before, snap) }
        const next = ops.trash(before)
        await store.apply(before, next)
        return { trashed: true, restoresTo: next.trashedFrom, task: row(next, snap) }
      }),
  )

  server.registerTool(
    'restore_task',
    {
      title: 'Restore from trash',
      description: 'Restores the status the task had before it was trashed.',
      inputSchema: { id: idArg },
    },
    (a) =>
      tool(async () => {
        const snap = await store.snapshot()
        const before = resolveTask(snap.tasks, a.id)
        if (before.status !== 'trashed') throw new Error(`"${before.title}" is not in the trash.`)
        const next = ops.restore(before)
        await store.apply(before, next)
        return { task: row(next, snap) }
      }),
  )

  server.registerTool(
    'set_north_star',
    {
      title: 'Set the north star',
      description:
        'Make a task today’s north star (one per day, as the app does: it replaces the current one), or pass clear:true without an id to clear today’s.',
      inputSchema: { id: idArg.optional(), clear: z.boolean().optional() },
    },
    (a) =>
      tool(async () => {
        if (a.id && a.clear) throw new Error('Pass an id to set the north star, or clear:true to clear it, not both.')
        if (!a.id && !a.clear) throw new Error('Pass an id to set the north star, or clear:true to clear it.')
        const snap = await store.snapshot()
        const today = ctx.today()
        // ops.setNorthStar toggles, like the star button. Resolve the intent first so "set" never clears.
        const current = snap.tasks.find((t) => t.northStarOn === today)
        if (a.clear && !current) return { cleared: true, task: null }
        const target = a.clear ? current! : resolveTask(snap.tasks, a.id!)
        if (!a.clear) {
          if (target.status !== 'open') throw new Error(`"${target.title}" is ${target.status}, not open.`)
          if (target.northStarOn === today) return { alreadyNorthStar: true, task: row(target, snap) }
        }
        const writes = ops.setNorthStar(target, snap.tasks, today)
        const originals = new Map(snap.tasks.map((t) => [t.id, t]))
        await store.applyAll(writes.map((after) => ({ before: originals.get(after.id), after })))
        const updated = writes[writes.length - 1]
        return { task: row(updated, snap), cleared: updated.northStarOn == null }
      }),
  )

  return server
}

function lowerFirst(text: string): string {
  return text ? text[0].toLowerCase() + text.slice(1) : text
}

/* ------------------------------------------------------------------ runtime */

function context(settings: Settings): Ctx {
  const ops = new TaskOps(settings.agent, settings.timeZone)
  return {
    store: new Store(new FirestoreClient(settings.config)),
    ops,
    settings,
    today: () => todayInZone(settings.timeZone),
  }
}

/** stdio: what a harness launches as a child process. */
export async function runServer(): Promise<void> {
  const settings = await loadSettings()
  await buildServer(context(settings)).connect(new StdioServerTransport())
}

function readBody(req: IncomingMessage): Promise<unknown> {
  return new Promise((resolve, reject) => {
    const chunks: Buffer[] = []
    req.on('data', (c: Buffer) => chunks.push(c))
    req.on('end', () => {
      const text = Buffer.concat(chunks).toString('utf8')
      try {
        resolve(text ? JSON.parse(text) : undefined)
      } catch (error) {
        reject(error)
      }
    })
    req.on('error', reject)
  })
}

function tokenMatches(header: string | undefined, token: string): boolean {
  const given = Buffer.from(header?.replace(/^Bearer\s+/i, '') ?? '')
  const want = Buffer.from(token)
  return given.length === want.length && timingSafeEqual(given, want)
}

/**
 * Streamable HTTP on 127.0.0.1:7341/mcp, stateless: a fresh server and transport per request,
 * with the Firestore client (and its cached ID token) shared. This is the Docker mode.
 */
export async function runHttpServer(): Promise<void> {
  const settings = await loadSettings()
  const ctx = context(settings)
  const port = Number(process.env.PORT ?? 7341)
  const host = process.env.HOST ?? '127.0.0.1'
  const token = process.env.NORTHSTAR_MCP_TOKEN || null

  const http = createServer(async (req, res) => {
    const path = new URL(req.url ?? '/', 'http://x').pathname
    if (path === '/health') {
      res.writeHead(200, { 'content-type': 'application/json' }).end(JSON.stringify({ ok: true, agent: settings.agent }))
      return
    }
    if (path !== '/mcp') {
      res.writeHead(404).end()
      return
    }
    if (token && !tokenMatches(req.headers.authorization, token)) {
      res.writeHead(401, { 'content-type': 'application/json' }).end(JSON.stringify({ error: 'unauthorized' }))
      return
    }
    if (req.method !== 'POST') {
      res.writeHead(405, { allow: 'POST' }).end()
      return
    }
    try {
      const body = await readBody(req)
      const server = buildServer(ctx)
      const transport = new StreamableHTTPServerTransport({ sessionIdGenerator: undefined, enableJsonResponse: true })
      res.on('close', () => {
        void transport.close()
        void server.close()
      })
      await server.connect(transport)
      await transport.handleRequest(req, res, body)
    } catch (error) {
      console.error((error as Error).message)
      if (!res.headersSent) {
        res.writeHead(400, { 'content-type': 'application/json' }).end(
          JSON.stringify({ jsonrpc: '2.0', error: { code: -32700, message: (error as Error).message }, id: null }),
        )
      }
    }
  })
  await new Promise<void>((resolve) => http.listen(port, host, resolve))
  console.error(
    `northstar-mcp listening on http://${host}:${port}/mcp as "${settings.agent}"${token ? ' (token required)' : ''}`,
  )
  const stop = () => http.close(() => process.exit(0))
  process.on('SIGTERM', stop)
  process.on('SIGINT', stop)
}

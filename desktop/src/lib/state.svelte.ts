import { SvelteMap, SvelteSet } from 'svelte/reactivity'
import { invoke } from '@tauri-apps/api/core'
import { addDays, dateInZone, systemZone, todayInZone } from './domain/dates.js'
import { AuthError, FirestoreClient, type Fields, type Write } from './domain/firestore.js'
import { run as runFilter, subtaskParents } from './domain/filter.js'
import {
  defaultTask,
  encodeArea,
  encodeFilter,
  encodeProject,
  newId,
  type Area,
  type Attachment,
  type Project,
  type SavedFilter,
  type Section,
  type Task,
} from './domain/model.js'
import { TaskOps } from './domain/ops.js'
import type { Parsed } from './domain/parser.js'
import { buildWrite, loadSnapshot, loadStructure } from './domain/store.js'
import { decodeTask } from './domain/model.js'
import {
  allProjectProgress,
  anytimeView,
  inboxView,
  logbookView,
  projectView,
  somedayView,
  todayView,
  trashView,
  upcomingView,
} from './domain/views.js'
import { cleanTitle, decodeEntities, genericTitle, notesWithLink, parseTitles, titleLink } from './domain/links.js'
import { alarms } from './domain/reminders.js'
import { dayLabel, monthLabel, weekLabel } from './format.js'
import { clearSession, type Session } from './session.js'

export type View =
  | { kind: 'today' }
  | { kind: 'inbox' }
  | { kind: 'upcoming' }
  | { kind: 'anytime' }
  | { kind: 'someday' }
  | { kind: 'logbook' }
  | { kind: 'trash' }
  | { kind: 'project'; id: string }
  | { kind: 'area'; id: string }
  | { kind: 'tag'; tag: string }
  | { kind: 'filter'; id: string }
  | { kind: 'search'; q: string }
  | { kind: 'review'; inbox: boolean }
  | { kind: 'weekly' }
  | { kind: 'plan'; date: string }
  | { kind: 'insights' }
  | { kind: 'settings' }
  | { kind: 'filterEdit'; id: string | null; query: string }

export type ListKind = View['kind']

export interface Group {
  key: string
  label: string
  sub?: string
  tone?: 'danger' | 'gold'
  tasks: Task[]
  /** Day groups in Upcoming read as a calendar, so empty ones still show. */
  showEmpty?: boolean
  /** Upcoming day the group stands for (Plan this day). */
  date?: string
  /** Project section the group stands for. */
  section?: Section | null
  /** Rows in this group can be dragged to reorder ('today' uses Today's own order). */
  reorder?: 'today' | 'order'
}

export type When = 'today' | 'evening' | 'tomorrow' | 'someday' | 'clear' | { date: string }

/** One task document change. after = null deletes the document. */
export interface Edit {
  before?: Task
  after: Task | null
}

export interface Settings {
  theme: 'system' | 'night' | 'daylight'
  density: 'comfortable' | 'compact'
  sparkle: boolean
  autoRollover: boolean
  /** Morning planning notification, "HH:mm" or null for off. */
  planningTime: string | null
  eveningStarts: string
  defaultReminderTime: string
  weekStart: 1 | 7 | 6
  /** Monday = 1 … Sunday = 7. */
  restDays: number[]
  sidebar: boolean
  reduceMotion: boolean
}

const DEFAULT_SETTINGS: Settings = {
  theme: 'system',
  density: 'comfortable',
  sparkle: true,
  autoRollover: false,
  planningTime: '08:00',
  eveningStarts: '18:00',
  defaultReminderTime: '09:00',
  weekStart: 1,
  restDays: [],
  sidebar: true,
  reduceMotion: false,
}

const DEVICE = 'Mac'
/** Quick check for changes while the window is in front: a quiet check costs 1 Firestore read. */
const POLL_FOCUSED_MS = 15_000
/** Visible but behind other windows. Hidden or minimised: no polling at all. */
const POLL_BACKGROUND_MS = 60_000
/** Areas, projects and filters (no updatedAt to query on): re-listed at most this often. */
const STRUCTURE_MS = 60_000
const STRUCTURE_POLL_MS = 10 * 60_000
/** Full re-list, which also catches tasks hard-deleted on another device. */
const FULL_MS = 60 * 60_000
const FULL_ON_RETURN_MS = 20 * 60_000
/** Overlap so a write from a device whose clock runs a little behind isn't missed. */
const CLOCK_SLACK_MS = 60_000
const HOLD_MS = 1200
const UNDO_MS = 7000
const FILE_CHUNK = 900_000
const FILE_MAX = 10 * 1024 * 1024

const norm = (s: string) => s.toLowerCase().replace(/[\s_-]+/g, '')
const inTauri = () => typeof window !== 'undefined' && '__TAURI_INTERNALS__' in window

function readSettings(): Settings {
  try {
    const raw = localStorage.getItem('ns.settings')
    const s = raw ? { ...DEFAULT_SETTINGS, ...JSON.parse(raw) } : { ...DEFAULT_SETTINGS }
    const old = localStorage.getItem('ns.theme')
    if (!raw && (old === 'night' || old === 'daylight' || old === 'system')) s.theme = old
    return s
  } catch {
    return { ...DEFAULT_SETTINGS }
  }
}

function toBase64(bytes: Uint8Array): string {
  let s = ''
  for (let i = 0; i < bytes.length; i += 0x8000) s += String.fromCharCode(...bytes.subarray(i, i + 0x8000))
  return btoa(s)
}

class AppState {
  session = $state<Session | null>(null)
  authError = $state<string | null>(null)

  tasks = $state<Task[]>([])
  areas = $state<Area[]>([])
  projects = $state<Project[]>([])
  filters = $state<SavedFilter[]>([])
  loaded = $state(false)
  syncing = $state(false)
  offline = $state(false)
  error = $state<string | null>(null)

  view = $state<View>({ kind: 'today' })
  history = $state<View[]>([])
  selectedId = $state<string | null>(null)
  /** Multi-select (⌘-click / ⇧-click). */
  selection = new SvelteSet<string>()
  captureOpen = $state(false)
  captureSeed = $state<{ projectId?: string; sectionId?: string; areaId?: string; parentId?: string; due?: string; tags?: string[]; someday?: boolean } | null>(null)
  paletteOpen = $state(false)
  /** A modal dialog (editors, pickers) is open: list shortcuts pause. */
  dialog = $state<null | { kind: string; [k: string]: unknown }>(null)
  settings = $state<Settings>(readSettings())
  toast = $state<string | null>(null)

  undo = $state<{ label: string; run: () => Promise<void> } | null>(null)
  /** Tasks just completed: shown (struck through) where they were for a moment before they leave. */
  holding = new SvelteMap<string, Task>()
  flashing = new SvelteSet<string>()
  uploading = new SvelteSet<string>()

  zone = systemZone()
  today = $state(todayInZone(systemZone()))
  ops = new TaskOps(DEVICE, systemZone())

  private db: FirestoreClient | null = null
  private inflight = 0
  private pollTimer: ReturnType<typeof setInterval> | null = null
  /** Tasks changed after this instant haven't been seen yet. */
  private cursor: string | null = null
  private lastFull = 0
  private lastStructure = 0
  private lastPoll = 0
  private undoTimer: ReturnType<typeof setTimeout> | null = null
  private toastTimer: ReturnType<typeof setTimeout> | null = null
  private lastRollover: string | null = null
  private triedLinks = new Set<string>()

  // ------------------------------------------------------------------ derived

  viewTasks = $derived(this.tasks.map((t) => this.holding.get(t.id) ?? t))
  byId = $derived(new Map(this.tasks.map((t) => [t.id, t])))
  projectById = $derived(new Map(this.projects.map((p) => [p.id, p])))
  areaById = $derived(new Map(this.areas.map((a) => [a.id, a])))
  progress = $derived(allProjectProgress(this.tasks))
  todayData = $derived(todayView(this.viewTasks, this.today))
  inbox = $derived(inboxView(this.viewTasks))
  selected = $derived(this.selectedId ? this.byId.get(this.selectedId) ?? null : null)

  todayStats = $derived.by(() => {
    const d = this.todayData
    const open = [d.northStar, ...d.fromEarlier, ...d.today, ...d.evening].filter(Boolean).length
    const done = this.tasks.filter(
      (t) => t.status === 'done' && t.completedAt && dateInZone(t.completedAt, this.zone) === this.today && !this.holding.has(t.id),
    ).length
    return { done, total: open + done }
  })

  tags = $derived.by(() => {
    const counts = new Map<string, number>()
    for (const t of this.tasks) {
      if (t.status !== 'open') continue
      for (const tag of t.tags) counts.set(tag, (counts.get(tag) ?? 0) + 1)
    }
    return [...counts.entries()].sort((a, b) => a[0].localeCompare(b[0]))
  })

  counts = $derived.by(() => {
    const d = this.todayData
    return {
      inbox: this.inbox.length,
      today: [d.northStar, ...d.fromEarlier, ...d.today, ...d.evening].filter(Boolean).length,
      overdue: d.fromEarlier.length,
      someday: somedayView(this.tasks).length,
      trash: trashView(this.tasks).length,
    }
  })

  groups = $derived.by((): Group[] => this.groupsFor(this.view))

  /** Every task row on screen, in order, for ↑/↓ and ⇧-click. */
  visible = $derived.by(() => {
    const out: Task[] = []
    if (this.view.kind === 'today' && this.todayData.northStar) out.push(this.todayData.northStar)
    for (const g of this.groups) out.push(...g.tasks)
    return out
  })

  title = $derived.by(() => {
    const v = this.view
    switch (v.kind) {
      case 'today': return 'Today'
      case 'inbox': return 'Inbox'
      case 'upcoming': return 'Upcoming'
      case 'anytime': return 'Anytime'
      case 'someday': return 'Someday'
      case 'logbook': return 'Logbook'
      case 'trash': return 'Trash'
      case 'project': return this.projectById.get(v.id)?.name ?? 'Project'
      case 'area': return this.areaById.get(v.id)?.name ?? 'Area'
      case 'tag': return `@${v.tag}`
      case 'filter': return this.filters.find((f) => f.id === v.id)?.name ?? 'Filter'
      case 'search': return 'Search'
      case 'review': return v.inbox ? 'Process Inbox' : 'From earlier'
      case 'weekly': return 'Weekly review'
      case 'plan': return 'Plan a day'
      case 'insights': return 'Insights'
      case 'settings': return 'Settings'
      case 'filterEdit': return v.id ? 'Edit filter' : 'New filter'
    }
  })

  filterContext() {
    return { today: this.today, projects: this.projects, areas: this.areas, subtaskParents: subtaskParents(this.tasks) }
  }

  runQuery(query: string): Task[] {
    return runFilter(query, this.viewTasks, this.filterContext())
  }

  private groupsFor(v: View): Group[] {
    const tasks = this.viewTasks
    switch (v.kind) {
      case 'today': {
        const d = this.todayData
        return [
          { key: 'earlier', label: 'From earlier', tone: 'danger', tasks: d.fromEarlier },
          { key: 'today', label: 'Today', tasks: d.today, reorder: 'today' },
          { key: 'evening', label: 'This evening', tasks: d.evening, reorder: 'today' },
          { key: 'coming', label: 'Coming up', tone: 'gold', tasks: d.comingUp },
        ] satisfies Group[]
      }
      case 'inbox':
        return [{ key: 'inbox', label: '', tasks: this.inbox }]
      case 'upcoming': {
        const raw: Group[] = upcomingView(tasks, this.today).map((g) => {
          if (g.kind === 'day') {
            const { label, sub } = dayLabel(g.date, this.today)
            return { key: `d:${g.date}`, label, sub, tasks: g.tasks, showEmpty: true, date: g.date }
          }
          if (g.kind === 'week') return { key: `w:${g.date}`, label: weekLabel(g.date), tasks: g.tasks, date: g.date }
          return { key: `m:${g.month}`, label: monthLabel(g.month), tasks: g.tasks }
        })
        // Runs of free days fold into one quiet line ("Wed 2 – Thu 3 · free").
        const out: Group[] = []
        for (const g of raw) {
          const prev = out[out.length - 1]
          if (g.showEmpty && !g.tasks.length && prev?.showEmpty && !prev.tasks.length) {
            prev.label = `${prev.label.split(' – ')[0]} – ${g.label}`
            prev.sub = 'free'
          } else out.push(g.showEmpty && !g.tasks.length ? { ...g, sub: g.sub ? `${g.sub} · free` : 'free' } : g)
        }
        return out
      }
      case 'anytime':
        return anytimeView(tasks, this.areas, this.projects, this.today).map((g, i) => ({
          key: `${g.area?.id ?? ''}|${g.project?.id ?? ''}|${i}`,
          label: g.project?.name ?? g.area?.name ?? 'No project',
          sub: g.project && g.area ? g.area.name : undefined,
          tasks: g.tasks,
        }))
      case 'someday':
        return [{ key: 'someday', label: '', tasks: somedayView(tasks) }]
      case 'logbook':
        return logbookView(tasks, this.zone).slice(0, 90).map((d) => {
          const { label, sub } = dayLabel(d.date, this.today)
          return { key: d.date, label, sub, tasks: d.tasks }
        })
      case 'trash':
        return [{ key: 'trash', label: '', tasks: trashView(tasks) }]
      case 'project': {
        const p = this.projectById.get(v.id)
        if (!p) return []
        return projectView(tasks, p).map((g) => ({
          key: g.section?.id ?? 'none',
          label: g.section?.name ?? '',
          tasks: g.tasks,
          section: g.section,
          showEmpty: !!g.section,
          reorder: 'order',
        }))
      }
      case 'area': {
        const loose = tasks.filter((t) => t.areaId === v.id && !t.projectId && t.status === 'open' && t.parentId == null && !t.someday)
        return [{ key: 'loose', label: 'Loose tasks', tasks: loose.sort((a, b) => a.order - b.order), reorder: 'order' }]
      }
      case 'tag':
        return [{
          key: 'tag', label: '',
          tasks: tasks
            .filter((t) => t.status === 'open' && t.tags.some((x) => norm(x) === norm(v.tag)))
            .sort((a, b) => (a.due ?? '9999').localeCompare(b.due ?? '9999') || a.priority - b.priority),
        }]
      case 'filter': {
        const f = this.filters.find((x) => x.id === v.id)
        if (!f) return []
        try {
          return [{ key: 'filter', label: '', tasks: this.runQuery(f.query) }]
        } catch {
          return []
        }
      }
      case 'search': {
        if (!v.q.trim()) return []
        try {
          return [{ key: 'search', label: '', tasks: this.runQuery(v.q).slice(0, 300) }]
        } catch {
          return []
        }
      }
      default:
        return []
    }
  }

  // ------------------------------------------------------------------ settings

  setSettings(patch: Partial<Settings>) {
    this.settings = { ...this.settings, ...patch }
    try {
      localStorage.setItem('ns.settings', JSON.stringify(this.settings))
    } catch {}
  }

  flash(message: string) {
    this.toast = message
    if (this.toastTimer) clearTimeout(this.toastTimer)
    this.toastTimer = setTimeout(() => (this.toast = null), 4000)
  }

  // ------------------------------------------------------------------ session + sync

  async start(session: Session) {
    this.session = session
    this.authError = null
    this.db = new FirestoreClient(session)
    this.cursor = null
    await this.sync(true)
    if (this.pollTimer) clearInterval(this.pollTimer)
    this.pollTimer = setInterval(() => {
      this.today = todayInZone(this.zone)
      if (document.visibilityState !== 'visible') return
      const every = document.hasFocus() ? POLL_FOCUSED_MS : POLL_BACKGROUND_MS
      if (Date.now() - this.lastPoll >= every - 1000) void this.sync()
    }, POLL_FOCUSED_MS)
    reminders.start()
  }

  async signOut() {
    if (this.pollTimer) clearInterval(this.pollTimer)
    reminders.stop()
    await clearSession()
    this.session = null
    this.db = null
    this.tasks = []
    this.areas = []
    this.projects = []
    this.filters = []
    this.loaded = false
    this.cursor = null
    this.lastFull = 0
    this.lastStructure = 0
    this.selectedId = null
    this.selection.clear()
    this.view = { kind: 'today' }
  }

  client(): FirestoreClient {
    return this.db!
  }

  /**
   * Brings local state up to date. Usually a delta: only tasks whose updatedAt moved since the
   * last check (1 read when nothing changed). A full re-list runs on launch, on ⌘R / Sync now,
   * hourly, and when returning after a while, so hard deletes elsewhere still show up.
   */
  async sync(full = false, opts: { returning?: boolean } = {}) {
    if (!this.db || this.syncing || this.inflight > 0) return
    this.syncing = true
    const now = Date.now()
    this.lastPoll = now
    const since = now - this.lastFull
    const doFull = full || !this.loaded || !this.cursor || since >= FULL_MS || (opts.returning && since >= FULL_ON_RETURN_MS)
    const nextCursor = new Date(now - CLOCK_SLACK_MS).toISOString()
    try {
      if (doFull) {
        const snap = await loadSnapshot(this.client())
        if (this.inflight > 0) return
        this.tasks = snap.tasks
        this.applyStructure(snap)
        this.lastFull = now
        this.lastStructure = now
      } else {
        const wantStructure = now - this.lastStructure >= (opts.returning ? STRUCTURE_MS : STRUCTURE_POLL_MS)
        const [docs, structure] = await Promise.all([
          this.client().tasksChangedSince(this.cursor!),
          wantStructure ? loadStructure(this.client()) : null,
        ])
        if (this.inflight > 0) return
        if (structure) {
          this.applyStructure(structure)
          this.lastStructure = now
        }
        if (docs.length) {
          const changed = docs.map((d) => decodeTask(d.id, d.fields))
          const map = new Map(this.tasks.map((t) => [t.id, t]))
          let differs = false
          for (const t of changed) {
            const cur = map.get(t.id)
            if (!cur || JSON.stringify(cur) !== JSON.stringify(t)) {
              map.set(t.id, t)
              differs = true
            }
          }
          if (differs) this.tasks = [...map.values()]
          // A task pointing at a project or area we haven't seen: it was just made elsewhere.
          const unknown = changed.some(
            (t) => (t.projectId && !this.projectById.has(t.projectId)) || (t.areaId && !this.areaById.has(t.areaId)),
          )
          if (unknown && !structure) {
            this.applyStructure(await loadStructure(this.client()))
            this.lastStructure = now
          }
        }
      }
      this.cursor = nextCursor
      this.loaded = true
      this.offline = false
      this.error = null
      this.today = todayInZone(this.zone)
      this.afterSync()
    } catch (e) {
      this.handleError(e, full)
    } finally {
      this.syncing = false
    }
  }

  private applyStructure(s: { areas: Area[]; projects: Project[]; filters: SavedFilter[] }) {
    this.areas = s.areas.sort((a, b) => a.order - b.order)
    this.projects = s.projects.sort((a, b) => a.order - b.order)
    this.filters = s.filters.sort((a, b) => a.order - b.order)
  }

  private afterSync() {
    // Auto rollover (Settings): once a day, overdue tasks move to today.
    if (this.settings.autoRollover && this.lastRollover !== this.today) {
      this.lastRollover = this.today
      if (this.todayData.fromEarlier.length) void this.rollover(false)
    }
    void this.fixLinkTitles()
    reminders.check()
  }

  handleError(e: unknown, fatal = false) {
    if (e instanceof AuthError) {
      this.authError = e.message.replace(/Run `northstar-mcp login` again\./, 'Please sign in again.')
      void this.signOut()
      return
    }
    const message = e instanceof Error ? e.message : String(e)
    if (/fetch|network|Load failed/i.test(message)) this.offline = true
    else this.error = message
    if (fatal && !this.loaded) this.error = message
  }

  // ------------------------------------------------------------------ writes

  private applyLocal(edits: Edit[]) {
    const map = new Map(this.tasks.map((t) => [t.id, t]))
    for (const e of edits) {
      if (e.after) map.set(e.after.id, e.after)
      else if (e.before) map.delete(e.before.id)
    }
    this.tasks = [...map.values()]
  }

  /** Writes raw documents (tasks and structure) with optimistic local state already applied by the caller. */
  async write(writes: Write[]) {
    if (!this.db || !writes.length) return
    this.inflight++
    try {
      await this.db.commit(writes)
      this.offline = false
    } catch (e) {
      this.handleError(e)
      this.inflight--
      // The optimistic edit didn't land: re-list so local state matches the server again.
      await this.sync(true)
      return
    }
    this.inflight--
  }

  async commit(edits: Edit[], undoLabel?: string) {
    edits = edits.filter((e) => e.after || e.before)
    if (!this.db || !edits.length) return
    this.applyLocal(edits)
    if (undoLabel) this.offerUndo(undoLabel, () => this.revert(edits))
    const writes: Write[] = []
    for (const e of edits) {
      if (!e.after) writes.push({ id: e.before!.id, delete: true })
      else {
        const w = buildWrite(e.before, e.after)
        if (w) writes.push(w)
      }
    }
    await this.write(writes)
  }

  /** Puts every task in [edits] back the way it was before. */
  async revert(edits: Edit[]) {
    const now = new Date().toISOString()
    const back: Edit[] = []
    for (const e of edits) {
      const id = (e.after ?? e.before)!.id
      this.holding.delete(id)
      this.flashing.delete(id)
      const current = this.byId.get(id)
      if (!e.before) {
        if (current) back.push({ before: current, after: null })
      } else if (!current) back.push({ after: e.before })
      else back.push({ before: current, after: { ...e.before, updatedAt: now } })
    }
    await this.commit(back)
  }

  offerUndo(label: string, run: () => Promise<void> | void) {
    this.undo = { label, run: async () => void (await run()) }
    if (this.undoTimer) clearTimeout(this.undoTimer)
    this.undoTimer = setTimeout(() => (this.undo = null), UNDO_MS)
  }

  async undoLast() {
    const u = this.undo
    if (!u) return
    this.undo = null
    await u.run()
  }

  private changes(results: Task[]): Edit[] {
    return results.map((after) => ({ before: this.byId.get(after.id), after }))
  }

  // ------------------------------------------------------------------ task operations

  async toggleComplete(t: Task, skip = false) {
    const cur = this.byId.get(t.id) ?? t
    if (cur.status === 'done' || cur.status === 'skipped') {
      await this.commit([{ before: cur, after: this.ops.uncomplete(cur) }], `Reopened “${cur.title}”`)
      return
    }
    if (cur.status !== 'open') return
    const changes = this.changes(this.ops.complete(cur, skip))
    this.holding.set(cur.id, cur)
    this.flashing.add(cur.id)
    setTimeout(() => {
      this.holding.delete(cur.id)
      this.flashing.delete(cur.id)
    }, HOLD_MS)
    await this.commit(changes, skip ? `Skipped “${cur.title}”` : `Completed “${cur.title}”`)
  }

  async update(t: Task, patch: Partial<Task>, what = 'Edited', undoLabel?: string) {
    const current = this.byId.get(t.id) ?? t
    await this.commit(this.changes(this.ops.editAll(current, { ...current, ...patch }, what)).map((e, i) => (i === 0 ? { ...e, before: current } : e)), undoLabel)
  }

  /** The same edit on many tasks, as one change (one Undo). */
  async bulkEdit(tasks: Task[], what: string, f: (t: Task) => Partial<Task>, undoLabel?: string) {
    const edits = tasks.map((t) => {
      const cur = this.byId.get(t.id) ?? t
      return { before: cur, after: this.ops.edit(cur, { ...cur, ...f(cur) }, what) }
    })
    await this.commit(edits, undoLabel ?? `${what} · ${tasks.length} task${tasks.length === 1 ? '' : 's'}`)
  }

  async bulkComplete(tasks: Task[], label?: string) {
    const edits = tasks.filter((t) => t.status === 'open').flatMap((t) => this.changes(this.ops.complete(this.byId.get(t.id) ?? t)))
    await this.commit(edits, label ?? `Completed ${tasks.length} task${tasks.length === 1 ? '' : 's'}`)
  }

  async bulkTrash(tasks: Task[], label?: string) {
    const edits = tasks.map((t) => ({ before: this.byId.get(t.id) ?? t, after: this.ops.trash(this.byId.get(t.id) ?? t) }))
    if (this.selectedId && tasks.some((t) => t.id === this.selectedId)) this.selectedId = null
    await this.commit(edits, label ?? `Deleted ${tasks.length} task${tasks.length === 1 ? '' : 's'}`)
  }

  schedulePatch(t: Task, when: When): { patch: Partial<Task>; label: string } {
    const today = this.today
    if (when === 'today') return { patch: { due: today, evening: false, someday: false, start: t.start && t.start > today ? null : t.start }, label: 'Moved to Today' }
    if (when === 'evening') return { patch: { due: today, evening: true, someday: false }, label: 'Moved to This evening' }
    if (when === 'tomorrow') return { patch: { due: addDays(today, 1), evening: false, someday: false }, label: 'Moved to Tomorrow' }
    if (when === 'someday') return { patch: { someday: true, due: null, dueTime: null, evening: false, northStarOn: null }, label: 'Moved to Someday' }
    if (when === 'clear') return { patch: { due: null, dueTime: null, evening: false, someday: false }, label: 'Date cleared' }
    return { patch: { due: when.date, someday: false, evening: when.date === today ? t.evening : false }, label: `Scheduled for ${when.date}` }
  }

  async schedule(t: Task, when: When) {
    const { patch, label } = this.schedulePatch(t, when)
    await this.update(t, patch, label, label)
  }

  async scheduleMany(tasks: Task[], when: When) {
    if (tasks.length === 1) return this.schedule(tasks[0], when)
    const { label } = this.schedulePatch(tasks[0], when)
    await this.bulkEdit(tasks, label, (t) => this.schedulePatch(t, when).patch)
  }

  async trash(t: Task) {
    if (this.selectedId === t.id) this.selectNext(t.id)
    await this.commit([{ before: t, after: this.ops.trash(t) }], `Deleted “${t.title}”`)
  }

  async restore(t: Task) {
    await this.commit([{ before: t, after: this.ops.restore(t) }], `Restored “${t.title}”`)
  }

  async deleteForever(t: Task) {
    if (this.selectedId === t.id) this.selectedId = null
    await this.commit([{ before: t, after: null }], `Deleted “${t.title}” for good`)
  }

  async emptyTrash() {
    const trashed = this.tasks.filter((t) => t.status === 'trashed')
    this.selectedId = null
    await this.commit(trashed.map((t) => ({ before: t, after: null })), 'Trash emptied')
  }

  async rollover(undoable = true) {
    const edits = this.changes(this.ops.rollover(this.tasks, this.today))
    await this.commit(edits, undoable ? `Moved ${edits.length} to today` : undefined)
  }

  async toggleNorthStar(t: Task) {
    await this.commit(this.changes(this.ops.setNorthStar(t, this.tasks, this.today)))
  }

  async comment(t: Task, text: string) {
    if (!text.trim()) return
    await this.commit([{ before: t, after: this.ops.log(t, `Comment: ${text.trim()}`) }])
  }

  /** Writes a new manual order for [ids], in that order (Today has its own order field). */
  async reorder(ids: string[], today: boolean) {
    const base = Date.now()
    const now = new Date().toISOString()
    const edits = ids.flatMap((id, i) => {
      const t = this.byId.get(id)
      if (!t) return []
      return [{ before: t, after: today ? { ...t, todayOrder: i, updatedAt: now } : { ...t, order: base + i, updatedAt: now } }]
    })
    await this.commit(edits, 'Reordered')
  }

  resolveDestination(name: string | null): { projectId: string | null; areaId: string | null } {
    if (!name) return { projectId: null, areaId: null }
    const p = this.projects.find((x) => !x.completed && norm(x.name) === norm(name))
    if (p) return { projectId: p.id, areaId: p.areaId }
    const a = this.areas.find((x) => norm(x.name) === norm(name))
    return { projectId: null, areaId: a?.id ?? null }
  }

  isDestination = (name: string) =>
    this.projects.some((p) => !p.completed && norm(p.name) === norm(name)) || this.areas.some((a) => norm(a.name) === norm(name))

  /** Where a new task goes when Quick Add doesn't say: the place you're looking at. */
  defaults(): Partial<Task> {
    const seed = this.captureSeed
    if (seed) {
      return {
        projectId: seed.projectId ?? null, sectionId: seed.sectionId ?? null, areaId: seed.areaId ?? null, parentId: seed.parentId ?? null,
        due: seed.due ?? null, tags: seed.tags ?? [], someday: seed.someday ?? false,
      }
    }
    const v = this.view
    if (v.kind === 'today') return { due: this.today }
    if (v.kind === 'project') return { projectId: v.id, areaId: this.projectById.get(v.id)?.areaId ?? null }
    if (v.kind === 'area') return { areaId: v.id }
    if (v.kind === 'tag') return { tags: [v.tag] }
    if (v.kind === 'someday') return { someday: true }
    if (v.kind === 'plan') return { due: v.date }
    return {}
  }

  async create(p: Parsed, notes = '', extra: Partial<Task> = {}): Promise<Task | null> {
    if (!p.title.trim()) return null
    const dest = this.resolveDestination(p.destination)
    const base = { ...defaultTask(), ...this.defaults(), ...extra }
    const explicitDate = p.due != null || p.someday || p.start != null
    const draft: Task = {
      ...base,
      title: p.title.trim(),
      notes,
      priority: p.priority ?? base.priority ?? 4,
      due: explicitDate ? p.due : base.due,
      dueTime: p.dueTime ?? base.dueTime,
      start: p.start ?? base.start,
      deadline: p.deadline ?? base.deadline,
      evening: p.evening || (!!p.dueTime && p.dueTime >= this.settings.eveningStarts) || base.evening,
      someday: p.someday || (!explicitDate && base.someday),
      recurrence: p.recurrence ?? base.recurrence,
      projectId: dest.projectId ?? (p.destination ? null : base.projectId),
      areaId: dest.projectId || dest.areaId ? dest.areaId : base.areaId,
      sectionId: dest.projectId ? null : base.sectionId,
      tags: [...new Set([...base.tags, ...p.tags])],
      order: Date.now(),
      reminders: base.reminders.length ? base.reminders : (p.dueTime ?? base.dueTime) ? [{ before: 0 }] : [],
    }
    const task = this.ops.create(draft)
    await this.commit([{ after: task }], `Added “${task.title}”`)
    return task
  }

  async duplicate(t: Task) {
    const copy = this.ops.create({
      ...t, id: newId(), status: 'open', completedAt: null, trashedAt: null, trashedFrom: null, northStarOn: null,
      activity: [], checklist: t.checklist.map((c) => ({ ...c, id: newId().slice(0, 8), done: false })), order: t.order + 0.5, attachments: [],
    })
    await this.commit([{ after: copy }], `Duplicated “${t.title}”`)
    this.select(copy.id)
  }

  // ------------------------------------------------------------------ structure: areas, projects, sections, filters

  private async saveDoc(collection: 'areas' | 'projects' | 'filters', id: string, fields: Fields) {
    await this.write([{ id, collection, fields }])
  }

  private async deleteDoc(collection: 'areas' | 'projects' | 'filters', id: string) {
    await this.write([{ id, collection, delete: true }])
  }

  private upsert<T extends { id: string; order: number }>(list: T[], item: T): T[] {
    const i = list.findIndex((x) => x.id === item.id)
    const out = i >= 0 ? list.map((x) => (x.id === item.id ? item : x)) : [...list, item]
    return out.sort((a, b) => a.order - b.order)
  }

  async saveArea(a: Area, undoLabel?: string) {
    const before = this.areaById.get(a.id)
    this.areas = this.upsert(this.areas, a)
    await this.saveDoc('areas', a.id, encodeArea(a))
    if (undoLabel) this.offerUndo(undoLabel, () => (before ? this.saveArea(before) : this.deleteAreaOnly(a.id)))
  }

  private async deleteAreaOnly(id: string) {
    this.areas = this.areas.filter((x) => x.id !== id)
    await this.deleteDoc('areas', id)
  }

  /** Deleting an area keeps its projects and tasks; they just lose the area. */
  async deleteArea(a: Area) {
    const projects = this.projects.filter((p) => p.areaId === a.id)
    const tasks = this.tasks.filter((t) => t.areaId === a.id)
    for (const p of projects) await this.saveProject({ ...p, areaId: null })
    const now = new Date().toISOString()
    const edits = tasks.map((t) => ({ before: t, after: { ...t, areaId: null, updatedAt: now } }))
    await this.commit(edits)
    await this.deleteAreaOnly(a.id)
    if (this.view.kind === 'area' && this.view.id === a.id) this.go({ kind: 'today' })
    this.offerUndo('Area deleted; projects and tasks kept', async () => {
      await this.saveArea(a)
      for (const p of projects) await this.saveProject(p)
      await this.revert(edits)
    })
  }

  async saveProject(p: Project, undoLabel?: string) {
    const before = this.projectById.get(p.id)
    this.projects = this.upsert(this.projects, p)
    await this.saveDoc('projects', p.id, encodeProject(p))
    if (undoLabel) this.offerUndo(undoLabel, () => (before ? this.saveProject(before) : this.deleteProjectOnly(p.id)))
  }

  private async deleteProjectOnly(id: string) {
    this.projects = this.projects.filter((x) => x.id !== id)
    await this.deleteDoc('projects', id)
  }

  /** Deleting a project moves its open tasks to Trash (restorable for 30 days). */
  async deleteProject(p: Project) {
    const tasks = this.tasks.filter((t) => t.projectId === p.id && t.status === 'open')
    const edits = tasks.map((t) => ({ before: t, after: this.ops.trash(t) }))
    await this.commit(edits)
    await this.deleteProjectOnly(p.id)
    if (this.view.kind === 'project' && this.view.id === p.id) this.go({ kind: 'today' })
    this.offerUndo('Project deleted; its tasks are in Trash', async () => {
      await this.saveProject(p)
      await this.revert(edits)
    })
  }

  /** Completing a project completes its open tasks too. */
  async completeProject(p: Project) {
    const tasks = this.tasks.filter((t) => t.projectId === p.id && t.status === 'open')
    const edits = tasks.flatMap((t) => this.changes(this.ops.complete(t)))
    await this.commit(edits)
    await this.saveProject({ ...p, completed: true })
    this.offerUndo(`${p.name} completed`, async () => {
      await this.saveProject(p)
      await this.revert(edits)
    })
  }

  async addSection(p: Project, name: string) {
    const order = Math.max(0, ...p.sections.map((s) => s.order)) + 1
    await this.saveProject({ ...p, sections: [...p.sections, { id: newId(), name, order, collapsed: false }] }, `Added section “${name}”`)
  }

  async renameSection(p: Project, id: string, name: string) {
    await this.saveProject({ ...p, sections: p.sections.map((s) => (s.id === id ? { ...s, name } : s)) })
  }

  async moveSection(p: Project, id: string, delta: number) {
    const sorted = [...p.sections].sort((a, b) => a.order - b.order)
    const i = sorted.findIndex((s) => s.id === id)
    const j = i + delta
    if (i < 0 || j < 0 || j >= sorted.length) return
    ;[sorted[i], sorted[j]] = [sorted[j], sorted[i]]
    await this.saveProject({ ...p, sections: sorted.map((s, k) => ({ ...s, order: k })) })
  }

  async toggleSection(p: Project, id: string) {
    await this.saveProject({ ...p, sections: p.sections.map((s) => (s.id === id ? { ...s, collapsed: !s.collapsed } : s)) })
  }

  /** Deleting a section keeps its tasks in the project (no section). */
  async deleteSection(p: Project, id: string) {
    const tasks = this.tasks.filter((t) => t.projectId === p.id && t.sectionId === id)
    const edits = tasks.map((t) => ({ before: t, after: this.ops.edit(t, { ...t, sectionId: null }, 'Section removed') }))
    await this.commit(edits)
    await this.saveProject({ ...p, sections: p.sections.filter((s) => s.id !== id) })
    this.offerUndo('Section deleted; tasks kept', async () => {
      await this.saveProject(p)
      await this.revert(edits)
    })
  }

  async saveFilter(f: SavedFilter) {
    this.filters = this.upsert(this.filters, f)
    await this.saveDoc('filters', f.id, encodeFilter(f))
  }

  async deleteFilter(f: SavedFilter) {
    this.filters = this.filters.filter((x) => x.id !== f.id)
    await this.deleteDoc('filters', f.id)
    if (this.view.kind === 'filter' && this.view.id === f.id) this.go({ kind: 'today' })
    this.offerUndo(`Deleted filter “${f.name}”`, () => this.saveFilter(f))
  }

  /** Moves tasks to a project/area/section (or the Inbox when all are null). */
  async moveTo(tasks: Task[], dest: { projectId: string | null; areaId: string | null; sectionId?: string | null }) {
    const name = dest.projectId ? this.projectById.get(dest.projectId)?.name : dest.areaId ? this.areaById.get(dest.areaId)?.name : 'Inbox'
    const patch = { projectId: dest.projectId, areaId: dest.projectId ? this.projectById.get(dest.projectId)?.areaId ?? null : dest.areaId, sectionId: dest.sectionId ?? null }
    if (tasks.length === 1) await this.update(tasks[0], patch, `Moved to ${name}`, `Moved to ${name}`)
    else await this.bulkEdit(tasks, `Moved to ${name}`, () => patch)
  }

  // ------------------------------------------------------------------ import

  async applyImport(plan: import('./domain/transfer.js').Plan) {
    for (const a of plan.areas) await this.saveArea(a)
    for (const p of plan.projects) await this.saveProject(p)
    for (const f of plan.filters) await this.saveFilter(f)
    const edits: Edit[] = plan.tasks.map((t) => ({ before: this.byId.get(t.id), after: t }))
    // Full documents: a backup restores exactly.
    this.applyLocal(edits)
    const writes: Write[] = edits.map((e) => ({ ...buildWrite(undefined, e.after!)!, exists: undefined }))
    await this.write(writes)
    this.offerUndo(`Imported ${plan.tasks.length} tasks`, async () => {
      await this.revert(edits)
      for (const f of plan.filters) await this.deleteDoc('filters', f.id)
      this.filters = this.filters.filter((f) => !plan.filters.some((x) => x.id === f.id))
    })
  }

  // ------------------------------------------------------------------ attachments (Firestore chunks, like the phone)

  async attach(t: Task, file: File) {
    if (file.size > FILE_MAX) {
      this.flash('Files over 10 MB need Cloud Storage, which isn’t set up. Attach something smaller.')
      return
    }
    const id = newId()
    const bytes = new Uint8Array(await file.arrayBuffer())
    const mime = file.type || 'application/octet-stream'
    const pending: Attachment = { id, name: file.name, size: bytes.length, mime, path: null }
    const cur = this.byId.get(t.id) ?? t
    await this.update(cur, { attachments: [...cur.attachments, pending] }, `Attached ${file.name}`)
    this.uploading.add(id)
    try {
      const chunks: Uint8Array[] = []
      for (let i = 0; i < Math.max(1, bytes.length); i += FILE_CHUNK) chunks.push(bytes.subarray(i, i + FILE_CHUNK))
      await this.client().commit(
        chunks.map((c, i) => ({
          id: `${id}_${i}`,
          collection: 'files' as const,
          fields: { data: { bytesValue: toBase64(c) }, task: { stringValue: t.id }, mime: { stringValue: mime } },
        })),
      )
      const now = this.byId.get(t.id)
      if (now) {
        const after = { ...now, attachments: now.attachments.map((a) => (a.id === id ? { ...a, path: `fs:${id}:${chunks.length}` } : a)), updatedAt: new Date().toISOString() }
        await this.commit([{ before: now, after }])
      }
    } catch (e) {
      const now = this.byId.get(t.id)
      if (now) await this.commit([{ before: now, after: { ...now, attachments: now.attachments.filter((a) => a.id !== id), updatedAt: new Date().toISOString() } }])
      this.flash(`Couldn’t upload ${file.name} · ${e instanceof Error ? e.message : e}`)
    } finally {
      this.uploading.delete(id)
    }
  }

  async openAttachment(a: Attachment) {
    if (!a.path) return this.flash('Still uploading')
    if (!a.path.startsWith('fs:')) return this.flash('This file is in Cloud Storage, which the Mac app can’t read yet.')
    const [, id, n] = a.path.split(':')
    try {
      const parts: string[] = []
      for (let i = 0; i < Number(n); i++) {
        const f = await this.client().getDoc('files', `${id}_${i}`)
        const v = f?.data
        if (!v || !('bytesValue' in v)) throw new Error(`Part ${i} is missing`)
        parts.push(v.bytesValue)
      }
      const bytes = parts.map((p) => Uint8Array.from(atob(p), (c) => c.charCodeAt(0)))
      const all = new Uint8Array(bytes.reduce((s, b) => s + b.length, 0))
      let off = 0
      for (const b of bytes) {
        all.set(b, off)
        off += b.length
      }
      if (inTauri()) await invoke('open_attachment', { id, name: a.name, data: toBase64(all) })
      else window.open(URL.createObjectURL(new Blob([all], { type: a.mime })))
    } catch (e) {
      this.flash(`Couldn’t open ${a.name} · ${e instanceof Error ? e.message : e}`)
    }
  }

  async detach(t: Task, a: Attachment) {
    const cur = this.byId.get(t.id) ?? t
    await this.update(cur, { attachments: cur.attachments.filter((x) => x.id !== a.id) }, `Removed ${a.name}`, `Removed ${a.name}`)
    // The stored file is deleted once the undo window has passed (and undo wasn't used).
    if (a.path?.startsWith('fs:')) {
      const [, id, n] = a.path.split(':')
      setTimeout(() => {
        if (this.byId.get(t.id)?.attachments.some((x) => x.id === a.id)) return
        void this.write(Array.from({ length: Number(n) }, (_, i) => ({ id: `${id}_${i}`, collection: 'files' as const, delete: true })))
      }, 15_000)
    }
  }

  // ------------------------------------------------------------------ link titles

  /** A task whose title is just a link gets the page's title; the link moves to the top of its notes. */
  private async fixLinkTitles() {
    if (!inTauri()) return
    for (const t of this.tasks) {
      if (t.status !== 'open') continue
      const url = titleLink(t.title)
      if (!url || this.triedLinks.has(t.id + '|' + url)) continue
      this.triedLinks.add(t.id + '|' + url)
      void (async () => {
        const title = await fetchTitle(url).catch(() => null)
        const now = this.byId.get(t.id)
        if (!title || !now || now.title.trim() !== t.title.trim()) return
        await this.update(now, { title, notes: notesWithLink(url, now.notes) }, 'Title from link')
      })()
    }
  }

  // ------------------------------------------------------------------ navigation

  go(v: View, remember = true) {
    if (remember && JSON.stringify(v) !== JSON.stringify(this.view)) {
      this.history.push(this.view)
      if (this.history.length > 50) this.history.shift()
    }
    this.view = v
    this.paletteOpen = false
    this.selection.clear()
    if (this.selectedId && !this.groupsFor(v).some((g) => g.tasks.some((t) => t.id === this.selectedId)) && !(v.kind === 'today' && this.todayData.northStar?.id === this.selectedId)) {
      this.selectedId = null
    }
  }

  back() {
    const v = this.history.pop()
    if (v) this.go(v, false)
  }

  select(id: string | null) {
    this.selectedId = id
  }

  /** ⌘-click toggles, ⇧-click extends from the last selected row. */
  pick(id: string, e: { metaKey: boolean; shiftKey: boolean; ctrlKey?: boolean }) {
    if (e.shiftKey && (this.selectedId || this.selection.size)) {
      const list = this.visible.map((t) => t.id)
      const anchor = this.selectedId ?? [...this.selection].pop()!
      const [a, b] = [list.indexOf(anchor), list.indexOf(id)].sort((x, y) => x - y)
      if (a >= 0 && b >= 0) for (const x of list.slice(a, b + 1)) this.selection.add(x)
      if (this.selectedId) this.selection.add(this.selectedId)
      this.selectedId = null
      return
    }
    if (e.metaKey || e.ctrlKey) {
      if (this.selectedId && !this.selection.size) this.selection.add(this.selectedId)
      if (this.selection.has(id)) this.selection.delete(id)
      else this.selection.add(id)
      this.selectedId = null
      if (this.selection.size === 1) {
        this.selectedId = [...this.selection][0]
        this.selection.clear()
      }
      return
    }
    this.selection.clear()
    this.selectedId = this.selectedId === id ? null : id
  }

  /** The tasks an action applies to: the multi-selection, else the selected task. */
  targets(): Task[] {
    if (this.selection.size) return [...this.selection].map((id) => this.byId.get(id)).filter((t): t is Task => !!t)
    return this.selected ? [this.selected] : []
  }

  move(delta: number, extend = false) {
    const list = this.visible
    if (!list.length) return
    const cur = this.selectedId ?? (this.selection.size ? [...this.selection].pop()! : null)
    const i = list.findIndex((t) => t.id === cur)
    const next = i < 0 ? (delta > 0 ? 0 : list.length - 1) : Math.min(list.length - 1, Math.max(0, i + delta))
    if (extend && cur) {
      this.selection.add(cur)
      this.selection.add(list[next].id)
      this.selectedId = null
    } else {
      this.selection.clear()
      this.selectedId = list[next].id
    }
    queueMicrotask(() => document.querySelector(`[data-task="${list[next].id}"]`)?.scrollIntoView({ block: 'nearest' }))
  }

  private selectNext(id: string) {
    const list = this.visible
    const i = list.findIndex((t) => t.id === id)
    this.selectedId = list[i + 1]?.id ?? list[i - 1]?.id ?? null
  }

  openCapture(seed: AppState['captureSeed'] = null) {
    this.captureSeed = seed
    this.paletteOpen = false
    this.captureOpen = true
  }
}

async function fetchTitle(url: string): Promise<string | null> {
  const get = (u: string, accept?: string) => invoke<string>('fetch_text', { url: u, accept: accept ?? null })
  // X/Twitter pages are a script shell titled "X"; their public oEmbed has the post's author and text.
  if (/^https?:\/\/(www\.|mobile\.)?(x|twitter)\.com\/[^/]+\/status\//i.test(url)) {
    const j = JSON.parse(await get(`https://publish.twitter.com/oembed?omit_script=1&dnt=1&url=${encodeURIComponent(url.split('?')[0])}`, 'application/json'))
    const author = String(j.author_name ?? '').trim()
    const p = /<p[^>]*>([\s\S]*?)<\/p>/i.exec(String(j.html ?? ''))?.[1] ?? ''
    const text = decodeEntities(p.replace(/<br\s*\/?>/gi, ' ')).replace(/https?:\/\/t\.co\/\S+/g, '').trim()
    return cleanTitle(author && text ? `${author}: ${text}` : author ? `Post by ${author}` : text)
  }
  // YouTube serves a consent wall to cookieless requests in some regions; its oEmbed has the title.
  if (/^https?:\/\/((www|m|music)\.)?(youtube\.com|youtu\.be)\//i.test(url)) {
    try {
      const j = JSON.parse(await get(`https://www.youtube.com/oembed?format=json&url=${encodeURIComponent(url)}`, 'application/json'))
      const t = cleanTitle(j.title)
      if (t) return t
    } catch {}
  }
  const html = await get(url)
  for (const raw of parseTitles(html)) {
    const t = cleanTitle(decodeEntities(raw))
    if (t && !genericTitle(t, url)) return t
  }
  return null
}

// ------------------------------------------------------------------ reminders (macOS notifications)

class ReminderScheduler {
  private timer: ReturnType<typeof setInterval> | null = null
  private last = Date.now()
  private allowed: boolean | null = null

  start() {
    this.stop()
    this.last = Date.now() - 1000
    this.timer = setInterval(() => this.check(), 15_000)
  }

  stop() {
    if (this.timer) clearInterval(this.timer)
    this.timer = null
  }

  private fired(): Record<string, number> {
    try {
      return JSON.parse(localStorage.getItem('ns.fired') ?? '{}')
    } catch {
      return {}
    }
  }

  private async notify(title: string, body: string) {
    if (!inTauri()) return
    const n = await import('@tauri-apps/plugin-notification')
    if (this.allowed == null) {
      this.allowed = await n.isPermissionGranted()
      if (!this.allowed) this.allowed = (await n.requestPermission()) === 'granted'
    }
    if (this.allowed) n.sendNotification({ title, body })
  }

  /** Fires what came due since the last check (a sleeping Mac catches up once, not per missed minute). */
  check() {
    if (!app.loaded) return
    const now = Date.now()
    const from = Math.max(this.last, now - 6 * 3600_000)
    this.last = now
    const fired = this.fired()
    const due = alarms(app.tasks, from, app.settings.defaultReminderTime, app.today).filter((a) => a.at <= now && !fired[`${a.key}@${a.at}`])
    for (const a of due) {
      fired[`${a.key}@${a.at}`] = now
      void this.notify(a.title, a.body)
    }
    // Morning planning: one nudge a day at the chosen time.
    const pt = app.settings.planningTime
    if (pt) {
      const [h, m] = pt.split(':').map(Number)
      const at = new Date()
      at.setHours(h, m, 0, 0)
      const key = `plan@${app.today}`
      if (at.getTime() > from && at.getTime() <= now && !fired[key]) {
        fired[key] = now
        const n = app.counts.today
        void this.notify('Plan your day', n ? `${n} task${n === 1 ? '' : 's'} for today${app.counts.overdue ? ` · ${app.counts.overdue} from earlier` : ''}` : 'Nothing planned yet. Pick what matters today.')
      }
    }
    for (const [k, t] of Object.entries(fired)) if (now - t > 3 * 86_400_000) delete fired[k]
    try {
      localStorage.setItem('ns.fired', JSON.stringify(fired))
    } catch {}
  }
}

const reminders = new ReminderScheduler()

export const app = new AppState()

import type { Db, Fields, Transform, Write } from './firestore.js'
import { fv } from './firestore.js'
import {
  PROJECT_FIELD_KEYS,
  TASK_FIELD_KEYS,
  decodeArea,
  decodeFilter,
  decodeProject,
  decodeTask,
  encodeActivity,
  encodeProject,
  encodeTask,
  type Area,
  type Project,
  type SavedFilter,
  type Task,
} from './model.js'

export interface Snapshot {
  tasks: Task[]
  areas: Area[]
  projects: Project[]
  filters: SavedFilter[]
}

export async function loadSnapshot(db: Db): Promise<Snapshot> {
  const [tasks, areas, projects, filters] = await Promise.all([
    db.listTasks(),
    db.listCollection('areas'),
    db.listCollection('projects'),
    db.listCollection('filters'),
  ])
  return {
    tasks: tasks.map((d) => decodeTask(d.id, d.fields)),
    areas: areas.map((d) => decodeArea(d.id, d.fields)),
    projects: projects.map((d) => decodeProject(d.id, d.fields)),
    filters: filters.map((d) => decodeFilter(d.id, d.fields)),
  }
}

/** Areas, projects and filters only: small collections, refreshed less often than tasks. */
export async function loadStructure(db: Db): Promise<Omit<Snapshot, 'tasks'>> {
  const [areas, projects, filters] = await Promise.all([
    db.listCollection('areas'),
    db.listCollection('projects'),
    db.listCollection('filters'),
  ])
  return {
    areas: areas.map((d) => decodeArea(d.id, d.fields)),
    projects: projects.map((d) => decodeProject(d.id, d.fields)),
    filters: filters.map((d) => decodeFilter(d.id, d.fields)),
  }
}

function sameActivity(a: Task['activity'][number], b: Task['activity'][number]): boolean {
  return a.at === b.at && a.text === b.text && a.device === b.device
}

/** Builds the narrowest write that turns [before] into [after]. */
export function buildWrite(before: Task | undefined, after: Task): Write | null {
  if (!before) {
    return {
      id: after.id,
      fields: encodeTask(after),
      mask: [...TASK_FIELD_KEYS],
      exists: false,
    }
  }

  const previous = encodeTask(before)
  const next = encodeTask(after)
  const fields: Fields = {}
  const mask: string[] = []
  for (const key of TASK_FIELD_KEYS) {
    if (key === 'activity') continue
    if (JSON.stringify(next[key]) === JSON.stringify(previous[key])) continue
    fields[key] = next[key]
    mask.push(key)
  }

  let transforms: Transform[] | undefined
  const growsFromPrefix =
    after.activity.length >= before.activity.length &&
    before.activity.every((entry, i) => sameActivity(entry, after.activity[i]))
  const added = after.activity.slice(before.activity.length)
  if (growsFromPrefix && added.length > 0 && after.activity.length <= 60) {
    transforms = [
      {
        fieldPath: 'activity',
        appendMissingElements: { values: added.map((entry) => fv.map(encodeActivity(entry))) },
      },
    ]
  } else if (JSON.stringify(next.activity) !== JSON.stringify(previous.activity)) {
    fields.activity = next.activity
    mask.push('activity')
  }

  if (!mask.length && !transforms?.length) return null
  return { id: after.id, fields, mask, transforms, exists: true }
}

export function buildProjectWrite(project: Project): Write {
  return {
    id: project.id,
    collection: 'projects',
    fields: encodeProject(project),
    mask: [...PROJECT_FIELD_KEYS],
    exists: false,
  }
}

export class Store {
  constructor(private readonly db: Db) {}

  snapshot(): Promise<Snapshot> {
    return loadSnapshot(this.db)
  }

  /** Applies one change. A create uses the full document; an edit writes only changed fields. */
  async apply(before: Task | undefined, after: Task): Promise<void> {
    const write = buildWrite(before, after)
    if (write) await this.db.commit([write])
  }

  /** Creates a project document. There is no project update tool. */
  async createProject(project: Project): Promise<void> {
    await this.db.commit([buildProjectWrite(project)])
  }

  /** Applies several related changes (e.g. a recurring completion writes two documents) atomically. */
  async applyAll(changes: { before?: Task; after: Task }[]): Promise<void> {
    const writes = changes.map((c) => buildWrite(c.before, c.after)).filter((w): w is Write => w != null)
    if (writes.length) await this.db.commit(writes)
  }

  /** Smoke-test cleanup only. */
  async deleteTask(id: string): Promise<void> {
    await this.db.deleteTask(id)
  }
}

export function resolveTask(tasks: Task[], key: string): Task {
  const q = key.trim()
  const exact = tasks.find((t) => t.id === q)
  if (exact) return exact
  const matches = tasks.filter((t) => t.id.startsWith(q))
  if (matches.length === 1) return matches[0]
  if (!matches.length) throw new Error(`No task matches "${key}".`)
  throw new Error(
    `"${key}" is ambiguous: ${matches
      .slice(0, 6)
      .map((t) => `${t.id} (${t.title})`)
      .join(', ')}${matches.length > 6 ? ` and ${matches.length - 6} more` : ''}`,
  )
}

function normName(name: string): string {
  return name.toLowerCase().replace(/[\s_-]+/g, '')
}

export function resolveProject(projects: Project[], key: string): Project {
  const q = key.trim()
  const exact = projects.find((p) => p.id === q)
  if (exact) return exact
  const byId = projects.filter((p) => p.id.startsWith(q))
  if (byId.length === 1) return byId[0]
  const byName = projects.filter((p) => normName(p.name) === normName(q))
  if (byName.length === 1) return byName[0]
  const found = byId.length ? byId : byName
  if (!found.length) throw new Error(`No project matches "${key}". Use list_structure to see projects.`)
  throw new Error(`"${key}" is ambiguous: ${found.slice(0, 6).map((p) => `${p.id} (${p.name})`).join(', ')}`)
}

export function resolveArea(areas: Area[], key: string): Area {
  const q = key.trim()
  const exact = areas.find((a) => a.id === q)
  if (exact) return exact
  const byId = areas.filter((a) => a.id.startsWith(q))
  if (byId.length === 1) return byId[0]
  const byName = areas.filter((a) => normName(a.name) === normName(q))
  if (byName.length === 1) return byName[0]
  const found = byId.length ? byId : byName
  if (!found.length) throw new Error(`No area matches "${key}". Use list_structure to see areas.`)
  throw new Error(`"${key}" is ambiguous: ${found.slice(0, 6).map((a) => `${a.id} (${a.name})`).join(', ')}`)
}

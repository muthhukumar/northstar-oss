import type { Db, Doc, Fields, Write } from './firestore.js'
import { decodeArea, decodeFilter, decodeProject, decodeTask, encodeTask, type Task } from './model.js'

/**
 * In-memory stand-in for FirestoreClient with Firestore's commit semantics: updateMask is
 * honoured, appendMissingElements appends, and currentDocument preconditions fail like the real
 * thing. Documents are stored already encoded, so a test notices when a write would drop a field.
 */
export class FakeDb implements Db {
  docs = new Map<string, Fields>()
  areas = new Map<string, Fields>()
  projects = new Map<string, Fields>()
  filters = new Map<string, Fields>()
  commits: Write[][] = []

  async listTasks(): Promise<Doc[]> {
    return [...this.docs].map(([id, fields]) => ({ id, fields }))
  }

  async listCollection(name: 'areas' | 'projects' | 'filters'): Promise<Doc[]> {
    const map = name === 'areas' ? this.areas : name === 'projects' ? this.projects : this.filters
    return [...map].map(([id, fields]) => ({ id, fields }))
  }

  async getTask(id: string): Promise<Doc> {
    const fields = this.docs.get(id)
    if (!fields) throw new Error(`not found: ${id}`)
    return { id, fields }
  }

  async commit(writes: Write[]): Promise<void> {
    this.commits.push(writes)
    for (const write of writes) {
      const target = write.collection === 'projects' ? this.projects : this.docs
      const existing = target.get(write.id)
      if (write.exists === true && !existing) throw new Error(`missing ${write.id}`)
      if (write.exists === false && existing) throw new Error(`already exists ${write.id}`)
      const next: Fields = write.mask ? { ...(existing ?? {}) } : {}
      for (const [key, value] of Object.entries(write.fields ?? {})) {
        if (!write.mask || write.mask.includes(key)) next[key] = value
      }
      for (const transform of write.transforms ?? []) {
        const current = next[transform.fieldPath]
        const values =
          current && 'arrayValue' in current ? [...(current.arrayValue.values ?? [])] : []
        next[transform.fieldPath] = {
          arrayValue: { values: [...values, ...(transform.appendMissingElements?.values ?? [])] },
        }
      }
      target.set(write.id, next)
    }
  }

  async deleteTask(id: string): Promise<void> {
    this.docs.delete(id)
  }

  // ---------------------------------------------------------------- seeding & reading

  seed(task: Task): Task {
    this.docs.set(task.id, encodeTask(task))
    return task
  }

  task(id: string): Task {
    const fields = this.docs.get(id)
    if (!fields) throw new Error(`not found: ${id}`)
    return decodeTask(id, fields)
  }

  tasks(): Task[] {
    return [...this.docs].map(([id, fields]) => decodeTask(id, fields))
  }

  seedArea(id: string, fields: Fields): void {
    this.areas.set(id, fields)
  }

  seedProject(id: string, fields: Fields): void {
    this.projects.set(id, fields)
  }

  seedFilter(id: string, fields: Fields): void {
    this.filters.set(id, fields)
  }

  area(id: string) {
    return decodeArea(id, this.areas.get(id)!)
  }

  project(id: string) {
    return decodeProject(id, this.projects.get(id)!)
  }

  savedFilter(id: string) {
    return decodeFilter(id, this.filters.get(id)!)
  }

  /** The writes in the most recent commit. */
  get last(): Write[] {
    return this.commits.at(-1) ?? []
  }
}

/** Firestore string map for seeds. */
export function fields(entries: Record<string, unknown>): Fields {
  const out: Fields = {}
  for (const [key, value] of Object.entries(entries)) {
    if (value == null) out[key] = { nullValue: null }
    else if (typeof value === 'string') out[key] = { stringValue: value }
    else if (typeof value === 'number')
      out[key] = Number.isInteger(value) ? { integerValue: String(value) } : { doubleValue: value }
    else if (typeof value === 'boolean') out[key] = { booleanValue: value }
    else if (Array.isArray(value)) {
      out[key] = { arrayValue: { values: value.map((v) => ({ stringValue: String(v) })) } }
    } else throw new Error(`unsupported seed value for ${key}`)
  }
  return out
}

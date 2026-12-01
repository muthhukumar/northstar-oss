import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { test } from 'node:test'
import { repoRoot } from './config.js'
import {
  PROJECT_FIELD_KEYS,
  TASK_FIELD_KEYS,
  decodeTask,
  defaultTask,
  encodeProject,
  encodeTask,
  newId,
  type Project,
  type Recurrence,
  type Task,
} from './model.js'

const codecPath = join(
  repoRoot(),
  'android',
  'core',
  'data',
  'src',
  'main',
  'kotlin',
  'com',
  'muthukumar',
  'northstar',
  'data',
  'Codec.kt',
)

test('TASK_FIELD_KEYS matches the keys Codec.encode(Task) writes', () => {
  const source = readFileSync(codecPath, 'utf8')
  const start = source.indexOf('fun encode(t: Task): Map<String, Any?>')
  assert.ok(start >= 0, 'Codec.encode(Task) is missing from Codec.kt')
  const end = source.indexOf('fun decodeTask(', start)
  assert.ok(end > start, 'Codec.decodeTask is missing')
  const block = source.slice(start, end)
  const keys = [...block.matchAll(/put\("([^"]+)"/g)].map((m) => m[1])
  assert.deepEqual(keys, [...TASK_FIELD_KEYS], 'Codec.kt and model.ts disagree about the task fields')
})

function sample(overrides: Partial<Task> = {}): Task {
  return {
    ...defaultTask(),
    id: newId(),
    title: 'Write the MCP plan',
    notes: '- one\n- two',
    status: 'open',
    priority: 1,
    due: '2026-11-14',
    dueTime: '09:30',
    start: '2026-11-01',
    deadline: '2026-11-20',
    evening: true,
    someday: false,
    areaId: 'area1',
    projectId: 'project1',
    sectionId: 'section1',
    parentId: null,
    tags: ['claude', 'deep work'],
    checklist: [{ id: 'c1', text: 'draft', done: true }],
    recurrence: null,
    reminders: [{ before: 10 }, { date: '2026-11-13', time: '18:00' }],
    snoozedUntil: '2026-11-14T08:00:00.000Z',
    order: 42.5,
    todayOrder: 1.25,
    northStarOn: '2026-11-14',
    attachments: [
      { id: 'a1', name: 'plan.pdf', size: 1200, mime: 'application/pdf', path: null },
    ],
    activity: [
      { at: '2026-11-14T08:00:00.000Z', text: 'Created', device: 'phone' },
      { at: '2026-11-14T08:05:00.000Z', text: 'Claimed by claude', device: 'claude' },
    ],
    createdAt: '2026-11-01T10:00:00.000Z',
    updatedAt: '2026-11-14T08:05:00.000Z',
    completedAt: null,
    trashedAt: null,
    trashedFrom: null,
    detached: false,
    ...overrides,
  }
}

test('encodeTask → decodeTask round-trips every field', () => {
  const task = sample()
  const back = decodeTask(task.id, encodeTask(task))
  assert.deepEqual(back, task)
})

test('decodeTask tolerates a missing or malformed document', () => {
  const task = decodeTask('x', {})
  assert.equal(task.title, '')
  assert.equal(task.notes, '')
  assert.equal(task.status, 'open')
  assert.equal(task.priority, 4)
  assert.equal(task.due, null)
  assert.deepEqual(task.tags, [])
  assert.deepEqual(task.checklist, [])
  assert.deepEqual(task.activity, [])
  assert.equal(task.createdAt, '1970-01-01T00:00:00.000Z')
  assert.equal(task.detached, false)
})

test('decodeTask clamps priority into 1–4 and rejects bad dates/times', () => {
  const task = decodeTask('x', {
    priority: { integerValue: '0' },
    due: { stringValue: '2026-02-30' },
    dueTime: { stringValue: '9:30' },
    status: { stringValue: 'doing' },
  })
  assert.equal(task.priority, 1)
  assert.equal(task.due, null)
  assert.equal(task.dueTime, null)
  assert.equal(task.status, 'open')

  const high = decodeTask('x', { priority: { integerValue: '9' } })
  assert.equal(high.priority, 4)
})

test('a recurring rule survives the wire format', () => {
  const rule: Recurrence = {
    freq: 'monthly',
    interval: 2,
    mode: 'after',
    weekdays: [2, 4],
    monthDay: { n: -1, weekday: 5 },
    end: { count: 6 },
    occurrences: 3,
    anchor: '2026-11-01',
  }
  const task = sample({ recurrence: rule })
  const back = decodeTask(task.id, encodeTask(task))
  assert.deepEqual(back.recurrence, rule)
})

test('an unknown frequency decodes to no repeat', () => {
  const task = decodeTask('x', {
    recurrence: { mapValue: { fields: { freq: { stringValue: 'fortnightly' } } } },
  })
  assert.equal(task.recurrence, null)
})

function sampleProject(overrides: Partial<Project> = {}): Project {
  return {
    id: newId(),
    name: 'Home Makeover',
    areaId: 'area1',
    color: 'mint',
    notes: 'Paint, tiles and shelves',
    deadline: '2026-12-01',
    sections: [{ id: 's1', name: 'Ideas', order: 1, collapsed: false }],
    order: 12.5,
    completed: false,
    layout: 'board',
    ...overrides,
  }
}

/** Top-level keys of the outer mapOf, ignoring the nested section maps. */
function mapOfTopLevelKeys(block: string): string[] {
  const keys: string[] = []
  let depth = 0
  for (let i = block.indexOf('mapOf('); i < block.length; i++) {
    const ch = block[i]
    if (ch === '(' || ch === '{') depth++
    else if (ch === ')' || ch === '}') depth--
    else if (ch === '"' && depth === 1) {
      const end = block.indexOf('"', i + 1)
      if (end < 0) break
      if (block.slice(end + 1).startsWith(' to ')) keys.push(block.slice(i + 1, end))
      i = end
    }
  }
  return keys
}

test('PROJECT_FIELD_KEYS matches the keys Codec.encode(Project) writes', () => {
  const source = readFileSync(codecPath, 'utf8')
  const start = source.indexOf('fun encode(p: Project): Map<String, Any?>')
  assert.ok(start >= 0, 'Codec.encode(Project) is missing from Codec.kt')
  const end = source.indexOf('fun decodeProject(', start)
  assert.ok(end > start, 'Codec.decodeProject is missing')
  const keys = mapOfTopLevelKeys(source.slice(start, end))
  assert.deepEqual(keys, [...PROJECT_FIELD_KEYS], 'Codec.kt and model.ts disagree about the project fields')
  assert.deepEqual(Object.keys(encodeProject(sampleProject())), [...PROJECT_FIELD_KEYS])
})

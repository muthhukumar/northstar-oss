#!/usr/bin/env node
import { stdin, stdout } from 'node:process'
import { agentTag, configPath, discoverFirebase, loadConfig, loadSettings, saveConfig, timeZone } from './config.js'
import { todayInZone } from './dates.js'
import { FirestoreClient, signInWithPassword, type Db } from './firestore.js'
import { defaultTask, newId, type Task } from './model.js'
import { TaskOps } from './ops.js'
import { hasTag } from './select.js'
import { runHttpServer, runServer } from './server.js'
import { Store } from './store.js'
import * as Views from './views.js'

const USAGE = `northstar-mcp — the Northstar task list as an MCP server

Usage:
  northstar-mcp serve           stdio, for a harness that launches a child process
  northstar-mcp http            Streamable HTTP on 127.0.0.1:7341/mcp
  northstar-mcp login           sign in once; stores only a refresh token
  northstar-mcp check           who you are, counts, and what is tagged for the agent
  northstar-mcp smoke           end-to-end probe against the signed-in account

Environment:
  NORTHSTAR_MCP_CONFIG   config path (default ~/.config/northstar-mcp/config.json)
  NORTHSTAR_API_KEY      Firebase web API key (default: discovered in the checkout)
  NORTHSTAR_PROJECT_ID   Firebase project id
  NORTHSTAR_EMAIL        login email (or you are prompted)
  NORTHSTAR_PASSWORD     login password (or you are prompted, hidden)
  NORTHSTAR_AGENT        activity device name (default "claude")
  NORTHSTAR_TAG          opt-in tag (default = agent name)
  NORTHSTAR_TZ           the calendar time zone (default: this machine's)
  NORTHSTAR_MCP_TOKEN    bearer token for http mode
  PORT / HOST            http mode bind (default 7341 / 127.0.0.1)
`

/**
 * Prompts without readline. One buffered stdin iterator is shared by every
 * prompt, because closing a readline interface also releases stdin and a pipe
 * ends right after the first answer (the password prompt would never read).
 * Leftover input is kept, so pasting several answers at once works too.
 */
class Prompter {
  private iterator: AsyncIterator<string> | null = null
  private buffer = ''
  private ended = false

  private async pull(): Promise<boolean> {
    if (this.ended) return false
    if (!this.iterator) {
      stdin.setEncoding('utf8')
      this.iterator = stdin[Symbol.asyncIterator]() as AsyncIterator<string>
    }
    const { value, done } = await this.iterator.next()
    if (done) {
      this.ended = true
      return false
    }
    this.buffer += value
    return true
  }

  private takeLine(): string | null {
    const end = this.buffer.indexOf('\n')
    if (end === -1) return null
    const line = this.buffer.slice(0, end).replace(/\r$/, '')
    this.buffer = this.buffer.slice(end + 1)
    return line
  }

  private async restOfLine(): Promise<string> {
    for (;;) {
      const line = this.takeLine()
      if (line != null) return line
      if (!(await this.pull())) {
        const rest = this.buffer
        this.buffer = ''
        return rest
      }
    }
  }

  /** Release stdin so the process can exit after the last prompt. */
  close(): void {
    this.ended = true
    void this.iterator?.return?.().catch(() => {})
    stdin.pause()
  }

  async line(prompt: string): Promise<string> {
    stdout.write(prompt)
    const line = await this.restOfLine()
    return line
  }

  async secret(prompt: string): Promise<string> {
    stdout.write(prompt)
    // A pipe has no echo to suppress; the shared iterator reads the line.
    if (!stdin.isTTY) {
      const value = await this.restOfLine()
      stdout.write('\n')
      return value
    }

    const wasRaw = stdin.isRaw
    stdin.setRawMode(true)
    let value = ''
    try {
      for (;;) {
        while (this.buffer.length > 0) {
          const ch = this.buffer[0]
          this.buffer = this.buffer.slice(1)
          if (ch === '\r' || ch === '\n') {
            stdout.write('\n')
            return value
          }
          if (ch === '\u0003') {
            stdout.write('\n')
            process.exit(130)
          }
          if (ch === '\u007f' || ch === '\b') {
            if (value.length) {
              value = value.slice(0, -1)
              stdout.write('\b \b')
            }
            continue
          }
          value += ch
          stdout.write('*')
        }
        if (!(await this.pull())) {
          stdout.write('\n')
          return value
        }
      }
    } finally {
      stdin.setRawMode(wasRaw ?? false)
    }
  }
}

async function login(): Promise<void> {
  const prompt = new Prompter()
  try {
    const discovered = discoverFirebase()
    const apiKey =
      process.env.NORTHSTAR_API_KEY?.trim() ||
      discovered.apiKey ||
      (await prompt.line('Firebase web API key: ')).trim()
    const projectId =
      process.env.NORTHSTAR_PROJECT_ID?.trim() ||
      discovered.projectId ||
      (await prompt.line('Firebase project id: ')).trim()
    if (!apiKey || !projectId) throw new Error('Need both a Firebase API key and project id.')

    const email = process.env.NORTHSTAR_EMAIL?.trim() || (await prompt.line('Northstar email: ')).trim()
    if (!email) throw new Error('An email is required.')
    const password = process.env.NORTHSTAR_PASSWORD ?? (await prompt.secret('Northstar password: '))
    if (!password) throw new Error('A password is required.')

    const session = await signInWithPassword(apiKey, email, password)
    await saveConfig({
      apiKey,
      projectId,
      uid: session.localId,
      email: session.email,
      refreshToken: session.refreshToken,
    })
    stdout.write(
      `Signed in as ${session.email} (${projectId}).\nStored a refresh token in ${configPath()} (0600). The password was not saved.\n`,
    )
  } finally {
    prompt.close()
  }
}

function counts(tasks: Task[], today: string): Record<string, number> {
  const open = tasks.filter((t) => t.status === 'open')
  return {
    open: open.length,
    today: open.filter((t) => t.due === today || (t.due == null && t.start === today)).length,
    overdue: open.filter((t) => t.due != null && t.due < today).length,
    inbox: Views.inboxView(tasks).length,
    someday: open.filter((t) => t.someday).length,
    done: tasks.filter((t) => t.status === 'done').length,
  }
}

async function check(): Promise<void> {
  const settings = await loadSettings()
  const store = new Store(new FirestoreClient(settings.config))
  const snap = await store.snapshot()
  const today = todayInZone(settings.timeZone)
  const tagged = snap.tasks.filter((t) => t.status === 'open' && !t.someday && hasTag(t, settings.tag))
  const onToday = Views.todayView(snap.tasks, today)
  const todayIds = new Set(
    [onToday.northStar, ...onToday.fromEarlier, ...onToday.today, ...onToday.evening, ...onToday.comingUp]
      .filter((t): t is Task => t != null)
      .map((t) => t.id),
  )
  stdout.write(
    JSON.stringify(
      {
        email: settings.config.email || '(unknown)',
        uid: settings.config.uid,
        project: settings.config.projectId,
        agent: settings.agent,
        tag: `#${settings.tag}`,
        today,
        timeZone: settings.timeZone,
        counts: counts(snap.tasks, today),
        structure: { areas: snap.areas.length, projects: snap.projects.length },
        tagged: tagged.map((t) => ({
          id: t.id,
          title: t.title,
          due: t.due,
          priority: t.priority,
          onToday: todayIds.has(t.id),
        })),
      },
      null,
      2,
    ) + '\n',
  )
  if (!tagged.length) {
    stdout.write(`Nothing is tagged #${settings.tag} yet, so pick_task will not offer anything.\n`)
  }
}

/** A deterministic, uniquely tagged probe task; the smoke run owns it and cleans it up. */
async function smoke(): Promise<void> {
  const settings = await loadSettings()
  const db: Db = new FirestoreClient(settings.config)
  const store = new Store(db)
  const ops = new TaskOps(settings.agent, settings.timeZone)
  const today = ops.today()
  const run = `${Date.now().toString(36)}-${newId().slice(0, 6)}`
  const tag = `smoke-${run}`
  const title = `MCP smoke probe ${run} #${tag}`
  const checks: { name: string; ok: boolean; detail?: string }[] = []
  let id: string | null = null

  const verify = async (name: string, fn: () => Promise<unknown>) => {
    try {
      const detail = await fn()
      checks.push({ name, ok: true, detail: detail === undefined ? undefined : String(detail) })
    } catch (error) {
      checks.push({ name, ok: false, detail: (error as Error).message })
    }
  }

  try {
    await verify('create', async () => {
      const task: Task = ops.create({
        ...defaultTask(),
        title,
        due: today,
        priority: 1,
        tags: [tag],
        order: Date.now(),
      })
      id = task.id
      await store.apply(undefined, task)
      return task.id
    })
    if (!id) throw new Error('create failed, so the rest cannot run')
    const taskId = id

    await verify('read back', async () => {
      const snap = await store.snapshot()
      const task = snap.tasks.find((t) => t.id === taskId)
      if (!task) throw new Error('created task is not in the snapshot')
      if (task.title !== title) throw new Error(`title is "${task.title}"`)
      if (!task.tags.includes(tag)) throw new Error('tag is missing')
      if (task.due !== today) throw new Error(`due is ${task.due}`)
      if (task.priority !== 1) throw new Error(`priority is ${task.priority}`)
      return 'title, tag, due and priority match'
    })

    await verify('pick_task finds it', async () => {
      const snap = await store.snapshot()
      const result = await import('./select.js').then((m) =>
        m.pick(snap.tasks, snap.areas, snap.projects, { tag, today, scope: 'today' }),
      )
      if (!result?.task) throw new Error('pick_task returned nothing')
      if (result.task.id !== taskId) throw new Error(`pick_task chose ${result.task.id}`)
      return result.section
    })

    await verify('claim is idempotent', async () => {
      const { activeClaim } = await import('./select.js')
      let snap = await store.snapshot()
      let task = snap.tasks.find((t) => t.id === taskId)!
      const first = ops.claim(task, settings.agent)
      if (!first) throw new Error('first claim was refused')
      await store.apply(task, first)
      snap = await store.snapshot()
      task = snap.tasks.find((t) => t.id === taskId)!
      if (activeClaim(task)?.agent !== settings.agent) throw new Error('claim is not visible')
      const before = task.activity.length
      const second = ops.claim(task, settings.agent)
      if (second != null) throw new Error('second claim was not refused')
      snap = await store.snapshot()
      task = snap.tasks.find((t) => t.id === taskId)!
      if (task.activity.length !== before) throw new Error('second claim appended an entry')
      return 'one entry after two claim calls'
    })

    await verify('comment lands in activity', async () => {
      const snap = await store.snapshot()
      const task = snap.tasks.find((t) => t.id === taskId)!
      await store.apply(task, ops.log(task, 'Comment: smoke test says hello'))
      const after = (await store.snapshot()).tasks.find((t) => t.id === taskId)!
      if (!after.activity.some((a) => a.text === 'Comment: smoke test says hello' && a.device === settings.agent)) {
        throw new Error('comment is missing or from the wrong device')
      }
      return `${after.activity.length} entries`
    })

    await verify('complete', async () => {
      const snap = await store.snapshot()
      const task = snap.tasks.find((t) => t.id === taskId)!
      const writes = ops.complete(task)
      await store.applyAll([{ before: task, after: writes[0] }])
      const after = (await store.snapshot()).tasks.find((t) => t.id === taskId)!
      if (after.status !== 'done') throw new Error(`status is ${after.status}`)
      if (!after.completedAt) throw new Error('completedAt is missing')
      return `status=done, activity=${after.activity.length}`
    })

    await verify('trash and restore', async () => {
      const snap = await store.snapshot()
      const task = snap.tasks.find((t) => t.id === taskId)!
      const trashed = ops.trash(task)
      await store.apply(task, trashed)
      let after = (await store.snapshot()).tasks.find((t) => t.id === taskId)!
      if (after.status !== 'trashed' || after.trashedFrom !== 'done') {
        throw new Error(`trash is ${after.status}/${after.trashedFrom}`)
      }
      const restored = ops.restore(after)
      await store.apply(after, restored)
      after = (await store.snapshot()).tasks.find((t) => t.id === taskId)!
      if (after.status !== 'done') throw new Error(`restore is ${after.status}`)
      return 'done → trashed → done'
    })

    await verify('phone-readable activity cap', async () => {
      const snap = await store.snapshot()
      const task = snap.tasks.find((t) => t.id === taskId)!
      if (task.activity.length > 60) throw new Error(`${task.activity.length} entries`)
      return `${task.activity.length} entries (≤ 60)`
    })
  } finally {
    if (id) {
      // Hard delete exists only here: the probe must not leave residue in a real account.
      try {
        await db.deleteTask(id)
        checks.push({ name: 'cleanup', ok: true, detail: 'probe deleted (no MCP tool can do this)' })
      } catch (error) {
        checks.push({ name: 'cleanup', ok: false, detail: (error as Error).message })
      }
    }
  }

  const failed = checks.filter((c) => !c.ok)
  stdout.write(
    JSON.stringify(
      {
        account: settings.config.email || settings.config.uid,
        agent: settings.agent,
        tag: `#${tag}`,
        today,
        timeZone: settings.timeZone,
        passed: checks.length - failed.length,
        failed: failed.length,
        checks,
      },
      null,
      2,
    ) + '\n',
  )
  if (failed.length) throw new Error(`${failed.length} smoke check(s) failed.`)
}

async function main(): Promise<void> {
  const command = process.argv[2] ?? 'serve'
  switch (command) {
    case 'serve':
      await runServer()
      break
    case 'http':
      await runHttpServer()
      break
    case 'login':
      await login()
      break
    case 'check':
      await check()
      break
    case 'smoke':
      await smoke()
      break
    case '-h':
    case '--help':
    case 'help':
      stdout.write(USAGE)
      break
    default:
      stdout.write(USAGE)
      process.exit(2)
  }
}

main().catch((error) => {
  const message = error instanceof Error ? error.message : String(error)
  process.stderr.write(`northstar-mcp: ${message}\n`)
  process.exit(1)
})

import { existsSync, readFileSync } from 'node:fs'
import { chmod, mkdir, readFile, writeFile } from 'node:fs/promises'
import { homedir } from 'node:os'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { systemZone } from './dates.js'

/** What `northstar-mcp login` writes. Only the refresh token is secret. */
export interface StoredConfig {
  apiKey?: string
  projectId?: string
  uid: string
  email?: string
  /** Long-lived Firebase refresh token; exchanged for short-lived ID tokens. Never the password. */
  refreshToken: string
}

export interface Config {
  apiKey: string
  projectId: string
  uid: string
  email: string
  refreshToken: string
}

export function configPath(): string {
  return process.env.NORTHSTAR_MCP_CONFIG?.trim() || join(homedir(), '.config', 'northstar-mcp', 'config.json')
}

export function repoRoot(): string {
  return process.env.NORTHSTAR_REPO_ROOT?.trim() || resolve(dirname(fileURLToPath(import.meta.url)), '..', '..')
}

export async function loadStoredConfig(): Promise<StoredConfig> {
  const path = configPath()
  let raw: string
  try {
    raw = await readFile(path, 'utf8')
  } catch {
    throw new Error(`No Northstar login found at ${path}. Run \`northstar-mcp login\` first.`)
  }
  let parsed: Partial<StoredConfig>
  try {
    parsed = JSON.parse(raw) as Partial<StoredConfig>
  } catch {
    throw new Error(`${path} is not valid JSON. Run \`northstar-mcp login\` again.`)
  }
  if (!parsed.refreshToken || !parsed.uid) {
    throw new Error(`${path} is incomplete (missing uid or refreshToken). Run \`northstar-mcp login\` again.`)
  }
  return {
    apiKey: parsed.apiKey,
    projectId: parsed.projectId,
    uid: parsed.uid,
    email: parsed.email,
    refreshToken: parsed.refreshToken,
  }
}

export async function saveConfig(config: StoredConfig): Promise<void> {
  const path = configPath()
  await mkdir(dirname(path), { recursive: true, mode: 0o700 })
  await writeFile(path, JSON.stringify(config, null, 2) + '\n', { mode: 0o600 })
  await chmod(path, 0o600)
}

/** The agent name used in activity entries, e.g. "claude". */
export function agentName(): string {
  return (process.env.NORTHSTAR_AGENT ?? 'claude').trim().toLowerCase() || 'claude'
}

/** The ordinary task tag that opts a task in to this agent, e.g. "claude". */
export function agentTag(): string {
  return (process.env.NORTHSTAR_TAG ?? agentName()).trim().replace(/^#/, '').toLowerCase() || 'claude'
}

export function timeZone(): string {
  return process.env.NORTHSTAR_TZ?.trim() || systemZone()
}

interface Discovery {
  apiKey?: string
  projectId?: string
}

/** The Firebase web key + project id the Android app already ships with. */
export function discoverFirebase(): Discovery {
  const root = repoRoot()
  const out: Discovery = {}

  const services = join(root, 'android', 'app', 'google-services.json')
  if (existsSync(services)) {
    try {
      const json = JSON.parse(readFileSync(services, 'utf8')) as {
        project_info?: { project_id?: string }
        client?: { api_key?: { current_key?: string }[] }[]
      }
      out.projectId = json.project_info?.project_id
      out.apiKey = json.client?.[0]?.api_key?.[0]?.current_key
    } catch {
      // A malformed file is not fatal: the caller can set the key explicitly.
    }
  }

  if (!out.apiKey) {
    const local = join(root, 'android', 'local.properties')
    if (existsSync(local)) {
      const text = readFileSync(local, 'utf8')
      const key = /^FIREBASE_API_KEY=(.+)$/m.exec(text)?.[1]?.trim().replace(/^["']|["']$/g, '')
      if (key) out.apiKey = key
    }
  }
  return out
}

/** Loads the login and fills in the non-secret bits from env or the Android config. */
export async function loadConfig(): Promise<Config> {
  const stored = await loadStoredConfig()
  const discovered = discoverFirebase()
  const apiKey = process.env.NORTHSTAR_API_KEY?.trim() || stored.apiKey || discovered.apiKey
  const projectId = process.env.NORTHSTAR_PROJECT_ID?.trim() || stored.projectId || discovered.projectId
  if (!apiKey) {
    throw new Error(
      'No Firebase API key. Set NORTHSTAR_API_KEY, or run from a checkout with android/app/google-services.json.',
    )
  }
  if (!projectId) {
    throw new Error(
      'No Firebase project id. Set NORTHSTAR_PROJECT_ID, or run from a checkout with android/app/google-services.json.',
    )
  }
  return { apiKey, projectId, uid: stored.uid, email: stored.email ?? '', refreshToken: stored.refreshToken }
}

/** Everything a running server needs: the login, the agent identity and the calendar zone. */
export interface Settings {
  config: Config
  agent: string
  tag: string
  timeZone: string
}

export async function loadSettings(): Promise<Settings> {
  return { config: await loadConfig(), agent: agentName(), tag: agentTag(), timeZone: timeZone() }
}

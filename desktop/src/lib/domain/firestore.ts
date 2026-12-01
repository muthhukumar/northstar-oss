/**
 * Minimal Firestore REST client. No firebase-admin and no service account: it signs in as the
 * user, so firestore.rules applies exactly as it does to the phone.
 */

export type FValue =
  | { nullValue: null }
  | { stringValue: string }
  | { booleanValue: boolean }
  | { integerValue: string }
  | { doubleValue: number }
  | { timestampValue: string }
  | { bytesValue: string }
  | { mapValue: { fields?: Fields } }
  | { arrayValue: { values?: FValue[] } }

export type Fields = Record<string, FValue>

export interface Doc {
  id: string
  fields: Fields
}

export interface Transform {
  fieldPath: string
  appendMissingElements?: { values: FValue[] }
}

export type Collection = 'tasks' | 'projects' | 'areas' | 'filters' | 'files'

export interface Write {
  id: string
  /** Defaults to `tasks`. */
  collection?: Collection
  /** Delete the document instead of writing it. */
  delete?: boolean
  fields?: Fields
  mask?: string[]
  transforms?: Transform[]
  /** true = the doc must exist, false = it must not. Omit for no precondition. */
  exists?: boolean
}

export interface Db {
  listTasks(): Promise<Doc[]>
  listCollection(name: 'areas' | 'projects' | 'filters'): Promise<Doc[]>
  getTask(id: string): Promise<Doc>
  commit(writes: Write[]): Promise<void>
  deleteTask(id: string): Promise<void>
}

export const fv = {
  str: (s: string): FValue => ({ stringValue: s }),
  optStr: (s: string | null | undefined): FValue => (s == null ? { nullValue: null } : { stringValue: s }),
  int: (n: number): FValue => ({ integerValue: String(Math.trunc(n)) }),
  dbl: (n: number): FValue => ({ doubleValue: n }),
  bool: (b: boolean): FValue => ({ booleanValue: b }),
  ts: (iso: string): FValue => ({ timestampValue: iso }),
  optTs: (iso: string | null | undefined): FValue => (iso == null ? { nullValue: null } : { timestampValue: iso }),
  nul: (): FValue => ({ nullValue: null }),
  arr: (values: FValue[]): FValue => ({ arrayValue: { values } }),
  map: (fields: Fields): FValue => ({ mapValue: { fields } }),
  strArr: (values: string[]): FValue => ({ arrayValue: { values: values.map((v) => ({ stringValue: v })) } }),
}

export function val(value: FValue | undefined): unknown {
  if (!value) return null
  if ('nullValue' in value) return null
  if ('stringValue' in value) return value.stringValue
  if ('booleanValue' in value) return value.booleanValue
  if ('integerValue' in value) return Number(value.integerValue)
  if ('doubleValue' in value) return Number(value.doubleValue)
  if ('timestampValue' in value) return value.timestampValue
  if ('bytesValue' in value) return value.bytesValue
  if ('mapValue' in value) return readFields(value.mapValue.fields)
  if ('arrayValue' in value) return (value.arrayValue.values ?? []).map(val)
  return null
}

export function readFields(fields: Fields | undefined): Record<string, unknown> | null {
  if (!fields) return null
  const out: Record<string, unknown> = {}
  for (const [key, value] of Object.entries(fields)) out[key] = val(value)
  return out
}

export class FirestoreError extends Error {
  constructor(message: string, readonly status?: number) {
    super(message)
    this.name = 'FirestoreError'
  }
}

export class NotFoundError extends FirestoreError {
  constructor(message: string) {
    super(message, 404)
    this.name = 'NotFoundError'
  }
}

export class AuthError extends FirestoreError {
  constructor(message: string) {
    super(message, 401)
    this.name = 'AuthError'
  }
}

export interface Credentials {
  apiKey: string
  projectId: string
  uid: string
  refreshToken: string
}

export interface Session {
  idToken: string
  refreshToken: string
  localId: string
  email: string
}

/** Firebase Identity Toolkit sign-in with email + password. Returns the refresh token. */
export async function signInWithPassword(
  apiKey: string,
  email: string,
  password: string,
  fetchImpl: typeof fetch = (input, init) => fetch(input, init),
): Promise<Session> {
  const res = await fetchImpl(
    `https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=${encodeURIComponent(apiKey)}`,
    {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ email, password, returnSecureToken: true }),
    },
  )
  const body = (await res.json().catch(() => ({}))) as {
    idToken?: string
    refreshToken?: string
    localId?: string
    email?: string
    error?: { message?: string }
  }
  if (!res.ok || !body.idToken || !body.refreshToken || !body.localId) {
    const reason = body.error?.message ?? String(res.status)
    if (reason === 'EMAIL_NOT_FOUND' || reason === 'INVALID_PASSWORD' || reason === 'INVALID_LOGIN_CREDENTIALS') {
      throw new AuthError('Email or password is wrong.')
    }
    throw new AuthError(`Firebase sign-in failed (${reason}).`)
  }
  return {
    idToken: body.idToken,
    refreshToken: body.refreshToken,
    localId: body.localId,
    email: body.email ?? email,
  }
}

async function identity<T>(apiKey: string, method: string, body: unknown, fetchImpl: typeof fetch = (i, n) => fetch(i, n)): Promise<T> {
  const res = await fetchImpl(`https://identitytoolkit.googleapis.com/v1/accounts:${method}?key=${encodeURIComponent(apiKey)}`, {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify(body),
  })
  const json = (await res.json().catch(() => ({}))) as T & { error?: { message?: string } }
  if (!res.ok) throw new AuthError(friendlyAuth(json.error?.message ?? String(res.status)))
  return json
}

export function friendlyAuth(code: string): string {
  const c = code.split(' ')[0]
  switch (c) {
    case 'EMAIL_EXISTS': return 'An account with this email already exists. Sign in instead.'
    case 'EMAIL_NOT_FOUND':
    case 'INVALID_PASSWORD':
    case 'INVALID_LOGIN_CREDENTIALS': return 'Email or password is wrong.'
    case 'INVALID_EMAIL': return 'That email address doesn’t look right.'
    case 'WEAK_PASSWORD': return 'Use a password of at least 6 characters.'
    case 'TOO_MANY_ATTEMPTS_TRY_LATER': return 'Too many attempts. Try again in a few minutes.'
    case 'USER_DISABLED': return 'This account is disabled.'
    default: return `Sign-in failed (${code}).`
  }
}

/** Creates an account. Returns the same session shape as sign-in. */
export async function signUp(apiKey: string, email: string, password: string): Promise<Session> {
  const r = await identity<{ idToken: string; refreshToken: string; localId: string; email: string }>(apiKey, 'signUp', { email, password, returnSecureToken: true })
  return { idToken: r.idToken, refreshToken: r.refreshToken, localId: r.localId, email: r.email ?? email }
}

export async function sendPasswordReset(apiKey: string, email: string): Promise<void> {
  await identity(apiKey, 'sendOobCode', { requestType: 'PASSWORD_RESET', email })
}

export async function sendVerifyEmail(apiKey: string, idToken: string): Promise<void> {
  await identity(apiKey, 'sendOobCode', { requestType: 'VERIFY_EMAIL', idToken })
}

export async function emailVerified(apiKey: string, idToken: string): Promise<boolean> {
  const r = await identity<{ users?: { emailVerified?: boolean }[] }>(apiKey, 'lookup', { idToken })
  return r.users?.[0]?.emailVerified === true
}

export class FirestoreClient implements Db {
  private idToken: string | null = null
  private expiresAt = 0

  constructor(
    private readonly config: Credentials,
    private readonly fetchImpl: typeof fetch = (input, init) => fetch(input, init),
  ) {}

  private get base(): string {
    return `https://firestore.googleapis.com/v1/projects/${this.config.projectId}/databases/(default)/documents`
  }

  private get tasksPath(): string {
    return `users/${this.config.uid}/tasks`
  }

  /** Exchanges the stored refresh token for a short-lived ID token. */
  private async token(): Promise<string> {
    if (this.idToken && Date.now() < this.expiresAt - 60_000) return this.idToken
    const res = await this.fetchImpl(
      `https://securetoken.googleapis.com/v1/token?key=${encodeURIComponent(this.config.apiKey)}`,
      {
        method: 'POST',
        headers: { 'content-type': 'application/x-www-form-urlencoded' },
        body: new URLSearchParams({
          grant_type: 'refresh_token',
          refresh_token: this.config.refreshToken,
        }),
      },
    )
    const body = (await res.json().catch(() => ({}))) as {
      id_token?: string
      expires_in?: string
      error?: { message?: string }
    }
    if (!res.ok || !body.id_token) {
      const why = body.error?.message ?? String(res.status)
      throw new AuthError(
        `Northstar sign-in expired or was revoked (${why}). Run \`northstar-mcp login\` again.`,
      )
    }
    this.idToken = body.id_token
    this.expiresAt = Date.now() + Number(body.expires_in ?? 3600) * 1000
    return this.idToken
  }

  private async request<T>(path: string, init: RequestInit = {}): Promise<T> {
    const res = await this.fetchImpl(path.startsWith('https://') ? path : `${this.base}/${path}`, {
      ...init,
      headers: {
        ...(init.headers ?? {}),
        authorization: `Bearer ${await this.token()}`,
        'content-type': 'application/json',
      },
    })
    const text = await res.text()
    let body: unknown = {}
    try {
      body = text ? JSON.parse(text) : {}
    } catch {
      body = {}
    }
    if (!res.ok) {
      const message =
        (body as { error?: { message?: string } })?.error?.message ?? res.statusText ?? 'request failed'
      if (res.status === 401) {
        throw new AuthError('Northstar sign-in expired. Run `northstar-mcp login` again.')
      }
      if (res.status === 403) throw new FirestoreError(`Firestore refused access: ${message}`, 403)
      if (res.status === 404) throw new NotFoundError(message)
      throw new FirestoreError(`Firestore error ${res.status}: ${message}`, res.status)
    }
    return body as T
  }

  private async list(path: string): Promise<Doc[]> {
    const docs: Doc[] = []
    let pageToken: string | undefined
    do {
      const q = new URLSearchParams({ pageSize: '300' })
      if (pageToken) q.set('pageToken', pageToken)
      const page = await this.request<{ documents?: { name: string; fields?: Fields }[]; nextPageToken?: string }>(
        `${path}?${q.toString()}`,
      )
      for (const doc of page.documents ?? []) {
        docs.push({ id: doc.name.slice(doc.name.lastIndexOf('/') + 1), fields: doc.fields ?? {} })
      }
      pageToken = page.nextPageToken
    } while (pageToken)
    return docs
  }

  async listTasks(): Promise<Doc[]> {
    return this.list(this.tasksPath)
  }

  async listCollection(name: 'areas' | 'projects' | 'filters'): Promise<Doc[]> {
    return this.list(`users/${this.config.uid}/${name}`)
  }

  /**
   * Tasks whose `updatedAt` is after [since]. Firestore bills one read per returned document
   * (one minimum per query), so a quiet poll costs 1 read instead of the whole collection.
   * Every writer (phone, MCP, Mac) bumps `updatedAt` on each change; hard deletes are not
   * visible here, the periodic full sync picks those up.
   */
  async tasksChangedSince(since: string): Promise<Doc[]> {
    const rows = await this.request<{ document?: { name: string; fields?: Fields } }[]>(
      `users/${this.config.uid}:runQuery`,
      {
        method: 'POST',
        body: JSON.stringify({
          structuredQuery: {
            from: [{ collectionId: 'tasks' }],
            where: {
              fieldFilter: { field: { fieldPath: 'updatedAt' }, op: 'GREATER_THAN', value: { timestampValue: since } },
            },
          },
        }),
      },
    )
    return (Array.isArray(rows) ? rows : [])
      .filter((r) => r.document)
      .map((r) => ({ id: r.document!.name.slice(r.document!.name.lastIndexOf('/') + 1), fields: r.document!.fields ?? {} }))
  }

  async getTask(id: string): Promise<Doc> {
    const doc = await this.request<{ name: string; fields?: Fields }>(`${this.tasksPath}/${id}`)
    return { id: doc.name.slice(doc.name.lastIndexOf('/') + 1), fields: doc.fields ?? {} }
  }

  async commit(writes: Write[]): Promise<void> {
    if (!writes.length) return
    const name = (collection: Collection, id: string) =>
      `projects/${this.config.projectId}/databases/(default)/documents/users/${this.config.uid}/${collection}/${id}`
    // Firestore allows 500 writes per commit; stay below it.
    for (let i = 0; i < writes.length; i += 450) {
      const chunk = writes.slice(i, i + 450)
      await this.request(`${this.base.slice(0, this.base.length - '/documents'.length)}/documents:commit`, {
        method: 'POST',
        body: JSON.stringify({
          writes: chunk.map((w) => w.delete ? { delete: name(w.collection ?? 'tasks', w.id) } : ({
            update: { name: name(w.collection ?? 'tasks', w.id), fields: w.fields ?? {} },
            ...(w.mask ? { updateMask: { fieldPaths: w.mask } } : {}),
            ...(w.transforms?.length ? { updateTransforms: w.transforms } : {}),
            ...(w.exists !== undefined ? { currentDocument: { exists: w.exists } } : {}),
          })),
        }),
      })
    }
  }

  async deleteTask(id: string): Promise<void> {
    await this.request(`${this.tasksPath}/${id}`, { method: 'DELETE' })
  }

  /** One document of any of the user's collections, or null when it doesn't exist. */
  async getDoc(collection: Collection, id: string): Promise<Fields | null> {
    try {
      const doc = await this.request<{ fields?: Fields }>(`users/${this.config.uid}/${collection}/${id}`)
      return doc.fields ?? {}
    } catch (e) {
      if (e instanceof NotFoundError) return null
      throw e
    }
  }

  /** A fresh ID token, for account calls (verification email, lookup). */
  async idTokenNow(): Promise<string> {
    return this.token()
  }
}

import { invoke } from '@tauri-apps/api/core'
import { signInWithPassword, signUp as fbSignUp, sendVerifyEmail, type Credentials } from './domain/firestore.js'

export interface Session extends Credentials {
  email: string
}

const inTauri = () => typeof window !== 'undefined' && '__TAURI_INTERNALS__' in window

export async function loadSession(): Promise<Session | null> {
  try {
    const raw = inTauri() ? await invoke<string | null>('load_session') : localStorage.getItem('ns.session')
    if (!raw) return null
    const s = JSON.parse(raw) as Partial<Session>
    if (!s.refreshToken || !s.uid) return null
    return {
      apiKey: s.apiKey || __FIREBASE__.apiKey,
      projectId: s.projectId || __FIREBASE__.projectId,
      uid: s.uid,
      refreshToken: s.refreshToken,
      email: s.email ?? '',
    }
  } catch {
    return null
  }
}

export async function saveSession(s: Session): Promise<void> {
  const json = JSON.stringify(s)
  if (inTauri()) await invoke('save_session', { json })
  else localStorage.setItem('ns.session', json)
}

export async function clearSession(): Promise<void> {
  if (inTauri()) await invoke('clear_session')
  else localStorage.removeItem('ns.session')
}

/** The account `northstar-mcp login` signed into on this Mac, if any. */
export async function mcpLogin(): Promise<Session | null> {
  if (!inTauri()) return null
  try {
    const raw = await invoke<string | null>('mcp_login')
    if (!raw) return null
    const c = JSON.parse(raw) as Partial<Session>
    if (!c.refreshToken || !c.uid) return null
    return {
      apiKey: c.apiKey || __FIREBASE__.apiKey,
      projectId: c.projectId || __FIREBASE__.projectId,
      uid: c.uid,
      refreshToken: c.refreshToken,
      email: c.email ?? '',
    }
  } catch {
    return null
  }
}

export async function signIn(email: string, password: string): Promise<Session> {
  const res = await signInWithPassword(__FIREBASE__.apiKey, email.trim(), password)
  return {
    apiKey: __FIREBASE__.apiKey,
    projectId: __FIREBASE__.projectId,
    uid: res.localId,
    refreshToken: res.refreshToken,
    email: res.email,
  }
}

/** Creates an account and sends the verification email (like the phone). */
export async function createAccount(email: string, password: string): Promise<Session> {
  const res = await fbSignUp(__FIREBASE__.apiKey, email.trim(), password)
  await sendVerifyEmail(__FIREBASE__.apiKey, res.idToken).catch(() => {})
  return { apiKey: __FIREBASE__.apiKey, projectId: __FIREBASE__.projectId, uid: res.localId, refreshToken: res.refreshToken, email: res.email }
}

<script lang="ts">
  import { onMount } from 'svelte'
  import { app } from './state.svelte.js'
  import { createAccount, mcpLogin, saveSession, signIn, type Session } from './session.js'
  import { sendPasswordReset } from './domain/firestore.js'
  import Icon from './Icon.svelte'

  let email = $state('')
  let password = $state('')
  let busy = $state(false)
  let error = $state<string | null>(app.authError)
  let existing = $state<Session | null>(null)
  let mode = $state<'in' | 'up' | 'reset'>('in')
  let note = $state<string | null>(null)

  onMount(async () => {
    existing = await mcpLogin()
  })

  async function use(session: Session) {
    busy = true
    error = null
    try {
      await saveSession(session)
      await app.start(session)
      if (!app.session) error = app.authError ?? 'Sign-in failed.'
    } catch (e) {
      error = e instanceof Error ? e.message : String(e)
    } finally {
      busy = false
    }
  }

  async function submit(e: SubmitEvent) {
    e.preventDefault()
    if (!email || (mode !== 'reset' && !password)) return
    busy = true
    error = null
    note = null
    try {
      if (mode === 'reset') {
        await sendPasswordReset(__FIREBASE__.apiKey, email.trim())
        note = `Check ${email.trim()} for a link to set a new password.`
        mode = 'in'
        busy = false
        return
      }
      const s = mode === 'up' ? await createAccount(email, password) : await signIn(email, password)
      if (mode === 'up') app.flash(`Account created. We sent a verification link to ${s.email}.`)
      password = ''
      await use(s)
    } catch (err) {
      error = err instanceof Error ? err.message : String(err)
      busy = false
    }
  }
</script>

<div class="login" data-tauri-drag-region>
  <div class="card">
    <Icon name="star" size={34} />
    <h1>Northstar</h1>
    <p class="lede">Sign in with the account you use on your phone. Your tasks sync both ways.</p>

    {#if existing}
      <button class="btn gold wide" disabled={busy} onclick={() => existing && use(existing)}>
        Continue as {existing.email || 'your Northstar account'}
      </button>
      <p class="or">signed in already through northstar-mcp on this Mac</p>
      <div class="rule"><span>or</span></div>
    {/if}

    <form onsubmit={submit}>
      <input class="field" type="email" placeholder="Email" autocomplete="username" bind:value={email} />
      {#if mode !== 'reset'}
        <input class="field" type="password" placeholder={mode === 'up' ? 'Password (6+ characters)' : 'Password'} autocomplete={mode === 'up' ? 'new-password' : 'current-password'} bind:value={password} />
      {/if}
      <button class="btn {existing ? '' : 'gold'} wide" type="submit" disabled={busy || !email || (mode !== 'reset' && !password)}>
        {busy ? 'One moment…' : mode === 'up' ? 'Create account' : mode === 'reset' ? 'Send reset link' : 'Sign in'}
      </button>
    </form>
    <div class="links">
      {#if mode === 'in'}
        <button onclick={() => { mode = 'up'; error = null }}>Create an account</button>
        <button onclick={() => { mode = 'reset'; error = null }}>Forgot password?</button>
      {:else}
        <button onclick={() => { mode = 'in'; error = null }}>Back to sign in</button>
      {/if}
    </div>
    {#if error}<p class="err">{error}</p>{/if}
    {#if note}<p class="ok">{note}</p>{/if}
    <p class="fine">Only a sign-in token is kept on this Mac, never your password.</p>
  </div>
</div>

<style>
  .login { height: 100%; display: grid; place-items: center; padding: 24px; }
  .card { width: 340px; display: flex; flex-direction: column; align-items: center; gap: 12px; text-align: center; color: var(--ns-accent); }
  h1 { margin: 4px 0 0; font: 600 28px/34px var(--ns-font-sans); letter-spacing: -.5px; color: var(--ns-text); }
  .lede { margin: 0 0 10px; color: var(--ns-text-secondary); font-size: 14px; line-height: 21px; }
  form { width: 100%; display: flex; flex-direction: column; gap: 8px; }
  .field { width: 100%; height: 38px; font-size: 14px; }
  .wide { width: 100%; height: 38px; justify-content: center; }
  .btn:disabled { opacity: .5; cursor: default; }
  .or { margin: -4px 0 0; font-size: 11px; color: var(--ns-text-tertiary); }
  .rule { width: 100%; display: flex; align-items: center; gap: 10px; color: var(--ns-text-disabled); font-size: 11px; }
  .rule::before, .rule::after { content: ''; flex: 1; height: 1px; background: var(--ns-line); }
  .links { display: flex; gap: 16px; font-size: 12px; }
  .links button { color: var(--ns-text-tertiary); }
  .links button:hover { color: var(--ns-text); }
  .ok { margin: 0; font-size: 13px; color: var(--ns-text-secondary); }
  .err { margin: 0; font-size: 13px; color: var(--ns-danger); }
  .fine { margin: 8px 0 0; font-size: 11px; color: var(--ns-text-disabled); }
</style>

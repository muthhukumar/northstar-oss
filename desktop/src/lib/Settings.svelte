<script lang="ts">
  import { invoke } from '@tauri-apps/api/core'
  import { app, type Settings } from './state.svelte.js'
  import { exportCsv, exportJson, exportMarkdown, plan as planImport, ImportError, type Plan } from './domain/transfer.js'
  import { newId } from './domain/model.js'
  import { sendPasswordReset } from './domain/firestore.js'
  import Icon from './Icon.svelte'

  const s = $derived(app.settings)
  const set = (patch: Partial<Settings>) => app.setSettings(patch)
  const DAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']
  let preview = $state<Plan | null>(null)
  let importErr = $state<string | null>(null)
  let fileInput = $state<HTMLInputElement | null>(null)
  let version = $state('')
  $effect(() => {
    if ('__TAURI_INTERNALS__' in window) import('@tauri-apps/api/app').then((m) => m.getVersion()).then((v) => (version = v)).catch(() => {})
  })

  const data = () => ({ tasks: app.tasks, areas: app.areas, projects: app.projects, filters: app.filters })
  async function download(name: string, contents: string) {
    if ('__TAURI_INTERNALS__' in window) {
      const path = await invoke<string>('save_download', { name, contents })
      app.flash(`Saved to ${path.replace(/^.*\/Downloads\//, 'Downloads/')}`)
    } else {
      const a = document.createElement('a')
      a.href = URL.createObjectURL(new Blob([contents]))
      a.download = name
      a.click()
    }
  }
  const stamp = () => app.today
  async function pick(e: Event) {
    const f = (e.target as HTMLInputElement).files?.[0]
    ;(e.target as HTMLInputElement).value = ''
    if (!f) return
    importErr = null
    try {
      preview = planImport(await f.text(), f.name, data(), app.today, new Date().toISOString(), newId)
    } catch (err) {
      importErr = err instanceof ImportError || err instanceof Error ? err.message : String(err)
    }
  }
  async function confirmImport() {
    const p = preview
    preview = null
    if (p) await app.applyImport(p)
  }
  async function reset() {
    if (!app.session?.email) return
    try {
      await sendPasswordReset(app.session.apiKey, app.session.email)
      app.flash(`Password reset link sent to ${app.session.email}`)
    } catch (e) {
      app.flash(e instanceof Error ? e.message : String(e))
    }
  }
  async function testNotification() {
    if (!('__TAURI_INTERNALS__' in window)) return
    const n = await import('@tauri-apps/plugin-notification')
    let ok = await n.isPermissionGranted()
    if (!ok) ok = (await n.requestPermission()) === 'granted'
    if (ok) n.sendNotification({ title: 'Northstar', body: 'Reminders will look like this.' })
    else app.flash('Notifications are off for Northstar in System Settings › Notifications.')
  }
</script>

<div class="st scroll">
  <header data-tauri-drag-region><h1>Settings</h1></header>
  <div class="grid">
    <section class="card">
      <h2>Look</h2>
      <div class="row"><span>Theme</span>
        <div class="seg">{#each [['system', 'System'], ['night', 'Night'], ['daylight', 'Daylight']] as [k, l] (k)}<button class:on={s.theme === k} onclick={() => set({ theme: k as Settings['theme'] })}>{l}</button>{/each}</div>
      </div>
      <div class="row"><span>Density</span>
        <div class="seg">{#each [['comfortable', 'Comfortable'], ['compact', 'Compact']] as [k, l] (k)}<button class:on={s.density === k} onclick={() => set({ density: k as Settings['density'] })}>{l}</button>{/each}</div>
      </div>
      <label class="row"><span>Sparkle when completing<em>A small burst on the checkbox</em></span><input type="checkbox" class="sw" checked={s.sparkle} onchange={(e) => set({ sparkle: (e.target as HTMLInputElement).checked })} /></label>
      <label class="row"><span>Reduce motion</span><input type="checkbox" class="sw" checked={s.reduceMotion} onchange={(e) => set({ reduceMotion: (e.target as HTMLInputElement).checked })} /></label>
    </section>

    <section class="card">
      <h2>Days</h2>
      <label class="row"><span>Evening starts<em>A time after this makes a task “This evening”</em></span><input type="time" value={s.eveningStarts} onchange={(e) => set({ eveningStarts: (e.target as HTMLInputElement).value || '18:00' })} /></label>
      <label class="row"><span>Default reminder time<em>For reminders on tasks without a time</em></span><input type="time" value={s.defaultReminderTime} onchange={(e) => set({ defaultReminderTime: (e.target as HTMLInputElement).value || '09:00' })} /></label>
      <div class="row"><span>Week starts on</span>
        <div class="seg">{#each [[1, 'Monday'], [7, 'Sunday'], [6, 'Saturday']] as [k, l] (k)}<button class:on={s.weekStart === k} onclick={() => set({ weekStart: k as Settings['weekStart'] })}>{l}</button>{/each}</div>
      </div>
      <div class="row"><span>Rest days<em>They don’t break your streak</em></span>
        <div class="days">{#each DAYS as d, i (d)}<button class:on={s.restDays.includes(i + 1)} onclick={() => set({ restDays: s.restDays.includes(i + 1) ? s.restDays.filter((x) => x !== i + 1) : [...s.restDays, i + 1] })}>{d.slice(0, 2)}</button>{/each}</div>
      </div>
      <label class="row"><span>Move overdue to today<em>Each morning, From earlier rolls into Today</em></span><input type="checkbox" class="sw" checked={s.autoRollover} onchange={(e) => set({ autoRollover: (e.target as HTMLInputElement).checked })} /></label>
    </section>

    <section class="card">
      <h2>Notifications</h2>
      <label class="row"><span>Morning planning<em>A nudge to plan the day</em></span>
        <span class="inl"><input type="checkbox" class="sw" checked={!!s.planningTime} onchange={(e) => set({ planningTime: (e.target as HTMLInputElement).checked ? '08:00' : null })} />
        {#if s.planningTime}<input type="time" value={s.planningTime} onchange={(e) => set({ planningTime: (e.target as HTMLInputElement).value || '08:00' })} />{/if}</span>
      </label>
      <div class="row"><span>Reminders<em>Shown while Northstar is open or hidden (⌘W keeps it running)</em></span><button class="btn ghost" onclick={testNotification}><Icon name="bell" size={14} />Test</button></div>
    </section>

    <section class="card">
      <h2>Your data</h2>
      <div class="row"><span>Export<em>Saved to Downloads</em></span>
        <span class="inl">
          <button class="btn ghost" onclick={() => download(`northstar-${stamp()}.json`, exportJson(data(), new Date().toISOString()))}>JSON</button>
          <button class="btn ghost" onclick={() => download(`northstar-${stamp()}.csv`, exportCsv(data(), app.zone))}>CSV</button>
          <button class="btn ghost" onclick={() => download(`northstar-${stamp()}.md`, exportMarkdown(data(), app.today))}>Markdown</button>
        </span>
      </div>
      <div class="row"><span>Import<em>Northstar backup or CSV, Todoist, TickTick, or a text list</em></span><button class="btn ghost" onclick={() => fileInput?.click()}><Icon name="upload" size={14} />Choose file…</button></div>
      <input bind:this={fileInput} type="file" accept=".json,.csv,.txt,.md,text/*" hidden onchange={pick} />
      {#if importErr}<p class="err">{importErr}</p>{/if}
      {#if preview}
        <div class="prev">
          <b>{preview.source}</b>
          <span>{preview.tasks.length} tasks{preview.projects.length ? ` · ${preview.projects.length} projects` : ''}{preview.areas.length ? ` · ${preview.areas.length} areas` : ''}{preview.filters.length ? ` · ${preview.filters.length} filters` : ''}{preview.skipped ? ` · ${preview.skipped} skipped` : ''}</span>
          <ul>{#each preview.tasks.slice(0, 6) as t (t.id)}<li>{t.title}</li>{/each}</ul>
          <div class="inl"><button class="btn ghost" onclick={() => (preview = null)}>Cancel</button><button class="btn gold" disabled={!preview.tasks.length} onclick={confirmImport}>Import {preview.tasks.length}</button></div>
        </div>
      {/if}
    </section>

    <section class="card">
      <h2>Account</h2>
      <div class="row"><span>{app.session?.email || 'Signed in'}<em>Synced with your phone through Firebase</em></span><button class="btn ghost" onclick={reset}>Reset password</button></div>
      <div class="row"><span>Sync<em>{app.offline ? 'Offline — changes retry' : app.error ? app.error : 'Checks for changes every 15 seconds while in front, and right away when you switch back'}</em></span><button class="btn ghost" onclick={() => app.sync(true)}><Icon name="refresh" size={14} />Sync now</button></div>
      <div class="row"><span>Sign out of this Mac</span><button class="btn ghost danger" onclick={() => app.signOut()}>Sign out</button></div>
    </section>

    <section class="card">
      <h2>Keyboard</h2>
      <div class="keys">
        <span><kbd>N</kbd> New task</span><span><kbd>⌘K</kbd> Search & go</span><span><kbd>⌘F</kbd> Full search</span><span><kbd>⌘1–7</kbd> Views</span>
        <span><kbd>↑↓</kbd> Move · <kbd>⇧↑↓</kbd> select</span><span><kbd>⌘A</kbd> Select all</span><span><kbd>Space</kbd> Complete</span><span><kbd>T E M S</kbd> When</span>
        <span><kbd>D</kbd> Pick date</span><span><kbd>⇧M</kbd> Move to…</span><span><kbd>1–4</kbd> Priority</span><span><kbd>.</kbd> North star</span>
        <span><kbd>⌘D</kbd> Duplicate</span><span><kbd>⌘⌫</kbd> Delete</span><span><kbd>⌘Z</kbd> Undo</span><span><kbd>⌘\</kbd> Sidebar</span>
      </div>
      <p class="muted">Northstar {version ? `${version} ` : ''}for Mac</p>
    </section>
  </div>
</div>

<style>
  .st { height: 100%; padding: 8px 28px 40px; }
  header { min-height: 48px; padding-top: 8px; }
  h1 { margin: 0; font: 600 26px/32px var(--ns-font-sans); letter-spacing: -.5px; }
  .grid { columns: 440px; column-gap: 14px; }
  .card { break-inside: avoid; margin-bottom: 14px; padding: 6px 18px 12px; border-radius: 16px; background: var(--ns-surface); box-shadow: inset 0 0 0 1px var(--ns-line-subtle); }
  h2 { margin: 12px 0 4px; font: 600 11px/14px var(--ns-font-sans); letter-spacing: .7px; text-transform: uppercase; color: var(--ns-text-tertiary); }
  .row { display: flex; align-items: center; justify-content: space-between; gap: 16px; min-height: 48px; padding: 6px 0; border-bottom: 1px solid var(--ns-line-subtle); font-size: 14px; }
  .row:last-child { border-bottom: 0; }
  .row > span:first-child { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
  em { font-style: normal; font-size: 12px; color: var(--ns-text-tertiary); }
  .seg { display: flex; padding: 3px; border-radius: 10px; background: var(--ns-canvas); box-shadow: var(--ns-elev-1); flex: none; }
  .seg button { height: 26px; padding: 0 10px; border-radius: 7px; font-size: 12px; color: var(--ns-text-tertiary); }
  .seg button.on { background: var(--ns-raised); color: var(--ns-text); }
  input[type='time'] { height: 30px; border: 0; border-radius: 8px; padding: 0 8px; background: var(--ns-canvas); box-shadow: var(--ns-elev-1); color: var(--ns-text); color-scheme: inherit; }
  .sw { appearance: none; width: 36px; height: 22px; border-radius: 11px; background: var(--ns-line-strong); position: relative; cursor: pointer; flex: none; transition: background var(--ns-dur-fast); }
  .sw::after { content: ''; position: absolute; top: 3px; left: 3px; width: 16px; height: 16px; border-radius: 50%; background: #fff; transition: transform var(--ns-dur-fast) var(--ns-ease-standard); }
  .sw:checked { background: var(--ns-accent); }
  .sw:checked::after { transform: translateX(14px); }
  .days { display: flex; gap: 4px; }
  .days button { width: 32px; height: 28px; border-radius: 8px; font-size: 12px; color: var(--ns-text-tertiary); box-shadow: inset 0 0 0 1px var(--ns-line); }
  .days button.on { background: var(--ns-accent-soft); color: var(--ns-accent-ink); box-shadow: inset 0 0 0 1px var(--ns-accent); }
  .inl { display: flex; align-items: center; gap: 6px; }
  .err { color: var(--ns-danger); font-size: 12px; }
  .prev { margin: 8px 0; padding: 12px; border-radius: 12px; background: var(--ns-canvas); display: flex; flex-direction: column; gap: 6px; font-size: 13px; }
  .prev ul { margin: 0; padding-left: 18px; color: var(--ns-text-secondary); }
  .prev .inl { justify-content: flex-end; }
  .keys { display: grid; grid-template-columns: repeat(2, 1fr); gap: 8px 16px; padding: 8px 0; font-size: 12px; color: var(--ns-text-secondary); }
  .keys kbd { margin-right: 4px; }
  .muted { color: var(--ns-text-tertiary); font-size: 12px; margin: 8px 0 0; }
</style>

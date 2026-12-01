<script lang="ts">
  import { onMount } from 'svelte'
  import { app, type View } from './state.svelte.js'
  import { ui } from './ui.svelte.js'
  import { taskMenu } from './actions.js'
  import Sidebar from './Sidebar.svelte'
  import ListView from './ListView.svelte'
  import ContextPane from './ContextPane.svelte'
  import Detail from './Detail.svelte'
  import Capture from './Capture.svelte'
  import Palette from './Palette.svelte'
  import Dialogs from './Dialogs.svelte'
  import Review from './Review.svelte'
  import Weekly from './Weekly.svelte'
  import Plan from './Plan.svelte'
  import Insights from './Insights.svelte'
  import Settings from './Settings.svelte'
  import FilterEdit from './FilterEdit.svelte'
  import Icon from './Icon.svelte'

  const SIDEBAR = 244
  let width = $state(window.innerWidth)
  const sidebar = $derived(app.settings.sidebar)
  const v = $derived(app.view)
  const page = $derived(['review', 'weekly', 'plan', 'insights', 'settings', 'filterEdit'].includes(v.kind))
  const detail = $derived(app.selected)
  // The right pane grows with the window (340–460 px); the list takes the rest.
  const paneW = $derived(Math.round(Math.min(460, Math.max(340, width * 0.27))))
  const room = $derived(width - (sidebar ? SIDEBAR : 0))
  const fits = $derived(room - paneW >= 500)
  const showContext = $derived(!page && !detail && fits && v.kind !== 'search')
  const detailDocked = $derived(!!detail && fits)
  const cols = $derived([sidebar ? `${SIDEBAR}px` : '', 'minmax(0, 1fr)', showContext || detailDocked ? `${paneW}px` : ''].filter(Boolean).join(' '))

  onMount(() => {
    const onFocus = () => void app.sync(false, { returning: true })
    const onVisible = () => document.visibilityState === 'visible' && onFocus()
    window.addEventListener('focus', onFocus)
    document.addEventListener('visibilitychange', onVisible)
    return () => {
      window.removeEventListener('focus', onFocus)
      document.removeEventListener('visibilitychange', onVisible)
    }
  })

  const VIEWS: View[] = [{ kind: 'inbox' }, { kind: 'today' }, { kind: 'upcoming' }, { kind: 'anytime' }, { kind: 'someday' }, { kind: 'logbook' }, { kind: 'trash' }]

  function typing(e: KeyboardEvent) {
    const el = e.target as HTMLElement
    return el.tagName === 'INPUT' || el.tagName === 'TEXTAREA' || el.tagName === 'SELECT' || el.isContentEditable
  }

  function onKey(e: KeyboardEvent) {
    const mod = e.metaKey || e.ctrlKey
    const k = e.key.toLowerCase()
    if (ui.dialog || ui.menu) return
    if (mod && k === 'k') {
      e.preventDefault()
      app.captureOpen = false
      app.paletteOpen = !app.paletteOpen
      return
    }
    if (mod && k === 'n') {
      e.preventDefault()
      app.openCapture()
      return
    }
    if (mod && k === 'f') {
      e.preventDefault()
      app.go({ kind: 'search', q: v.kind === 'search' ? v.q : '' })
      return
    }
    if (mod && /^[1-7]$/.test(e.key)) {
      e.preventDefault()
      app.captureOpen = false
      app.go(VIEWS[Number(e.key) - 1])
      return
    }
    if (mod && e.key === '\\') {
      e.preventDefault()
      app.setSettings({ sidebar: !sidebar })
      return
    }
    if (mod && e.key === ',') {
      e.preventDefault()
      app.go({ kind: 'settings' })
      return
    }
    if (mod && k === 'r') {
      e.preventDefault()
      void app.sync(true)
      return
    }
    if (mod && e.key === '[') {
      e.preventDefault()
      app.back()
      return
    }
    if (app.paletteOpen || app.captureOpen) return
    if (e.key === 'Escape') {
      if (typing(e)) (e.target as HTMLElement).blur()
      else if (app.selection.size) app.selection.clear()
      else if (app.selected) app.select(null)
      else if (page) app.back()
      return
    }
    if (typing(e)) return
    if (mod && k === 'z') {
      e.preventDefault()
      void app.undoLast()
      return
    }
    if (mod && k === 'a') {
      e.preventDefault()
      app.selectedId = null
      for (const t of app.visible) app.selection.add(t.id)
      return
    }
    const ts = app.targets()
    const one = ts.length === 1 ? ts[0] : null
    if (k === 'n' && !mod && !e.shiftKey) {
      e.preventDefault()
      app.openCapture()
    } else if (e.key === 'ArrowDown' || (k === 'j' && !mod)) {
      e.preventDefault()
      app.move(1, e.shiftKey)
    } else if (e.key === 'ArrowUp' || (k === 'k' && !mod)) {
      e.preventDefault()
      app.move(-1, e.shiftKey)
    } else if (e.key === '/') {
      e.preventDefault()
      app.paletteOpen = true
    } else if (!ts.length) {
      return
    } else if (e.key === ' ' || (mod && e.key === 'Enter')) {
      e.preventDefault()
      if (one) void app.toggleComplete(one)
      else void app.bulkComplete(ts)
    } else if ((e.key === 'Backspace' || e.key === 'Delete') && mod) {
      e.preventDefault()
      if (one) void app.trash(one)
      else void app.bulkTrash(ts)
    } else if (mod && k === 'd' && one) {
      e.preventDefault()
      void app.duplicate(one)
    } else if (mod) {
      return
    } else if (k === 't') void app.scheduleMany(ts, 'today')
    else if (k === 'e') void app.scheduleMany(ts, 'evening')
    else if (k === 'm' && e.shiftKey) ui.open({ kind: 'move', ids: ts.map((t) => t.id) })
    else if (k === 'm') void app.scheduleMany(ts, 'tomorrow')
    else if (k === 's') void app.scheduleMany(ts, 'someday')
    else if (k === 'd') ui.open({ kind: 'date', ids: ts.map((t) => t.id) })
    else if (/^[1-4]$/.test(e.key)) void app.bulkEdit(ts, `Priority ${e.key === '4' ? 'cleared' : 'P' + e.key}`, () => ({ priority: Number(e.key) }))
    else if (k === '.' && one) void app.toggleNorthStar(one)
    else if (e.key === 'Enter' && one) app.select(one.id)
  }
</script>

<svelte:window bind:innerWidth={width} onkeydown={onKey} />

<div class="shell" class:nosidebar={!sidebar} style:grid-template-columns={cols}>
  {#if sidebar}<Sidebar />{/if}

  <main class="main">
    <div class="topbar" data-tauri-drag-region>
      {#if !sidebar}<span class="lights"></span>{/if}
      <button class="tb" title="Sidebar  ⌘\" onclick={() => app.setSettings({ sidebar: !sidebar })}><Icon name="sidebar" size={15} /></button>
      {#if app.history.length}<button class="tb" title="Back  ⌘[" onclick={() => app.back()}><Icon name="chl" size={15} /></button>{/if}
      <span class="sp" data-tauri-drag-region></span>
      <span class="sync" class:off={app.offline || app.error} title={app.error ?? (app.offline ? 'Offline — changes will retry' : 'Synced with your phone')}>
        {#if app.syncing}<Icon name="refresh" size={12} class="spin" />{:else}<i></i>{/if}
        {app.offline ? 'Offline' : app.error ? 'Sync error' : app.syncing ? 'Syncing' : 'Synced'}
      </span>
      <button class="new" onclick={() => app.openCapture()} title="New task  N"><Icon name="plus" size={15} />New task</button>
    </div>
    <div class="pane">
      {#if !app.loaded}
        <div class="loading">
          {#if app.error}
            <p>Couldn’t load your tasks.</p>
            <p class="err">{app.error}</p>
            <button class="btn" onclick={() => app.sync(true)}>Try again</button>
          {:else}
            <div class="skel"></div><div class="skel s2"></div><div class="skel s3"></div>
          {/if}
        </div>
      {:else if v.kind === 'review'}
        {#key v.inbox}<Review inbox={v.inbox} />{/key}
      {:else if v.kind === 'weekly'}
        <Weekly />
      {:else if v.kind === 'plan'}
        {#key v.date}<Plan date={v.date} />{/key}
      {:else if v.kind === 'insights'}
        <Insights />
      {:else if v.kind === 'settings'}
        <Settings />
      {:else if v.kind === 'filterEdit'}
        {#key v.id + v.query}<FilterEdit id={v.id} query={v.query} />{/key}
      {:else}
        <ListView />
      {/if}
    </div>

    {#if app.selection.size > 1}
      {@const ts = app.targets()}
      <div class="bulk">
        <span class="cnt">{ts.length} selected</span>
        <button onclick={() => app.bulkComplete(ts)}><Icon name="circlecheck" size={14} />Complete</button>
        <button onclick={() => ui.open({ kind: 'date', ids: ts.map((t) => t.id) })}><Icon name="cal" size={14} />Schedule</button>
        <button onclick={() => ui.open({ kind: 'priority', ids: ts.map((t) => t.id) })}><Icon name="flag" size={14} />Priority</button>
        <button onclick={() => ui.open({ kind: 'move', ids: ts.map((t) => t.id) })}><Icon name="folder" size={14} />Move</button>
        <button class="danger" onclick={() => app.bulkTrash(ts)}><Icon name="trash" size={14} />Delete</button>
        <button onclick={(e) => ui.menuAt(e.currentTarget as HTMLElement, taskMenu(ts))}><Icon name="more" size={14} /></button>
        <button class="x" title="Clear  Esc" onclick={() => app.selection.clear()}><Icon name="x" size={14} /></button>
      </div>
    {/if}

    {#if app.undo || app.toast}
      <div class="undo" class:lift={app.selection.size > 1}>
        <span>{app.undo?.label ?? app.toast}</span>
        {#if app.undo}<button onclick={() => app.undoLast()}>Undo</button><kbd>⌘Z</kbd>{/if}
      </div>
    {/if}
  </main>

  {#if detail}
    {#key detail.id}<div class="right" class:drawer={!detailDocked} style:width={detailDocked ? null : `${Math.min(paneW, width - 40)}px`}><Detail task={detail} /></div>{/key}
  {:else if showContext && app.loaded}
    <div class="right ctx"><ContextPane /></div>
  {/if}
</div>

<Capture />
<Palette />
<Dialogs />

<style>
  .shell { height: 100%; display: grid; min-height: 0; position: relative; }
  .main { position: relative; display: flex; flex-direction: column; min-width: 0; min-height: 0; }
  .topbar { height: 40px; flex: none; display: flex; align-items: center; gap: 4px; padding: 0 14px 0 14px; }
  .lights { width: 70px; flex: none; }
  .tb { width: 28px; height: 28px; border-radius: 7px; display: grid; place-items: center; color: var(--ns-text-tertiary); }
  .tb:hover { background: var(--ns-surface); color: var(--ns-text); }
  .sp { flex: 1; align-self: stretch; }
  .sync { display: inline-flex; align-items: center; gap: 6px; font-size: 11px; color: var(--ns-text-disabled); margin-right: 8px; }
  .sync i { width: 6px; height: 6px; border-radius: 50%; background: var(--ns-project-sage); opacity: .8; }
  .sync.off { color: var(--ns-danger); }
  .sync.off i { background: var(--ns-danger); }
  .sync :global(.spin) { animation: spin 1s linear infinite; }
  @keyframes spin { to { transform: rotate(360deg); } }
  .new { display: flex; align-items: center; gap: 6px; height: 28px; padding: 0 11px 0 9px; border-radius: 8px; background: var(--ns-accent); color: var(--ns-on-accent); font: 500 12px/1 var(--ns-font-sans); }
  .new:hover { background: var(--ns-accent-pressed); }
  .pane { flex: 1; min-height: 0; }
  .right { min-width: 0; min-height: 0; animation: slide var(--ns-dur-base) var(--ns-ease-enter); }
  .right.ctx { border-left: 1px solid var(--ns-line-subtle); padding-top: 40px; }
  .right.drawer { position: absolute; top: 0; right: 0; bottom: 0; z-index: 25; box-shadow: var(--ns-elev-3); }
  @keyframes slide { from { opacity: 0; transform: translateX(8px); } }

  .loading { display: flex; flex-direction: column; align-items: center; gap: 12px; padding-top: 80px; color: var(--ns-text-secondary); }
  .loading .err { font-size: 12px; color: var(--ns-danger); max-width: 420px; text-align: center; }
  .skel { width: 70%; height: 18px; border-radius: 6px; background: var(--ns-surface); animation: pulse 1.4s ease-in-out infinite; }
  .s2 { width: 50%; }
  .s3 { width: 60%; }
  @keyframes pulse { 50% { opacity: .5; } }

  .bulk {
    position: absolute; left: 50%; bottom: 20px; transform: translateX(-50%); z-index: 22; display: flex; align-items: center; gap: 2px;
    padding: 5px; border-radius: 14px; background: var(--ns-overlay); box-shadow: var(--ns-elev-3); animation: up var(--ns-dur-base) var(--ns-ease-enter); white-space: nowrap;
  }
  .bulk .cnt { padding: 0 10px; font: 600 13px/1 var(--ns-font-sans); color: var(--ns-accent-ink); }
  .bulk button { display: flex; align-items: center; gap: 6px; height: 32px; padding: 0 10px; border-radius: 9px; font-size: 13px; }
  .bulk button:hover { background: var(--ns-raised); }
  .bulk .danger { color: var(--ns-danger); }
  .bulk .x { color: var(--ns-text-tertiary); }
  .undo {
    position: absolute; left: 50%; bottom: 20px; transform: translateX(-50%); z-index: 21;
    display: flex; align-items: center; gap: 10px; height: 34px; padding: 0 8px 0 14px; border-radius: 999px;
    background: var(--ns-overlay); box-shadow: var(--ns-elev-2); font-size: 13px; color: var(--ns-text-secondary);
    animation: up var(--ns-dur-base) var(--ns-ease-enter); max-width: min(560px, 90%);
  }
  .undo.lift { bottom: 76px; }
  .undo:not(:has(button)) { padding-right: 14px; }
  .undo span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .undo button { color: var(--ns-accent-ink); font-weight: 600; }
  @keyframes up { from { opacity: 0; transform: translate(-50%, 6px); } }
</style>

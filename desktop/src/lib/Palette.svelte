<script lang="ts">
  import { app, type View } from './state.svelte.js'
  import { colorVar, dueText } from './format.js'
  import Icon from './Icon.svelte'

  type Item = { key: string; label: string; hint?: string; icon: string; color?: string; done?: boolean; run: () => void }

  let q = $state('')
  let index = $state(0)
  let input = $state<HTMLInputElement | null>(null)

  $effect(() => {
    if (app.paletteOpen) {
      q = ''
      index = 0
      queueMicrotask(() => input?.focus())
    }
  })

  const VIEWS: [View, string, string][] = [
    [{ kind: 'today' }, 'Today', 'star'],
    [{ kind: 'inbox' }, 'Inbox', 'inbox'],
    [{ kind: 'upcoming' }, 'Upcoming', 'cal'],
    [{ kind: 'anytime' }, 'Anytime', 'list'],
    [{ kind: 'someday' }, 'Someday', 'archive'],
    [{ kind: 'logbook' }, 'Logbook', 'book'],
    [{ kind: 'trash' }, 'Trash', 'trash'],
    [{ kind: 'insights' }, 'Insights', 'chart'],
    [{ kind: 'weekly' }, 'Weekly review', 'history'],
    [{ kind: 'settings' }, 'Settings', 'gear'],
  ]

  const items = $derived.by((): Item[] => {
    const s = q.trim().toLowerCase()
    const hit = (text: string) => !s || text.toLowerCase().includes(s)
    const out: Item[] = []
    for (const [view, label, icon] of VIEWS) {
      if (hit(label)) out.push({ key: `v:${label}`, label, icon, hint: 'View', run: () => app.go(view) })
    }
    for (const p of app.projects) {
      if (!p.completed && hit(p.name)) out.push({ key: `p:${p.id}`, label: p.name, icon: 'folder', color: colorVar(p.color), hint: 'Project', run: () => app.go({ kind: 'project', id: p.id }) })
    }
    for (const a of app.areas) {
      if (hit(a.name)) out.push({ key: `a:${a.id}`, label: a.name, icon: 'layers', color: colorVar(a.color), hint: 'Area', run: () => app.go({ kind: 'area', id: a.id }) })
    }
    for (const f of app.filters) {
      if (hit(f.name)) out.push({ key: `f:${f.id}`, label: f.name, icon: 'filter', hint: 'Filter', run: () => app.go({ kind: 'filter', id: f.id }) })
    }
    for (const [tag] of app.tags) {
      if (s && hit(tag)) out.push({ key: `t:${tag}`, label: `@${tag}`, icon: 'tag', hint: 'Tag', run: () => app.go({ kind: 'tag', tag }) })
    }
    if (s) {
      out.push({ key: 'search', label: `Search for “${q.trim()}”`, icon: 'search', hint: 'Full search & filters', run: () => app.go({ kind: 'search', q: q.trim() }) })
      const tasks = app.tasks
        .filter((t) => t.status !== 'trashed' && (t.title.toLowerCase().includes(s) || t.notes.toLowerCase().includes(s)))
        .sort((a, b) => Number(a.status !== 'open') - Number(b.status !== 'open') || b.updatedAt.localeCompare(a.updatedAt))
        .slice(0, 40)
      for (const t of tasks) {
        out.push({
          key: `k:${t.id}`,
          label: t.title,
          icon: t.status === 'open' ? 'checks' : 'book',
          done: t.status !== 'open',
          hint: [t.due ? dueText(t.due, app.today) : '', app.projectById.get(t.projectId ?? '')?.name ?? ''].filter(Boolean).join(' · ') || (t.status === 'open' ? 'Task' : 'Done'),
          run: () => openTask(t.id),
        })
      }
    } else {
      out.push({ key: 'new', label: 'New task', icon: 'plus', hint: 'N', run: () => app.openCapture() })
    }
    return out
  })

  function openTask(id: string) {
    const t = app.byId.get(id)
    if (!t) return
    // Show it where it lives so the list around it makes sense.
    const visible = app.visible.some((x) => x.id === id)
    if (!visible) {
      if (t.status !== 'open') app.go({ kind: 'logbook' })
      else if (t.projectId) app.go({ kind: 'project', id: t.projectId })
      else if (t.someday) app.go({ kind: 'someday' })
      else if (t.due === app.today || (t.due && t.due < app.today)) app.go({ kind: 'today' })
      else if (t.due) app.go({ kind: 'upcoming' })
      else if (!t.areaId) app.go({ kind: 'inbox' })
      else app.go({ kind: 'area', id: t.areaId })
    }
    app.paletteOpen = false
    app.select(id)
    queueMicrotask(() => document.querySelector(`[data-task="${id}"]`)?.scrollIntoView({ block: 'center' }))
  }

  function key(e: KeyboardEvent) {
    if (e.key === 'ArrowDown') {
      e.preventDefault()
      index = Math.min(items.length - 1, index + 1)
      scroll()
    } else if (e.key === 'ArrowUp') {
      e.preventDefault()
      index = Math.max(0, index - 1)
      scroll()
    } else if (e.key === 'Enter') {
      e.preventDefault()
      const it = items[index]
      if (it) {
        app.paletteOpen = false
        it.run()
      }
    } else if (e.key === 'Escape') {
      e.preventDefault()
      e.stopPropagation()
      app.paletteOpen = false
    }
  }
  const scroll = () => queueMicrotask(() => document.querySelector('.pal .on')?.scrollIntoView({ block: 'nearest' }))
</script>

{#if app.paletteOpen}
  <!-- svelte-ignore a11y_click_events_have_key_events -->
  <!-- svelte-ignore a11y_no_static_element_interactions -->
  <div class="scrim" onclick={() => (app.paletteOpen = false)}>
    <div class="pal" onclick={(e) => e.stopPropagation()}>
      <div class="in">
        <Icon name="search" size={16} />
        <input bind:this={input} bind:value={q} oninput={() => (index = 0)} onkeydown={key} placeholder="Search tasks, projects, views…" spellcheck="false" />
        <kbd>esc</kbd>
      </div>
      <ul class="scroll">
        {#each items as it, i (it.key)}
          <li>
            <button class:on={i === index} class:done={it.done} onmouseenter={() => (index = i)} onclick={() => { app.paletteOpen = false; it.run() }}>
              {#if it.color}<i class="dot" style:background={it.color}></i>{:else}<Icon name={it.icon} size={15} />{/if}
              <span class="l">{it.label}</span>
              {#if it.hint}<span class="h">{it.hint}</span>{/if}
            </button>
          </li>
        {:else}
          <li class="none">No matches</li>
        {/each}
      </ul>
    </div>
  </div>
{/if}

<style>
  .scrim { position: fixed; inset: 0; z-index: 40; background: color-mix(in srgb, var(--ns-canvas) 55%, transparent); display: flex; justify-content: center; padding-top: 12vh; animation: fade var(--ns-dur-fast); }
  @keyframes fade { from { opacity: 0; } }
  .pal { width: min(560px, calc(100vw - 48px)); max-height: 60vh; display: flex; flex-direction: column; border-radius: 16px; background: var(--ns-overlay); box-shadow: var(--ns-elev-3); overflow: hidden; align-self: flex-start; animation: drop var(--ns-dur-base) var(--ns-ease-enter); }
  @keyframes drop { from { opacity: 0; transform: translateY(-6px) scale(.99); } }
  .in { display: flex; align-items: center; gap: 10px; padding: 0 14px; height: 50px; border-bottom: 1px solid var(--ns-line-subtle); color: var(--ns-text-tertiary); }
  .in input { flex: 1; border: 0; background: transparent; font-size: 16px; color: var(--ns-text); }
  .in input::placeholder { color: var(--ns-text-tertiary); }
  ul { list-style: none; margin: 0; padding: 6px; }
  li button { width: 100%; display: flex; align-items: center; gap: 10px; height: 36px; padding: 0 10px; border-radius: 9px; text-align: left; color: var(--ns-text-secondary); }
  li button.on { background: var(--ns-raised); color: var(--ns-text); }
  li button.done .l { text-decoration: line-through; color: var(--ns-text-tertiary); }
  li button .dot { margin: 0 4px; }
  .l { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 14px; }
  .h { font-size: 12px; color: var(--ns-text-tertiary); flex: none; }
  .none { padding: 18px; text-align: center; color: var(--ns-text-tertiary); font-size: 13px; }
</style>

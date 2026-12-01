<script lang="ts">
  import { untrack } from 'svelte'
  import { app } from './state.svelte.js'
  import { ui } from './ui.svelte.js'
    import { colorVar, dateText, dueText } from './format.js'
  import type { Task } from './domain/model.js'
  import Icon from './Icon.svelte'

  /** Card-by-card processing of the Inbox or of From earlier, like the phone's Review. */
  let { inbox }: { inbox: boolean } = $props()

  // The queue is fixed when review starts, so acting on a card doesn't reshuffle the rest.
  const queue: string[] = untrack(() => (inbox ? app.inbox : app.todayData.fromEarlier).map((t) => t.id))
  let i = $state(0)
  let handled = $state(0)
  const live = $derived(queue.map((id) => app.byId.get(id)).filter((t): t is Task => !!t))
  const pending = $derived(live.filter((t) => t.status === 'open' && (inbox ? !t.projectId && !t.areaId && !t.due && !t.someday : t.due != null && t.due < app.today)))
  const cur = $derived(pending.find((t) => queue.indexOf(t.id) >= i) ?? null)
  const left = $derived(cur ? pending.filter((t) => queue.indexOf(t.id) >= queue.indexOf(cur.id)) : [])
  const project = $derived(cur?.projectId ? app.projectById.get(cur.projectId) : null)

  function done(fn: () => unknown) {
    if (!cur) return
    const at = queue.indexOf(cur.id)
    handled++
    i = at + 1
    void fn()
  }
  const act = {
    today: () => done(() => app.schedule(cur!, 'today')),
    tomorrow: () => done(() => app.schedule(cur!, 'tomorrow')),
    someday: () => done(() => app.schedule(cur!, 'someday')),
    complete: () => done(() => app.toggleComplete(cur!)),
    trash: () => done(() => app.trash(cur!)),
    skip: () => {
      if (cur) i = queue.indexOf(cur.id) + 1
    },
    date: () => {
      const t = cur!
      ui.open({ kind: 'date', ids: [t.id], title: `When? · ${t.title}` })
      handled++
      i = queue.indexOf(t.id) + 1
    },
    move: () => {
      const t = cur!
      ui.open({ kind: 'move', ids: [t.id] })
      handled++
      i = queue.indexOf(t.id) + 1
    },
  }

  function key(e: KeyboardEvent) {
    if (!cur || ui.dialog || ui.menu || app.captureOpen || app.paletteOpen) return
    const el = e.target as HTMLElement
    if (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA') return
    const k = e.key.toLowerCase()
    const map: Record<string, () => void> = { t: act.today, m: act.tomorrow, d: act.date, s: act.someday, ' ': act.complete, arrowright: act.skip, backspace: act.trash, ...(inbox ? { v: act.move } : {}) }
    if (map[k] && !e.metaKey) {
      e.preventDefault()
      e.stopPropagation()
      map[k]()
    }
  }
</script>

<svelte:window onkeydowncapture={key} />

<div class="rv">
  <header class="top" data-tauri-drag-region>
    <button class="back" onclick={() => app.go({ kind: inbox ? 'inbox' : 'today' })}><Icon name="chl" size={15} />{inbox ? 'Inbox' : 'Today'}</button>
    <h1>{inbox ? 'Process Inbox' : 'From earlier'}</h1>
    <span class="sp" data-tauri-drag-region></span>
    {#if cur}<span class="count">{queue.length - left.length + 1} of {queue.length}</span>{/if}
  </header>

  <div class="stage">
    {#if cur}
      <div class="main">
        <div class="bar"><i style:width="{((queue.length - left.length) / Math.max(1, queue.length)) * 100}%"></i></div>
        <article class="card">
          <div class="meta">
            {#if project}<span><i class="dot" style:background={colorVar(project.color)}></i>{project.name}</span>{/if}
            {#if cur.due}<span class="over">Was due {dueText(cur.due, app.today).toLowerCase()}</span>{/if}
            {#if cur.deadline}<span>Deadline {dateText(cur.deadline, app.today)}</span>{/if}
            {#if cur.tags.length}<span>{cur.tags.map((t) => '@' + t).join(' ')}</span>{/if}
          </div>
          <h2>{cur.title}</h2>
          {#if cur.notes}<p class="notes">{cur.notes}</p>{/if}
          {#if cur.checklist.length}<p class="muted">{cur.checklist.filter((c) => c.done).length}/{cur.checklist.length} checklist items done</p>{/if}
          <button class="open" onclick={() => app.select(cur!.id)}>Open details</button>
        </article>
        <div class="acts">
          <button class="a gold" onclick={act.today}><Icon name="star" size={16} /><span>Today</span><kbd>T</kbd></button>
          <button class="a" onclick={act.tomorrow}><Icon name="sun" size={16} /><span>Tomorrow</span><kbd>M</kbd></button>
          <button class="a" onclick={act.date}><Icon name="cal" size={16} /><span>Pick date</span><kbd>D</kbd></button>
          {#if inbox}<button class="a" onclick={act.move}><Icon name="folder" size={16} /><span>Move</span><kbd>V</kbd></button>{/if}
          <button class="a" onclick={act.someday}><Icon name="archive" size={16} /><span>Someday</span><kbd>S</kbd></button>
          <button class="a" onclick={act.complete}><Icon name="circlecheck" size={16} /><span>Done</span><kbd>Space</kbd></button>
          <button class="a danger" onclick={act.trash}><Icon name="trash" size={16} /><span>Delete</span><kbd>⌫</kbd></button>
          <button class="a ghost" onclick={act.skip}><Icon name="chr" size={16} /><span>Skip</span><kbd>→</kbd></button>
        </div>
      </div>
      <aside class="next">
        <div class="lbl">Up next</div>
        {#each left.slice(1, 14) as t (t.id)}<div class="q">{t.title}</div>{/each}
        {#if left.length > 14}<div class="q muted">+{left.length - 14} more</div>{/if}
        {#if left.length <= 1}<p class="muted">This is the last one.</p>{/if}
      </aside>
    {:else}
      <div class="fin">
        <Icon name="circlecheck" size={40} />
        <h2>{inbox ? 'Inbox sorted' : 'All caught up'}</h2>
        <p>{handled ? `You went through ${handled} task${handled === 1 ? '' : 's'}.` : 'Nothing left to review.'}</p>
        <button class="btn gold" onclick={() => app.go({ kind: 'today' })}>Back to Today</button>
      </div>
    {/if}
  </div>
</div>

<style>
  .rv { height: 100%; display: flex; flex-direction: column; }
  .top { display: flex; align-items: center; gap: 14px; padding: 8px 24px; min-height: 56px; }
  .back { display: flex; align-items: center; gap: 4px; font-size: 13px; color: var(--ns-text-tertiary); }
  .back:hover { color: var(--ns-text); }
  h1 { margin: 0; font: 600 22px/28px var(--ns-font-sans); }
  .sp { flex: 1; align-self: stretch; }
  .count { font: 500 12px/1 var(--ns-font-mono); color: var(--ns-text-tertiary); }
  .stage { flex: 1; min-height: 0; display: grid; grid-template-columns: minmax(0, 1fr) 300px; gap: 32px; padding: 12px 32px 32px; }
  .main { display: flex; flex-direction: column; gap: 18px; max-width: 760px; width: 100%; justify-self: center; }
  .bar { height: 3px; border-radius: 2px; background: var(--ns-line); overflow: hidden; }
  .bar i { display: block; height: 100%; background: var(--ns-accent); transition: width var(--ns-dur-slow) var(--ns-ease-standard); }
  .card { padding: 28px 30px; border-radius: 20px; background: var(--ns-surface); box-shadow: var(--ns-elev-2); display: flex; flex-direction: column; gap: 10px; animation: in var(--ns-dur-base) var(--ns-ease-enter); }
  @keyframes in { from { opacity: 0; transform: translateY(6px); } }
  .meta { display: flex; flex-wrap: wrap; gap: 14px; font-size: 12px; color: var(--ns-text-tertiary); }
  .meta span { display: inline-flex; align-items: center; gap: 6px; }
  .meta .over { color: var(--ns-danger); }
  .card h2 { margin: 0; font: 600 24px/31px var(--ns-font-sans); letter-spacing: -.3px; }
  .notes { margin: 0; white-space: pre-wrap; color: var(--ns-text-secondary); font-size: 14px; line-height: 21px; max-height: 240px; overflow: auto; }
  .muted { color: var(--ns-text-tertiary); font-size: 12px; margin: 0; }
  .open { align-self: flex-start; font-size: 12px; color: var(--ns-accent-ink); }
  .acts { display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 8px; }
  .a { display: flex; align-items: center; gap: 10px; height: 44px; padding: 0 14px; border-radius: 12px; background: var(--ns-surface); box-shadow: var(--ns-elev-1); font-size: 14px; }
  .a span { flex: 1; text-align: left; }
  .a:hover { background: var(--ns-raised); }
  .a.gold { background: var(--ns-accent); color: var(--ns-on-accent); }
  .a.gold kbd { background: color-mix(in srgb, #000 15%, transparent); color: inherit; }
  .a.danger { color: var(--ns-danger); }
  .a.ghost { background: transparent; box-shadow: inset 0 0 0 1px var(--ns-line); color: var(--ns-text-secondary); }
  .next { display: flex; flex-direction: column; gap: 4px; padding-top: 22px; min-width: 0; }
  .lbl { margin-bottom: 6px; }
  .q { font-size: 13px; color: var(--ns-text-secondary); padding: 6px 0; border-bottom: 1px solid var(--ns-line-subtle); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .fin { grid-column: 1 / -1; display: flex; flex-direction: column; align-items: center; gap: 8px; padding-top: 80px; color: var(--ns-accent); text-align: center; }
  .fin h2 { margin: 8px 0 0; color: var(--ns-text); font: 600 22px/28px var(--ns-font-sans); }
  .fin p { margin: 0 0 12px; color: var(--ns-text-secondary); }
  @media (max-width: 1100px) { .stage { grid-template-columns: 1fr; } .next { display: none; } }
</style>

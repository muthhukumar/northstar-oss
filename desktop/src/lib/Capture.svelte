<script lang="ts">
  import { app } from './state.svelte.js'
  import { QuickAddParser, type Token } from './domain/parser.js'
  import { colorVar, dateText, dueText } from './format.js'
  import { describe } from './domain/recurrences.js'
  import Icon from './Icon.svelte'

  // ---------------------------------------------------------------- capture
  let text = $state('')
  let notes = $state('')
  let showNotes = $state(false)
  let input = $state<HTMLInputElement | null>(null)
  let saving = $state(false)

  const parser = $derived(new QuickAddParser(app.today, app.isDestination))
  const parsed = $derived(parser.parse(text))
  const dest = $derived(app.resolveDestination(parsed.destination))
  const destName = $derived(
    dest.projectId ? app.projectById.get(dest.projectId)?.name : dest.areaId ? app.areaById.get(dest.areaId)?.name : null,
  )
  const seedPlace = $derived.by(() => {
    const d = app.defaults()
    if (d.parentId) return `Subtask of ${app.byId.get(d.parentId)?.title ?? ''}`
    if (d.projectId) {
      const p = app.projectById.get(d.projectId)
      const s = d.sectionId ? p?.sections.find((x) => x.id === d.sectionId)?.name : null
      return s ? `${p?.name} › ${s}` : p?.name
    }
    if (d.areaId) return app.areaById.get(d.areaId)?.name
    return null
  })
  const fallbackDate = $derived(app.defaults().due ?? null)

  /** The input split into plain text and recognised tokens, for the highlight layer. */
  const pieces = $derived.by(() => {
    const out: { text: string; kind?: Token['kind'] }[] = []
    let last = 0
    for (const t of parsed.tokens) {
      if (t.start > last) out.push({ text: text.slice(last, t.start) })
      out.push({ text: text.slice(t.start, t.end), kind: t.kind })
      last = t.end
    }
    if (last < text.length) out.push({ text: text.slice(last) })
    return out
  })

  $effect(() => {
    if (app.captureOpen) {
      queueMicrotask(() => input?.focus())
    } else {
      text = ''
      notes = ''
      showNotes = false
    }
  })

  async function save(keepOpen = false) {
    if (!parsed.title.trim() || saving) return
    saving = true
    try {
      await app.create(parsed, notes)
      text = ''
      notes = ''
      showNotes = false
      if (!keepOpen) app.captureOpen = false
      else input?.focus()
    } finally {
      saving = false
    }
  }

  function key(e: KeyboardEvent) {
    if (e.key === 'Escape') {
      e.preventDefault()
      e.stopPropagation()
      app.captureOpen = false
    } else if (e.key === 'Enter' && !e.isComposing && (e.target as HTMLElement).tagName === 'INPUT') {
      e.preventDefault()
      void save(e.metaKey || e.shiftKey)
    } else if (e.key === 'Enter' && e.metaKey) {
      e.preventDefault()
      void save()
    } else if (e.key === 'Tab' && !e.shiftKey && (e.target as HTMLElement).tagName === 'INPUT') {
      e.preventDefault()
      showNotes = true
      queueMicrotask(() => document.getElementById('cap-notes')?.focus())
    }
  }
</script>

{#if app.captureOpen}
  <!-- svelte-ignore a11y_click_events_have_key_events -->
  <!-- svelte-ignore a11y_no_static_element_interactions -->
  <div class="scrim" onclick={() => (app.captureOpen = false)}>
    <div class="sheet" onclick={(e) => e.stopPropagation()}>
    <div class="capture" onkeydown={key}>
      <div class="line">
        <span class="ring" class:p1={parsed.priority === 1} class:p2={parsed.priority === 2} class:p3={parsed.priority === 3}></span>
        <div class="input-wrap">
          <div class="hl" aria-hidden="true">
            {#each pieces as p, i (i)}<span class={p.kind ? `tok ${p.kind}` : ''}>{p.text}</span>{/each}
          </div>
          <input
            bind:this={input}
            bind:value={text}
            placeholder="New task — try “Pay rent fri 9am #Home !1”"
            spellcheck="false"
            autocomplete="off"
          />
        </div>
        <button class="close" onclick={() => (app.captureOpen = false)} aria-label="Close"><Icon name="x" size={15} /></button>
      </div>
      {#if showNotes}
        <textarea id="cap-notes" bind:value={notes} placeholder="Notes" rows="3"></textarea>
      {/if}
      <div class="chips">
        {#if parsed.someday}
          <span class="chip on"><Icon name="archive" size={13} />Someday</span>
        {:else if parsed.due ?? fallbackDate}
          {@const d = (parsed.due ?? fallbackDate)!}
          <span class="chip on"><Icon name={parsed.evening ? 'moon' : 'cal'} size={13} />{parsed.evening && d === app.today ? 'This evening' : `${dueText(d, app.today)}${d !== app.today && dueText(d, app.today) !== dateText(d, app.today) ? ` · ${dateText(d, app.today)}` : ''}`}{parsed.dueTime ? `, ${parsed.dueTime}` : ''}</span>
        {:else}
          <span class="chip"><Icon name="inbox" size={13} />Inbox</span>
        {/if}
        {#if destName}
          <span class="chip"><i class="dot" style:background={colorVar((app.projectById.get(dest.projectId ?? '') ?? app.areaById.get(dest.areaId ?? ''))?.color)}></i>{destName}</span>
        {:else if seedPlace && !parsed.destination}
          <span class="chip"><Icon name="folder" size={13} />{seedPlace}</span>
        {/if}
        {#if parsed.start}<span class="chip">Starts {dateText(parsed.start, app.today)}</span>{/if}
        {#if parsed.deadline}<span class="chip"><Icon name="hour" size={13} />By {dateText(parsed.deadline, app.today)}</span>{/if}
        {#if parsed.recurrence}<span class="chip"><Icon name="repeat" size={13} />{describe(parsed.recurrence)}</span>{/if}
        {#if parsed.priority && parsed.priority < 4}<span class="chip"><Icon name="flag" size={13} />P{parsed.priority}</span>{/if}
        {#each parsed.tags as t (t)}<span class="chip">@{t}</span>{/each}
        <span class="sp"></span>
        <span class="k"><kbd>Tab</kbd> notes</span>
        <span class="k"><kbd>↵</kbd> save</span>
      </div>
    </div>
    </div>
  </div>
{/if}

<style>
  .scrim { position: fixed; inset: 0; z-index: 40; background: color-mix(in srgb, #000 35%, transparent); display: flex; justify-content: center; align-items: flex-start; padding-top: 16vh; animation: fade var(--ns-dur-fast); }
  @keyframes fade { from { opacity: 0; } }
  .sheet { width: min(640px, calc(100vw - 48px)); border-radius: 18px; background: var(--ns-overlay); box-shadow: var(--ns-elev-3); }
  .capture { padding: 14px 16px 10px; animation: rise var(--ns-dur-base) var(--ns-ease-enter); }
  @keyframes rise { from { opacity: 0; transform: translateY(6px); } }
  .line { display: flex; align-items: center; gap: 12px; }
  .ring { width: 18px; height: 18px; border-radius: 50%; border: 1.5px solid var(--ns-line-strong); flex: none; }
  .ring.p1 { border-color: var(--ns-priority-1); }
  .ring.p2 { border-color: var(--ns-priority-2); }
  .ring.p3 { border-color: var(--ns-priority-3); }
  .input-wrap { position: relative; flex: 1; min-width: 0; }
  .input-wrap input, .hl {
    font: 400 16px/24px var(--ns-font-sans); letter-spacing: 0; padding: 0; margin: 0; white-space: pre; border: 0;
  }
  .input-wrap input { width: 100%; background: transparent; color: transparent; caret-color: var(--ns-accent); position: relative; }
  .input-wrap input::placeholder { color: var(--ns-text-tertiary); }
  .hl { position: absolute; inset: 0; color: var(--ns-text); overflow: hidden; pointer-events: none; }
  .tok { border-radius: 3px; background: var(--c-bg); color: var(--c-fg); }
  .tok.date, .tok.time, .tok.start, .tok.deadline, .tok.repeat { --c-bg: var(--ns-accent-soft); --c-fg: var(--ns-accent-ink); }
  .tok.destination { --c-bg: var(--ns-info-soft); --c-fg: var(--ns-info); }
  .tok.priority { --c-bg: var(--ns-danger-soft); --c-fg: var(--ns-danger); }
  .tok.tag { --c-bg: transparent; --c-fg: var(--ns-text-secondary); }
  .close { color: var(--ns-text-tertiary); width: 26px; height: 26px; display: grid; place-items: center; border-radius: 7px; }
  .close:hover { background: var(--ns-raised); color: var(--ns-text); }
  textarea {
    width: 100%; margin-top: 10px; resize: none; border: 0; border-radius: 10px; padding: 8px 10px;
    background: var(--ns-surface); color: var(--ns-text); font: 400 13px/19px var(--ns-font-sans);
  }
  .chips {
    display: flex; flex-wrap: wrap; gap: 6px; align-items: center; margin-top: 12px; padding-top: 10px;
    border-top: 1px solid var(--ns-line-subtle);
  }
  .sp { flex: 1; }
  .k { font-size: 11px; color: var(--ns-text-tertiary); display: flex; gap: 4px; align-items: center; margin-left: 6px; }
</style>

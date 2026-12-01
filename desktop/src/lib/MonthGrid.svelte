<script lang="ts">
  import { untrack } from 'svelte'
  import { addDays, addMonths, dayOfWeek, startOfMonth } from './domain/dates.js'
  import { app } from './state.svelte.js'
  import Icon from './Icon.svelte'

  let {
    selected = null,
    marks = new Map(),
    allowPast = false,
    onPick,
    initial = null,
  }: {
    selected?: string | null
    marks?: Map<string, number>
    allowPast?: boolean
    onPick: (d: string) => void
    initial?: string | null
  } = $props()

  const today = $derived(app.today)
  let month = $state(untrack(() => startOfMonth(initial ?? (selected && (allowPast || selected >= app.today) ? selected : app.today))))
  const ws = $derived(app.settings.weekStart)
  const NAMES = ['Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa', 'Su']
  const heads = $derived(Array.from({ length: 7 }, (_, i) => NAMES[(ws - 1 + i) % 7]))
  const cells = $derived.by(() => {
    const lead = (dayOfWeek(month) - ws + 7) % 7
    const first = addDays(month, -lead)
    return Array.from({ length: 42 }, (_, i) => addDays(first, i))
  })
  const label = $derived(new Date(month + 'T12:00').toLocaleString('en-GB', { month: 'long', year: 'numeric' }))
  const maxMark = $derived(Math.max(1, ...marks.values()))
</script>

<div class="mg">
  <div class="head">
    <span class="t">{label}</span>
    <button aria-label="Previous month" onclick={() => (month = addMonths(month, -1))}><Icon name="chl" size={14} /></button>
    <button class="tod" onclick={() => (month = startOfMonth(today))}>Today</button>
    <button aria-label="Next month" onclick={() => (month = addMonths(month, 1))}><Icon name="chr" size={14} /></button>
  </div>
  <div class="grid">
    {#each heads as h (h)}<span class="wd">{h}</span>{/each}
    {#each cells as d (d)}
      {@const n = marks.get(d) ?? 0}
      <button
        class="d"
        class:out={d.slice(0, 7) !== month.slice(0, 7)}
        class:today={d === today}
        class:sel={d === selected}
        class:past={!allowPast && d < today}
        disabled={!allowPast && d < today}
        onclick={() => onPick(d)}
      >
        {Number(d.slice(8))}
        {#if n}<i style:opacity={0.35 + 0.65 * (n / maxMark)}></i>{/if}
      </button>
    {/each}
  </div>
</div>

<style>
  .mg { user-select: none; }
  .head { display: flex; align-items: center; gap: 2px; margin-bottom: 6px; }
  .t { flex: 1; font: 600 13px/18px var(--ns-font-sans); padding-left: 4px; }
  .head button { height: 24px; min-width: 24px; display: grid; place-items: center; border-radius: 6px; color: var(--ns-text-tertiary); font-size: 12px; padding: 0 6px; }
  .head button:hover { background: var(--ns-raised); color: var(--ns-text); }
  .grid { display: grid; grid-template-columns: repeat(7, 1fr); gap: 2px; }
  .wd { text-align: center; font: 500 10px/20px var(--ns-font-sans); color: var(--ns-text-disabled); }
  .d { position: relative; height: 32px; border-radius: 8px; font: 500 12px/1 var(--ns-font-sans); color: var(--ns-text-secondary); }
  .d:hover:not(:disabled) { background: var(--ns-raised); color: var(--ns-text); }
  .d.out { color: var(--ns-text-disabled); }
  .d.past { color: var(--ns-text-disabled); opacity: .5; }
  .d.today { color: var(--ns-accent-ink); font-weight: 700; }
  .d.sel { background: var(--ns-accent); color: var(--ns-on-accent); }
  .d i { position: absolute; left: 50%; bottom: 4px; width: 4px; height: 4px; margin-left: -2px; border-radius: 50%; background: var(--ns-accent); }
  .d.sel i { background: var(--ns-on-accent); }
</style>

<script lang="ts">
  import { app } from './state.svelte.js'
  import { longDate } from './format.js'
  import { onMount } from 'svelte'

  const START = 6
  const END = 24
  const HOUR = 36

  let now = $state(new Date())
  onMount(() => {
    const t = setInterval(() => (now = new Date()), 60_000)
    return () => clearInterval(t)
  })

  const timed = $derived(
    app.tasks
      .filter((t) => t.due === app.today && t.dueTime && (t.status === 'open' || t.status === 'done') && !t.someday)
      .sort((a, b) => a.dueTime!.localeCompare(b.dueTime!)),
  )
  const mins = (hhmm: string) => Number(hhmm.slice(0, 2)) * 60 + Number(hhmm.slice(3, 5))
  const top = (m: number) => ((m - START * 60) / 60) * HOUR
  const nowTop = $derived(top(now.getHours() * 60 + now.getMinutes()))
  const openCount = $derived(app.todayStats.total - app.todayStats.done)
</script>

<aside class="day">
  <div class="head">
    <div class="d">{longDate(app.today)}</div>
    <div class="s">{timed.length} timed · {openCount} open</div>
  </div>
  <div class="hours scroll">
    <div class="grid" style:height="{(END - START) * HOUR}px">
      {#each Array.from({ length: END - START }, (_, i) => START + i) as h (h)}
        <div class="hr" style:top="{(h - START) * HOUR}px"><span>{String(h).padStart(2, '0')}</span></div>
      {/each}
      {#each timed as t (t.id)}
        <button
          class="blk"
          class:done={t.status === 'done'}
          class:ns={t.northStarOn === app.today}
          class:sel={app.selectedId === t.id}
          style:top="{top(mins(t.dueTime!)) + 1}px"
          onclick={() => app.select(t.id)}
        >
          <b>{t.title}</b><span>{t.dueTime}</span>
        </button>
      {/each}
      {#if nowTop > 0 && nowTop < (END - START) * HOUR}
        <div class="now" style:top="{nowTop}px"></div>
      {/if}
    </div>
  </div>
</aside>

<style>
  .day { height: 100%; display: flex; flex-direction: column; min-height: 0; }
  .head { padding: 4px 4px 12px; }
  .d { font: 600 14px/20px var(--ns-font-sans); }
  .s { font-size: 12px; color: var(--ns-text-tertiary); }
  .hours { flex: 1; min-height: 0; padding-bottom: 20px; }
  .grid { position: relative; margin-right: 4px; }
  .hr { position: absolute; left: 0; right: 0; height: 1px; background: var(--ns-line-subtle); }
  .hr span { position: absolute; top: 3px; left: 0; font: 500 10px/12px var(--ns-font-mono); color: var(--ns-text-disabled); }
  .blk {
    position: absolute; left: 34px; right: 0; height: 30px; padding: 0 8px; border-radius: 7px;
    display: flex; align-items: center; gap: 8px; text-align: left;
    background: var(--ns-surface); box-shadow: var(--ns-elev-1); font-size: 12px; overflow: hidden;
    transition: background var(--ns-dur-fast);
  }
  .blk:hover { background: var(--ns-raised); }
  .blk b { font-weight: 500; flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .blk span { color: var(--ns-text-tertiary); font: 500 11px/1 var(--ns-font-mono); }
  .blk.ns { background: var(--ns-accent-soft); box-shadow: inset 3px 0 0 var(--ns-accent); }
  .blk.done b { color: var(--ns-text-tertiary); text-decoration: line-through; }
  .blk.sel { box-shadow: inset 0 0 0 1px var(--ns-line-strong); }
  .now { position: absolute; left: 28px; right: 0; height: 2px; background: var(--ns-accent); border-radius: 1px; }
  .now::before { content: ''; position: absolute; left: -4px; top: -3px; width: 8px; height: 8px; border-radius: 50%; background: var(--ns-accent); }
</style>

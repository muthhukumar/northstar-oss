<script lang="ts">
  import type { Task } from './domain/model.js'
  import { app } from './state.svelte.js'

  let { task, done, size = 18 }: { task: Task; done: boolean; size?: number } = $props()
  let spark = $state(false)
  const p = $derived(task.priority === 1 ? 'p1' : task.priority === 2 ? 'p2' : task.priority === 3 ? 'p3' : '')
</script>

<button
  class="ck {p}"
  class:done
  class:spark
  style:width="{size}px"
  style:height="{size}px"
  aria-label={done ? `Reopen ${task.title}` : `Complete ${task.title}`}
  aria-pressed={done}
  onclick={(e) => {
    e.stopPropagation()
    if (!done && app.settings.sparkle) {
      spark = true
      setTimeout(() => (spark = false), 600)
    }
    void app.toggleComplete(task)
  }}
>
  <svg viewBox="0 0 12 12"><path d="M2.2 6.3 4.9 9 9.8 3.4" /></svg>
</button>

<style>
  .ck {
    flex: none;
    border-radius: 50%;
    border: 1.5px solid var(--ns-line-strong);
    display: grid;
    place-items: center;
    transition: background var(--ns-dur-fast) var(--ns-ease-standard), border-color var(--ns-dur-fast), transform var(--ns-dur-fast);
  }
  .ck:hover { border-color: var(--ns-accent); }
  .ck:active { transform: scale(.88); }
  .ck svg { width: 62%; height: 62%; fill: none; stroke: var(--ns-on-accent); stroke-width: 2; stroke-linecap: round; stroke-linejoin: round; opacity: 0; stroke-dasharray: 12; stroke-dashoffset: 12; transition: stroke-dashoffset 220ms var(--ns-ease-enter), opacity 90ms; }
  .ck.p1 { border-color: var(--ns-priority-1); background: color-mix(in srgb, var(--ns-priority-1) 12%, transparent); }
  .ck.p2 { border-color: var(--ns-priority-2); }
  .ck.p3 { border-color: var(--ns-priority-3); }
  .ck.done { background: var(--ns-accent); border-color: var(--ns-accent); }
  .ck.done svg { opacity: 1; stroke-dashoffset: 0; }
  .ck { position: relative; }
  .ck.spark::after { content: ''; position: absolute; inset: -2px; border-radius: 50%; box-shadow: 0 0 0 2px var(--ns-accent); animation: spark 560ms var(--ns-ease-enter) forwards; pointer-events: none; }
  @keyframes spark { to { inset: -10px; opacity: 0; box-shadow: 0 0 0 1px var(--ns-accent); } }
</style>

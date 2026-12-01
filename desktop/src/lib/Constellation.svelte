<script lang="ts">
  import { addDays, startOfWeek } from './domain/dates.js'
  import { dateText, dayName } from './format.js'
  import { app } from './state.svelte.js'

  /** The 12 weeks as a night sky: one dot per day; brighter = more done. Empty days are dark sky, never red. */
  let { sky, compact = false }: { sky: (number | null)[][]; compact?: boolean } = $props()

  const weeks = $derived(sky.length)
  const max = $derived(Math.max(1, ...sky.flat().filter((n): n is number => n != null)))
  const first = $derived(addDays(startOfWeek(app.today), -7 * (weeks - 1)))
  let picked = $state<[number, number] | null>(null)
  const W = 20
  const H = 16
  const label = $derived.by(() => {
    if (!picked) return compact ? '' : 'Hover a star'
    const [w, d] = picked
    const day = addDays(first, w * 7 + d)
    const n = sky[w][d] ?? 0
    return `${dayName(day)} ${dateText(day, app.today)} · ${n === 0 ? 'rest' : `${n} done`}`
  })
  const figure = $derived.by(() => {
    const pts: string[] = []
    const lines: [number, number, number, number][] = []
    let prev: [number, number] | null = null
    for (let w = 0; w < weeks; w++) {
      const days = sky[w].map((n, d) => [n ?? 0, d] as const).filter(([n]) => n > 0)
      if (!days.length) {
        prev = null
        continue
      }
      const best = days.reduce((a, b) => (b[0] > a[0] ? b : a))[1]
      const p: [number, number] = [w * W + W / 2, best * H + H / 2]
      if (prev) lines.push([prev[0], prev[1], p[0], p[1]])
      prev = p
      pts.push(p.join(','))
    }
    return lines
  })
</script>

<div class="sky" class:compact>
  {#if !compact}<div class="lab">{label}</div>{/if}
  <svg viewBox="0 0 {weeks * W} {7 * H}" role="img" aria-label="Completions over the last 12 weeks">
    {#each figure as [x1, y1, x2, y2], i (i)}<line {x1} {y1} {x2} {y2} />{/each}
    {#each sky as week, w (w)}
      {#each week as n, d (d)}
        {#if n != null}
          {@const k = n / max}
          <!-- svelte-ignore a11y_no_static_element_interactions -->
          <circle
            cx={w * W + W / 2}
            cy={d * H + H / 2}
            r={n === 0 ? 1.4 : 2.4 + 4 * k}
            class:dim={n === 0}
            class:on={picked?.[0] === w && picked?.[1] === d}
            style:opacity={n === 0 ? 0.35 : 0.35 + 0.65 * k}
            onmouseenter={() => (picked = [w, d])}
            onmouseleave={() => (picked = null)}
          />
        {/if}
      {/each}
    {/each}
  </svg>
  {#if !compact}
    <div class="ends"><span>12 weeks ago</span><span>This week</span></div>
  {/if}
</div>

<style>
  .sky { padding: 14px; border-radius: 14px; background: var(--ns-surface); box-shadow: inset 0 0 0 1px var(--ns-line-subtle); }
  .sky.compact { padding: 10px; }
  .lab { font-size: 12px; color: var(--ns-text-secondary); margin-bottom: 8px; min-height: 16px; }
  svg { width: 100%; display: block; }
  line { stroke: color-mix(in srgb, var(--ns-accent) 25%, transparent); stroke-width: 1; }
  circle { fill: var(--ns-accent); transition: r var(--ns-dur-fast); }
  circle.dim { fill: var(--ns-line-strong); }
  circle.on { stroke: var(--ns-text); stroke-width: 1.2; }
  .ends { display: flex; justify-content: space-between; margin-top: 8px; font-size: 11px; color: var(--ns-text-tertiary); }
</style>

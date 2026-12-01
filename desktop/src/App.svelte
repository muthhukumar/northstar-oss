<script lang="ts">
  import { onMount } from 'svelte'
  import { app } from './lib/state.svelte.js'
  import { loadSession } from './lib/session.js'
  import Shell from './lib/Shell.svelte'
  import Login from './lib/Login.svelte'

  let booting = $state(true)

  onMount(async () => {
    const session = await loadSession()
    if (session) await app.start(session)
    booting = false
  })

  // Northstar palette: true black "night", or "daylight"; System follows macOS.
  let systemDark = $state(window.matchMedia('(prefers-color-scheme: dark)').matches)
  onMount(() => {
    const mq = window.matchMedia('(prefers-color-scheme: dark)')
    const on = () => (systemDark = mq.matches)
    mq.addEventListener('change', on)
    return () => mq.removeEventListener('change', on)
  })
  $effect(() => {
    const s = app.settings
    const root = document.documentElement
    root.dataset.theme = s.theme === 'system' ? (systemDark ? 'night' : 'daylight') : s.theme
    root.dataset.density = s.density
    root.dataset.motion = s.reduceMotion ? 'reduce' : 'full'
  })
</script>

{#if booting}
  <div class="boot" data-tauri-drag-region></div>
{:else if app.session}
  <Shell />
{:else}
  <Login />
{/if}

<style>
  .boot { height: 100%; }
  :global(html[data-density='compact']) { --row-h: 30px; }
  :global(html[data-density='compact'] .row) { padding-top: 2px !important; padding-bottom: 2px !important; }
  :global(html[data-motion='reduce'] *), :global(html[data-motion='reduce'] *::before), :global(html[data-motion='reduce'] *::after) { animation-duration: 1ms !important; transition-duration: 1ms !important; }
</style>

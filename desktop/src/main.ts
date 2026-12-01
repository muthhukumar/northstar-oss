import { mount } from "svelte";
import "./app.css";
import App from "./App.svelte";

const app = mount(App, { target: document.getElementById("app")! });

export default app;

// Dev-only handle for automated UI checks.
if (import.meta.env.DEV) {
  void import('./lib/state.svelte.js').then(({ app }) => ((window as unknown as { __ns: unknown }).__ns = app))
}

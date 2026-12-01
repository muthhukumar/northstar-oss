import { svelte } from "@sveltejs/vite-plugin-svelte";
import { readFileSync } from "node:fs";
import { defineConfig } from "vite";

// The Firebase web key and project id come from the Android app's google-services.json (they are
// public identifiers, not secrets — firestore.rules guard the data). Env vars override them.
function firebase(): { apiKey: string; projectId: string } {
  try {
    const gs = JSON.parse(readFileSync(new URL("../android/app/google-services.json", import.meta.url), "utf8"));
    return {
      apiKey: process.env.NORTHSTAR_API_KEY ?? gs.client[0].api_key[0].current_key,
      projectId: process.env.NORTHSTAR_PROJECT_ID ?? gs.project_info.project_id,
    };
  } catch {
    return { apiKey: process.env.NORTHSTAR_API_KEY ?? "", projectId: process.env.NORTHSTAR_PROJECT_ID ?? "" };
  }
}

export default defineConfig({
  plugins: [svelte()],
  define: { __FIREBASE__: JSON.stringify(firebase()) },
  clearScreen: false,
  server: {
    port: 1420,
    strictPort: true,
    watch: { ignored: ["**/src-tauri/**", "**/target/**"] },
  },
  build: { target: "safari15", outDir: "dist", emptyOutDir: true },
});

import { defineConfig } from "vite";
import path from "node:path";

export default defineConfig({
  base: "/assets/chart-player/",
  resolve: {
    alias: {
      "@lxns-network/maimai-chart-engine": path.resolve(
        __dirname,
        "vendor/maimai-chart-engine/src/index.ts"
      )
    }
  },
  build: {
    outDir: "../android-poc/app/src/main/assets/chart-player",
    emptyOutDir: true,
    sourcemap: false,
    target: "es2020"
  }
});

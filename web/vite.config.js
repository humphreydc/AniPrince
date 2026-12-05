import { defineConfig } from 'vite';

// The site is a single page (hash routes) with relative asset paths, so the same build works on
// Firebase Hosting (https://aniprince.web.app) and on GitHub Pages (https://humphreydc.github.io/AniPrince/).
export default defineConfig({
  base: './',
  build: { outDir: 'dist', emptyOutDir: true, chunkSizeWarningLimit: 1500 },
  server: { port: 5173 },
});

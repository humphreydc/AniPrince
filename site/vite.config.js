import { defineConfig } from 'vite';

// One page with hash routes and relative asset paths, so the same build works at the root of
// GitHub Pages (https://humphreydc.github.io/AniPrince/), on Firebase Hosting and on `npm run dev`.
export default defineConfig({
  base: './',
  build: { outDir: 'dist', emptyOutDir: true, chunkSizeWarningLimit: 1200 },
  server: { port: 5174 },
});

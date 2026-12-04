import { defineConfig } from 'vite';

// The site is a single page (hash routes), so Firebase Hosting serves index.html for every path.
export default defineConfig({
  build: { outDir: 'dist', emptyOutDir: true, chunkSizeWarningLimit: 1500 },
  server: { port: 5173 },
});

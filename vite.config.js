import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  base: './',
  plugins: [react()],
  build: {
    outDir: 'dist',
    chunkSizeWarningLimit: 2000,
    // Target rendah supaya jalan di Android WebView lama (Chrome 61+).
    target: ['chrome61', 'es2017'],
    cssTarget: 'chrome61',
  },
});

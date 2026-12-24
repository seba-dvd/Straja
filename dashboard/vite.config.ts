import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [react()],
  // The /assets page needs that path for itself. Inlined assets would become data: URLs, which the Content-Security-Policy in nginx.conf does not allow.
  build: { assetsDir: 'static', assetsInlineLimit: 0 },
  server: {
    // The default STRAJA_URL. Keycloak accepts only that address, so fail instead of moving to another port.
    port: 5173,
    strictPort: true,
    // The same paths as in nginx.conf.
    proxy: {
      '/api': 'http://localhost:8080',
      '/auth': { target: 'http://localhost:8180', rewrite: (path) => path.replace(/^\/auth/, '') },
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/test-setup.ts',
    restoreMocks: true,
  },
});

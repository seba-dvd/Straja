import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [react()],
  // The /assets page needs that path for itself. Inlined assets would become data: URLs, which the Content-Security-Policy in nginx.conf does not allow.
  build: { assetsDir: 'static', assetsInlineLimit: 0 },
  server: {
    // Keycloak only accepts this origin, so fail instead of moving to another port.
    port: 5173,
    strictPort: true,
    proxy: { '/api': 'http://localhost:8080' },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/test-setup.ts',
    restoreMocks: true,
  },
});

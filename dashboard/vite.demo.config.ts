import { copyFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import react from '@vitejs/plugin-react';
import { defineConfig, type Plugin } from 'vite';

const path = (relative: string) => fileURLToPath(new URL(relative, import.meta.url));
const OUT = path('./dist-demo');

/** GitHub Pages cannot send headers, so the policy is in the page. The demo may not connect to anything, not even its own address. */
const policy: Plugin = {
  name: 'demo-policy',
  apply: 'build',
  transformIndexHtml: () => [{
    tag: 'meta',
    injectTo: 'head-prepend',
    attrs: {
      'http-equiv': 'Content-Security-Policy',
      content: "default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; font-src 'self'; connect-src 'none'; form-action 'none'; base-uri 'none'",
    },
  }],
};

/** GitHub Pages answers an unknown address with 404.html. The same page there makes reloading /Straja/incidents work. */
const pages: Plugin = {
  name: 'demo-pages',
  apply: 'build',
  closeBundle: () => copyFileSync(`${OUT}/index.html`, `${OUT}/404.html`),
};

/** The public demo (ADR 0015): the same dashboard, with made-up data and without signing in. */
export default defineConfig({
  root: path('./demo'),
  base: '/Straja/',
  publicDir: path('./public'),
  plugins: [react(), policy, pages],
  resolve: {
    alias: [
      { find: 'react-oidc-context', replacement: path('./demo/auth.ts') },
      { find: /^(\.\.?\/)+(auth\/)?oidc$/, replacement: path('./demo/auth.ts') },
    ],
  },
  build: { outDir: OUT, emptyOutDir: true, assetsDir: 'static', assetsInlineLimit: 0, modulePreload: false },
  server: { port: 5174, strictPort: true, fs: { allow: [path('..')] } },
  preview: { port: 5174, strictPort: true },
});

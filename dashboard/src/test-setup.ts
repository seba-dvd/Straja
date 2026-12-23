import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach } from 'vitest';

afterEach(cleanup);

// jsdom has no layout and does not open dialogs.
globalThis.ResizeObserver = class {
  observe() { /* no layout */ }
  unobserve() { /* no layout */ }
  disconnect() { /* no layout */ }
};
HTMLDialogElement.prototype.showModal = function showModal() {
  this.open = true;
};
HTMLDialogElement.prototype.close = function close() {
  this.open = false;
};

import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { App } from '../src/App';
import { ToastProvider } from '../src/components/Toasts';
import { DemoBar } from './DemoBar';
import { DemoServer } from './server';

// What vite.demo.config.ts does for the build.
vi.mock('react-oidc-context', () => import('./auth'));
vi.mock('../src/auth/oidc', () => import('./auth'));

beforeEach(() => vi.useFakeTimers({ shouldAdvanceTime: true }));
afterEach(() => vi.useRealTimers());

function open(path = '/') {
  const server = new DemoServer();
  vi.stubGlobal('fetch', server.fetch);
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[path]}><ToastProvider><App /><DemoBar server={server} /></ToastProvider></MemoryRouter>
    </QueryClientProvider>,
  );
  return { visitor: userEvent.setup({ advanceTimers: vi.advanceTimersByTime }), bar: within(screen.getByRole('complementary', { name: 'Demo' })) };
}
/** Messages fade after a few seconds, so this looks once a second instead of only at the end. */
async function waitFor(text: string, seconds = 12) {
  for (let i = 0; i < seconds && !screen.queryByText(text); i++) await act(() => vi.advanceTimersByTimeAsync(1000));
  expect(screen.getByText(text)).toBeInTheDocument();
}

it('leads a visitor through an outage, and always says that the data is made up', async () => {
  const { visitor, bar } = open();
  expect(await screen.findByRole('heading', { level: 1, name: 'Everything is online' })).toBeInTheDocument();
  expect(bar.getByText('Demo with made-up data')).toBeVisible();

  await visitor.click(bar.getByRole('button', { name: 'Unplug it' }));
  expect(await screen.findByRole('heading', { level: 1, name: 'Front door camera needs a look' })).toBeInTheDocument();
  await waitFor('New incident');
  expect(await screen.findByRole('heading', { level: 1, name: 'Front door camera is offline' })).toBeInTheDocument();
  expect(bar.getByText('Demo with made-up data')).toBeVisible();

  await visitor.click(bar.getByRole('link', { name: 'Open the incident' }));
  expect(await screen.findByRole('heading', { level: 1, name: 'Front door camera is offline' })).toBeInTheDocument();
  await visitor.click(bar.getByRole('button', { name: 'Plug it in' }));
  await waitFor('Solved on its own');
  expect(bar.getByRole('link', { name: 'See attacks' })).toBeInTheDocument();
});

it('offers to unplug the device that is open', async () => {
  const { bar } = open('/assets/5');
  expect(await screen.findByRole('heading', { level: 1, name: 'Printer' })).toBeInTheDocument();
  expect(bar.getByText('Unplug “Printer” and see what Straja does.')).toBeInTheDocument();
});

it('explains the account buttons instead of leaving the page', async () => {
  const { visitor } = open();
  await visitor.click(screen.getByRole('button', { name: 'Sign out' }));
  expect(await screen.findByText('In your own Straja you sign out here.')).toBeInTheDocument();
});

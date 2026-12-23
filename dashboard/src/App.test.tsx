import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { ToastProvider } from './components/Toasts';

const session = vi.hoisted(() => ({ role: 'ANALYST' }));
const token = () => `h.${btoa(JSON.stringify({ realm_access: { roles: [session.role] } }))}.s`;
vi.mock('./auth/oidc', () => ({ userManager: { getUser: () => Promise.resolve({ access_token: token() }) } }));
vi.mock('react-oidc-context', () => ({
  useAuth: () => ({ user: { access_token: token(), profile: { preferred_username: 'ana' } }, signoutRedirect: vi.fn() }),
}));

const page = (content: unknown[]) => ({ content, page: 0, size: 100, totalElements: content.length, totalPages: content.length ? 1 : 0 });
const now = new Date().toISOString();
const check = { checkId: 7, type: 'HTTP', port: 80, path: '/', enabled: true, currentStatus: 'DOWN', consecutiveFailures: 4, failureThreshold: 3, failing: true, lastCheckedAt: now };
const asset = { assetId: 1, name: 'web-1', host: 'demo-nginx', type: 'SERVER', criticality: 'HIGH', location: 'HOME', enabled: true, overall: 'DOWN', checks: [check] };
const healthy = { ...asset, assetId: 2, name: 'db-1', overall: 'UP', checks: [] };
const incident = { id: 9, assetId: 1, assetName: 'web-1', source: 'MONITOR', type: 'ASSET_DOWN', severity: 'HIGH', status: 'OPEN', title: 'web-1 is DOWN', mitreTechnique: null, occurrenceCount: 2, openedAt: now, lastSeenAt: now, ackedAt: null, resolvedAt: null };

type Reply = { status?: number; body: unknown };
let replies: Record<string, Reply>;
let calls: { method: string; path: string; body: unknown; auth: string | undefined }[];
let client: QueryClient;

beforeEach(() => {
  session.role = 'ANALYST';
  calls = [];
  replies = {
    'GET /api/assets/status': { body: page([asset, healthy]) },
    'GET /api/incidents?status=OPEN': { body: page([incident]) },
    'GET /api/incidents?status=ACKNOWLEDGED': { body: page([]) },
    'GET /api/incidents?': { body: page([incident]) },
    'GET /api/incidents/9/events': { body: page([{ id: 1, incidentId: 9, actor: 'monitor-service', action: 'OPENED', comment: 'timeout', createdAt: now }]) },
    'GET /api/incidents/9/alerts': { body: page([]) },
    'GET /api/incidents/9': { body: incident },
  };
  vi.stubGlobal('fetch', (path: string, init: RequestInit) => {
    const method = init.method ?? 'GET';
    calls.push({ method, path, body: init.body ? JSON.parse(String(init.body)) : undefined, auth: (init.headers as Record<string, string>).Authorization });
    // The longest matching prefix wins.
    const key = Object.keys(replies).filter((k) => `${method} ${path}`.startsWith(k)).sort((a, b) => b.length - a.length)[0];
    const reply = key ? replies[key] : undefined;
    return Promise.resolve(new Response(JSON.stringify(reply?.body ?? {}), { status: reply ? (reply.status ?? 200) : 404 }));
  });
});

function open(path: string) {
  client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}><ToastProvider><App /></ToastProvider></MemoryRouter>
    </QueryClientProvider>,
  );
  return userEvent.setup();
}

describe('overview', () => {
  it('leads with what is down and why', async () => {
    open('/');
    expect(await screen.findByRole('heading', { level: 1, name: '1 of 2 assets down' })).toBeInTheDocument();
    expect(screen.getByText('HTTP :80/ failed 4 times in a row')).toBeInTheDocument();
    expect(calls.every((call) => call.auth === `Bearer ${token()}`)).toBe(true);
  });

  it('guides a new user, and only offers to add an asset to those who may', async () => {
    replies['GET /api/assets/status'] = { body: page([]) };
    session.role = 'VIEWER';
    open('/');
    expect(await screen.findByRole('heading', { name: 'Nothing to watch yet' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Add your first asset' })).not.toBeInTheDocument();
  });

  it('explains a failure and offers a retry', async () => {
    replies['GET /api/assets/status'] = { status: 503, body: {} };
    open('/');
    expect(await screen.findByRole('alert')).toHaveTextContent('A Straja service is not responding');
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });

  it('announces an incident that opens later, but not those already there', async () => {
    open('/');
    await screen.findByRole('heading', { level: 1 });
    await waitFor(() => expect(document.title).toBe('(1) Straja'));
    expect(screen.queryByText('Incident opened')).not.toBeInTheDocument();
    replies['GET /api/incidents?status=OPEN'] = { body: page([incident, { ...incident, id: 10, title: 'db-1 is DOWN' }]) };
    await act(() => client.invalidateQueries({ queryKey: ['incidents'] }));
    expect(await screen.findByText('Incident opened')).toBeInTheDocument();
  });
});

describe('assets', () => {
  it('filters by text', async () => {
    const user = open('/assets');
    await user.type(await screen.findByRole('searchbox', { name: 'Search assets' }), 'db');
    expect(screen.getByRole('link', { name: /db-1/ })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /web-1/ })).not.toBeInTheDocument();
  });

  it('shows why a host outside the allowlist was refused', async () => {
    replies['POST /api/assets'] = { status: 422, body: { detail: "Host '8.8.8.8' is not on the monitoring allowlist." } };
    const user = open('/assets?new=1');
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Name'), 'dns');
    await user.type(within(dialog).getByLabelText('Hostname or IP address'), '8.8.8.8');
    await user.click(within(dialog).getByRole('button', { name: 'Add asset' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('not on the monitoring allowlist');
    expect(calls.find((call) => call.method === 'POST')?.body).toEqual({
      name: 'dns', host: '8.8.8.8', type: 'SERVER', criticality: 'MEDIUM', location: 'HOME', enabled: true,
    });
  });
});

describe('incident', () => {
  it('lets an analyst acknowledge with a comment', async () => {
    replies['POST /api/incidents/9/ack'] = { body: { ...incident, status: 'ACKNOWLEDGED' } };
    const user = open('/incidents/9');
    await user.type(await screen.findByLabelText('Comment'), 'On it');
    await user.click(screen.getByRole('button', { name: 'Acknowledge' }));
    await waitFor(() => expect(screen.getByLabelText('Comment')).toHaveValue(''));
    expect(calls.find((call) => call.method === 'POST')).toMatchObject({ path: '/api/incidents/9/ack', body: { comment: 'On it' } });
  });

  it('is read-only for a viewer', async () => {
    session.role = 'VIEWER';
    open('/incidents/9');
    expect(await screen.findByRole('heading', { name: 'web-1 is DOWN' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Acknowledge' })).not.toBeInTheDocument();
  });
});

it('finds an asset with Ctrl+K and the keyboard', async () => {
  replies['GET /api/assets/1'] = { body: { ...asset, id: 1, createdAt: now, updatedAt: now } };
  replies['GET /api/assets/1/checks'] = { body: page([]) };
  const user = open('/');
  await screen.findByRole('heading', { level: 1 });
  await user.keyboard('{Control>}k{/Control}');
  await user.type(screen.getByRole('combobox'), 'demo-nginx down{Enter}');
  expect(await screen.findByRole('heading', { level: 1, name: 'web-1' })).toBeInTheDocument();
});

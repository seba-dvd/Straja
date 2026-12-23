import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { ToastProvider } from './components/Toasts';

const session = vi.hoisted(() => ({ role: 'ANALYST' }));
const token = () => `h.${btoa(JSON.stringify({ realm_access: { roles: [session.role] } }))}.s`;
const removeUser = vi.hoisted(() => vi.fn(() => Promise.resolve()));
vi.mock('./auth/oidc', () => ({ userManager: { getUser: () => Promise.resolve({ access_token: token() }), removeUser } }));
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
    expect(await screen.findByRole('heading', { level: 1, name: 'web-1 is offline' })).toBeInTheDocument();
    expect(screen.getByText('Web page (port 80) does not answer')).toBeInTheDocument();
    expect(calls.every((call) => call.auth === `Bearer ${token()}`)).toBe(true);
  });

  it('guides a new user, and only offers to add an asset to those who may', async () => {
    replies['GET /api/assets/status'] = { body: page([]) };
    session.role = 'VIEWER';
    open('/');
    expect(await screen.findByRole('heading', { name: 'Let’s watch your first device' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Add your first device' })).not.toBeInTheDocument();
  });

  it('explains a failure and offers a retry', async () => {
    replies['GET /api/assets/status'] = { status: 503, body: {} };
    open('/');
    expect(await screen.findByRole('alert')).toHaveTextContent('A Straja service is not responding');
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });

  it('never shows old good news when the connection is lost', async () => {
    replies['GET /api/assets/status'] = { body: page([healthy]) };
    open('/');
    await screen.findByRole('heading', { level: 1, name: 'Everything is online' });
    replies['GET /api/assets/status'] = { status: 503, body: {} };
    await act(() => client.invalidateQueries({ queryKey: ['assets', 'status'] }));
    expect(await screen.findByRole('heading', { level: 1, name: 'Straja lost its connection' })).toBeInTheDocument();
  });

  it('signs out when the server no longer accepts the session', async () => {
    replies['GET /api/assets/status'] = { status: 401, body: {} };
    sessionStorage.setItem('straja.resume', '1');
    open('/');
    await waitFor(() => expect(removeUser).toHaveBeenCalled());
    expect(sessionStorage.getItem('straja.resume')).toBeNull();
  });

  it('announces an incident that opens later, but not those already there', async () => {
    open('/');
    await screen.findByRole('heading', { level: 1 });
    await waitFor(() => expect(document.title).toBe('(1) Straja'));
    expect(screen.queryByText('New incident')).not.toBeInTheDocument();
    replies['GET /api/incidents?status=OPEN'] = { body: page([incident, { ...incident, id: 10, title: 'db-1 is DOWN' }]) };
    await act(() => client.invalidateQueries({ queryKey: ['incidents'] }));
    expect(await screen.findByText('New incident')).toBeInTheDocument();
  });
});

describe('assets', () => {
  it('filters by text', async () => {
    const user = open('/assets');
    await user.type(await screen.findByRole('searchbox', { name: 'Search devices' }), 'db');
    expect(screen.getByRole('link', { name: /db-1/ })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /web-1/ })).not.toBeInTheDocument();
  });

  it('shows why an address outside the allowlist was refused', async () => {
    replies['POST /api/assets'] = { status: 422, body: { detail: "Straja is not allowed to check '8.8.8.8' yet." } };
    const user = open('/assets?new=1');
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Name'), 'dns');
    await user.type(within(dialog).getByLabelText('Address'), '8.8.8.8');
    await user.click(within(dialog).getByRole('button', { name: 'Add device' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('not allowed to check');
  });

  it('adds a device together with its first check', async () => {
    replies['POST /api/assets'] = { body: { ...asset, id: 5 } };
    replies['POST /api/assets/5/checks'] = { body: {} };
    replies['GET /api/assets/5'] = { body: { ...asset, id: 5, name: 'pi', createdAt: now, updatedAt: now } };
    replies['GET /api/assets/5/checks'] = { body: page([]) };
    const user = open('/assets?new=1');
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Name'), 'pi');
    await user.type(within(dialog).getByLabelText('Address'), '192.168.1.20');
    await user.selectOptions(within(dialog).getByLabelText('What is it?'), 'IOT');
    await user.click(within(dialog).getByRole('button', { name: 'Add device' }));
    expect(await screen.findByRole('heading', { level: 1, name: 'pi' })).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(calls.filter((call) => call.method === 'POST').map(({ path, body }) => ({ path, body }))).toEqual([
      { path: '/api/assets', body: { name: 'pi', host: '192.168.1.20', type: 'IOT', criticality: 'MEDIUM', location: 'HOME', enabled: true } },
      { path: '/api/assets/5/checks', body: { type: 'PING', port: null, path: null, tls: false, intervalSeconds: 30, timeoutMs: 3000, failureThreshold: 3, enabled: true } },
    ]);
  });

  it('keeps the device and asks for a check when the first check could not be saved', async () => {
    replies['POST /api/assets'] = { body: { ...asset, id: 5 } };
    replies['POST /api/assets/5/checks'] = { status: 500, body: {} };
    replies['GET /api/assets/5'] = { body: { ...asset, id: 5, createdAt: now, updatedAt: now } };
    replies['GET /api/assets/5/checks'] = { body: page([]) };
    const user = open('/assets?new=1');
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText('Name'), 'pi');
    await user.type(within(dialog).getByLabelText('Address'), '192.168.1.20');
    await user.click(within(dialog).getByRole('button', { name: 'Add device' }));
    expect(await screen.findByRole('heading', { name: 'Add a check' })).toBeInTheDocument();
  });
});

describe('IP lookup', () => {
  const reputation = {
    ip: '8.8.8.8', riskScore: 82, riskLevel: 'HIGH', countryCode: 'NL', asn: 'AS1', networkOwner: 'Example', checkedAt: now, expiresAt: now, cached: false,
    sources: [
      { source: 'ABUSEIPDB', status: 'OK', score: 90, weight: 60, contribution: 54, detail: '37 abuse reports.' },
      { source: 'VIRUSTOTAL', status: 'FAILED', score: null, weight: 40, contribution: null, detail: 'The provider answered with HTTP 503.' },
      { source: 'GEOLITE', status: 'NOT_CONFIGURED', score: null, weight: 0, contribution: null, detail: '' },
    ],
  };
  beforeEach(() => {
    replies['GET /api/intel/status'] = { body: { lookupsAvailable: true, configured: ['ABUSEIPDB', 'VIRUSTOTAL'], missing: ['GEOLITE'] } };
    replies['GET /api/intel/lookups'] = { body: page([reputation]) };
    replies['GET /api/intel/ip/8.8.8.8'] = { body: reputation };
  });

  it('gives a verdict in plain words and explains it', async () => {
    const user = open('/lookup');
    await user.type(await screen.findByLabelText('IP address'), '8.8.8.8{Enter}');
    const result = await screen.findByRole('region', { name: 'Result' });
    expect(within(result).getByRole('heading', { name: 'Dangerous' })).toBeInTheDocument();
    expect(result).toHaveTextContent('82 out of 100');
    expect(result).toHaveTextContent('Netherlands');
    expect(result).toHaveTextContent('adds 54 points');
    expect(result).toHaveTextContent('HTTP 503.Left out');
  });

  it('explains how to connect a source before the first lookup', async () => {
    replies['GET /api/intel/status'] = { body: { lookupsAvailable: false, configured: [], missing: ['ABUSEIPDB', 'VIRUSTOTAL', 'GEOLITE'] } };
    open('/lookup?ip=8.8.8.8');
    expect(await screen.findByRole('heading', { name: 'Connect a source to begin' })).toBeInTheDocument();
    expect(screen.getByText('ABUSEIPDB_API_KEY')).toBeInTheDocument();
    expect(calls.some((call) => call.path.startsWith('/api/intel/ip/'))).toBe(false);
  });

  it('does not let a viewer spend the quota, even through a link', async () => {
    session.role = 'VIEWER';
    open('/lookup?ip=8.8.8.8');
    expect(await screen.findByText(/An analyst or admin can look up/)).toBeInTheDocument();
    expect(await screen.findByText('8.8.8.8')).toBeInTheDocument();
    expect(calls.some((call) => call.path.startsWith('/api/intel/ip/'))).toBe(false);
  });
});

describe('incident', () => {
  it('lets an analyst acknowledge with a comment', async () => {
    replies['POST /api/incidents/9/ack'] = { body: { ...incident, status: 'ACKNOWLEDGED' } };
    const user = open('/incidents/9');
    await user.type(await screen.findByLabelText('Note'), 'On it');
    await user.click(screen.getByRole('button', { name: 'I’m on it' }));
    await waitFor(() => expect(screen.getByLabelText('Note')).toHaveValue(''));
    expect(calls.find((call) => call.method === 'POST')).toMatchObject({ path: '/api/incidents/9/ack', body: { comment: 'On it' } });
  });

  it('is read-only for a viewer', async () => {
    session.role = 'VIEWER';
    open('/incidents/9');
    expect(await screen.findByRole('heading', { name: 'web-1 is offline' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'I’m on it' })).not.toBeInTheDocument();
  });
});

it('finds an asset with Ctrl+K and the keyboard', async () => {
  replies['GET /api/assets/1'] = { body: { ...asset, id: 1, createdAt: now, updatedAt: now } };
  replies['GET /api/assets/1/checks'] = { body: page([]) };
  const user = open('/');
  await screen.findByRole('heading', { level: 1 });
  await user.keyboard('{Control>}k{/Control}');
  await user.type(screen.getByRole('combobox'), 'demo-nginx offline{Enter}');
  expect(await screen.findByRole('heading', { level: 1, name: 'web-1' })).toBeInTheDocument();
});

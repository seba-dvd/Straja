import { beforeEach, describe, expect, it } from 'vitest';
import type { AssetStatus, AttackStatus, AttackSummary, Incident, IncidentEvent, IpReputation, LatencySeries, Page, Uptime } from '../src/api/types';
import { DemoServer } from './server';

const START = Date.parse('2027-01-20T18:30:07Z');
let now: number;
let server: DemoServer;

beforeEach(() => {
  now = START;
  server = new DemoServer(() => now);
});

async function call<T>(method: string, path: string, body?: unknown): Promise<T> {
  const response = await server.fetch(path, { method, body: body === undefined ? undefined : JSON.stringify(body) });
  const answer = (response.status === 204 ? undefined : await response.json()) as T;
  if (!response.ok) throw Object.assign(new Error((answer as { detail: string }).detail), { status: response.status });
  return answer;
}
const get = <T>(path: string) => call<T>('GET', path);
const devices = async () => (await get<Page<AssetStatus>>('/api/assets/status?page=0&size=100')).content;
const incidents = async (query = '') => (await get<Page<Incident>>(`/api/incidents?size=100${query}`)).content;
const history = async (id: number) => (await get<Page<IncidentEvent>>(`/api/incidents/${id}/events?size=100`)).content.map((event) => event.action);
const idOf = async (name: string) => (await devices()).find((device) => device.name === name)?.assetId ?? 0;
/** Like the demo bar: looks once a second. */
function pass(seconds: number) {
  for (let i = 0; i < seconds; i++) {
    now += 1000;
    server.advance();
  }
}

describe('the made-up home', () => {
  it('starts with everything online and only solved incidents', async () => {
    const all = await devices();
    expect(all.filter((device) => device.enabled).every((device) => device.overall === 'UP')).toBe(true);
    expect(all.filter((device) => !device.enabled)).toHaveLength(1);
    const past = await incidents();
    expect(past.length).toBeGreaterThan(4);
    expect(past.every((incident) => incident.status === 'RESOLVED' && Date.parse(incident.resolvedAt ?? '') < START)).toBe(true);
  });

  it('shows the same past every time, and past outages in it', async () => {
    const camera = await idOf('Front door camera');
    const { checkId } = (await devices()).find((device) => device.assetId === camera)?.checks[0] ?? { checkId: 0 };
    const series = await get<LatencySeries>(`/api/checks/${checkId}/latency?window=7d`);
    expect(await get<LatencySeries>(`/api/checks/${checkId}/latency?window=7d`)).toEqual(series);
    const failed = series.points.reduce((sum, point) => sum + point.downResults, 0);
    expect(failed).toBe(34 * 6); // 34 minutes, 6 checks a minute
    const uptime = await get<Uptime>(`/api/assets/${camera}/uptime?window=7d`);
    expect(uptime.downResults).toBe(failed);
    expect(uptime.uptimePercent).toBeGreaterThan(99);
    expect(uptime.uptimePercent).toBeLessThan(100);
  });

  it('has no results for the time in which a device was paused', async () => {
    const laptop = await idOf('Old laptop');
    expect((await get<Uptime>(`/api/assets/${laptop}/uptime?window=7d`)).uptimePercent).toBeNull();
    expect((await get<Uptime>(`/api/assets/${laptop}/uptime?window=30d`)).totalResults).toBeGreaterThan(0);
  });
});

describe('an outage', () => {
  it('opens one incident, and closes it when the device answers again', async () => {
    const camera = await idOf('Front door camera');
    server.unplug(camera);
    // One failure is not an incident yet, as in the real Straja.
    expect((await devices()).find((device) => device.assetId === camera)?.overall).toBe('DEGRADED');
    expect(await incidents('&status=OPEN')).toHaveLength(0);
    expect(server.outage()?.phase).toBe('checking');

    pass(11);
    expect((await devices()).find((device) => device.assetId === camera)?.overall).toBe('DOWN');
    const [incident, ...others] = await incidents('&status=OPEN');
    expect(others).toHaveLength(0);
    expect(incident).toMatchObject({ assetId: camera, severity: 'HIGH', type: 'ASSET_DOWN' });
    expect(server.outage()).toMatchObject({ phase: 'alarm', incidentId: incident?.id });

    server.plugIn();
    expect(server.outage()?.phase).toBe('returning');
    pass(11);
    expect(server.outage()).toBeNull();
    expect(await incidents('&status=OPEN')).toHaveLength(0);
    expect(await history(incident?.id ?? 0)).toEqual(['AUTO_RESOLVED', 'OPENED']);
  });

  it('is only a repeat while the incident is open, and a new incident when it was closed too early', async () => {
    server.unplug(await idOf('Front door camera'));
    pass(11 + 301);
    const [incident] = await incidents('&status=OPEN');
    expect(incident?.occurrenceCount).toBe(2);
    await call('POST', `/api/incidents/${incident?.id}/resolve`, { comment: null });
    expect(server.outage()?.phase).toBe('solved');
    pass(301);
    const [next] = await incidents('&status=OPEN');
    expect(next?.id).not.toBe(incident?.id);
  });

  it('leaves nothing behind when it ends before the alarm', async () => {
    server.unplug(await idOf('Front door camera'));
    now += 1000;
    server.plugIn();
    pass(30);
    expect(server.outage()).toBeNull();
    expect(await incidents('&status=OPEN')).toHaveLength(0);
  });

  it('ends when the device is deleted', async () => {
    const camera = await idOf('Front door camera');
    server.unplug(camera);
    pass(11);
    await call('DELETE', `/api/assets/${camera}`);
    expect(server.outage()).toBeNull();
    expect(await incidents('&status=OPEN')).toHaveLength(0);
    await expect(get(`/api/assets/${camera}`)).rejects.toMatchObject({ status: 404 });
  });
});

describe('what a visitor changes', () => {
  const device = { name: 'Baby monitor', host: '192.168.1.77', type: 'IOT', criticality: 'HIGH', location: 'HOME', enabled: true };
  const ping = { type: 'PING', port: null, path: null, tls: false, intervalSeconds: 30, timeoutMs: 3000, failureThreshold: 3, enabled: true };

  it('watches a new device at once, and stops while it is paused', async () => {
    const { id } = await call<{ id: number }>('POST', '/api/assets', device);
    await call('POST', `/api/assets/${id}/checks`, ping);
    const status = async () => (await devices()).find((item) => item.assetId === id);
    expect((await status())?.overall).toBe('UP');
    await call('PUT', `/api/assets/${id}`, { ...device, enabled: false });
    const before = (await status())?.checks[0]?.lastCheckedAt;
    pass(120);
    expect((await status())?.checks[0]?.lastCheckedAt).toBe(before);
    await call('PUT', `/api/assets/${id}`, device);
    pass(31);
    expect(Date.parse((await status())?.checks[0]?.lastCheckedAt ?? '')).toBeGreaterThan(START + 120_000);
    expect((await get<Uptime>(`/api/assets/${id}/uptime?window=1h`)).totalResults).toBeLessThan(4);
  });

  it('explains a wrong address at its field', async () => {
    const response = await server.fetch('/api/assets', { method: 'POST', body: JSON.stringify({ ...device, host: 'http://x/' }) });
    expect(response.status).toBe(400);
    expect(await response.json()).toMatchObject({ errors: { host: 'must be a hostname or IP address' } });
  });
});

describe('attacks', () => {
  it('plays the practice attack with the real rules, and removes it again', async () => {
    const { rules, honeypotEvents } = await get<AttackStatus>('/api/attacks/status');
    expect(rules).toHaveLength(6);
    expect(rules.every((rule) => rule.title && rule.description && rule.mitre.startsWith('T') && rule.severity !== rule.severity.toLowerCase())).toBe(true);
    expect(honeypotEvents).toBe(0);

    await call('POST', '/api/attacks/practice');
    const open = await incidents('&status=OPEN');
    expect(open).toHaveLength(8);
    expect(new Set(open.map((incident) => incident.ruleId))).toEqual(new Set(rules.map((rule) => rule.id)));
    const summary = await get<AttackSummary>('/api/attacks/summary?source=SIMULATION&window=24h');
    expect(summary.loginsSucceeded).toBe(1);
    expect(summary.timeline.reduce((sum, point) => sum + point.events, 0)).toBe(summary.events);

    await call('DELETE', '/api/attacks/practice');
    expect(await incidents('&status=OPEN')).toHaveLength(0);
  });

  it('never judges an address that may belong to someone', async () => {
    await expect(get('/api/intel/ip/8.8.8.8')).rejects.toMatchObject({ status: 422 });
    const known = (await get<Page<IpReputation>>('/api/intel/lookups?size=10')).content;
    expect(known.every(({ ip }) => /^(192\.0\.2|198\.51\.100|203\.0\.113)\./.test(ip))).toBe(true);
    for (const { riskScore, sources } of known) {
      expect(Math.round(sources.reduce((sum, source) => sum + (source.contribution ?? 0), 0))).toBe(riskScore);
    }
  });
});

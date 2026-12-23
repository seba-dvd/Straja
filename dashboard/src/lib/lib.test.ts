import { describe, expect, it } from 'vitest';
import type { IncidentEvent, LatencySeries } from '../api/types';
import { atLeast, roleFromToken } from '../auth/roles';
import { segments, ticks } from './chart';
import { ago, duration, percent } from './format';
import { checkName, incidentTitle, looksLikeIp } from './words';
import { groupRepeats } from './timeline';

const token = (claims: object) => `h.${btoa(JSON.stringify(claims)).replace(/=+$/, '')}.s`;

describe('roles', () => {
  it('takes the highest realm role', () => {
    expect(roleFromToken(token({ realm_access: { roles: ['VIEWER', 'ANALYST', 'offline_access'] } }))).toBe('ANALYST');
  });
  it.each([undefined, '', 'garbage', 'a.b.c', token({}), token({ realm_access: { roles: 'ADMIN' } })])(
    'gives no role for %s', (value) => expect(roleFromToken(value)).toBeNull());
  it('ranks roles', () => {
    expect(atLeast('ADMIN', 'ANALYST')).toBe(true);
    expect(atLeast('VIEWER', 'ANALYST')).toBe(false);
    expect(atLeast(null, 'VIEWER')).toBe(false);
  });
});

describe('format', () => {
  it('never rounds an imperfect uptime up to 100%', () => {
    expect(percent(99.999)).toBe('99.99%');
    expect(percent(100)).toBe('100%');
    expect(percent(null)).toBe('No data');
  });
  it('writes durations', () => {
    expect([0, 59_000, 90_000, 3_600_000, 93_600_000].map(duration)).toEqual(['0s', '59s', '1m 30s', '1h', '1d 2h']);
  });
  it('treats a clock slightly ahead as now', () => {
    expect(ago('2026-01-01T00:00:03Z', Date.parse('2026-01-01T00:00:00Z'))).toBe('just now');
  });
  it('names checks', () => {
    expect(checkName({ type: 'HTTP', port: 80, path: '/health' })).toBe('Web page /health (port 80)');
    expect(checkName({ type: 'TCP', port: 22, path: null })).toBe('SSH remote login (port 22)');
  });
});

describe('chart', () => {
  const point = (minute: number, avgLatencyMs: number | null) => ({
    at: new Date(minute * 60_000).toISOString(), avgLatencyMs, maxLatencyMs: avgLatencyMs, totalResults: 1, downResults: avgLatencyMs === null ? 1 : 0,
  });
  const series = (points: LatencySeries['points']): LatencySeries => ({ checkId: 1, window: '1h', from: '', to: '', bucketSeconds: 60, points });

  it('breaks the line at outages and gaps', () => {
    const lines = segments(series([point(0, 5), point(1, 6), point(2, null), point(3, 7), point(9, 8)]));
    expect(lines.map((line) => line.length)).toEqual([2, 1, 1]);
  });
  it('has round ticks that cover the maximum', () => {
    expect(ticks(37)).toEqual([0, 10, 20, 30, 40]);
    expect(ticks(0).at(-1)).toBeGreaterThan(0);
    expect(ticks(0.4).at(-1)).toBeGreaterThanOrEqual(0.4);
  });
});

it('folds repeated sightings but keeps people’s actions', () => {
  const event = (id: number, action: IncidentEvent['action']) => ({ id, action }) as IncidentEvent;
  const groups = groupRepeats([event(5, 'DEDUPLICATED'), event(4, 'DEDUPLICATED'), event(3, 'ACKNOWLEDGED'), event(2, 'DEDUPLICATED'), event(1, 'OPENED')]);
  expect(groups.map((group) => [group.event.id, group.repeats])).toEqual([[5, 2], [3, 1], [2, 1], [1, 1]]);
});

describe('words', () => {
  it('names incidents after the device', () => {
    const incident = { type: 'ASSET_DOWN', assetName: 'Router', title: 'Asset Router is DOWN', resolvedAt: null } as const;
    expect(incidentTitle(incident)).toBe('Router is offline');
    expect(incidentTitle({ ...incident, resolvedAt: '2026-01-01T00:00:00Z' })).toBe('Router was offline');
    expect(incidentTitle({ ...incident, assetName: null })).toBe('Asset Router is DOWN');
  });
  it('recognises a typed IP address', () => {
    expect(['8.8.8.8', '2001:4860:4860::8888'].every(looksLikeIp)).toBe(true);
    expect(['8.8.8', '8.8.8.8.', '8.8.8.256', 'router', '10:30', ''].some(looksLikeIp)).toBe(false);
  });
});

import type { Asset, AssetType, CheckType, Criticality } from '../src/api/types';
import { DAY, HOUR, type Span, type WatchedCheck } from './watch';

/** A device as the demo keeps it: with the times in which it did not answer. */
export interface Device extends Asset {
  outages: Span[];
}

interface Seed {
  name: string; host: string; type: AssetType; criticality: Criticality; cloud?: true; pausedDaysAgo?: number;
  /** The first check runs every 10 seconds, so that a visitor sees an outage quickly. */
  checks: [type: CheckType, port: number | null, usualMs: number][];
  outages?: { daysAgo: number; minutes: number; handled?: [taken: string, solved: string] }[];
}

const ANA = 'Ana';
/** A made-up home. The website's address is reserved for examples (RFC 2606). */
const HOME: Seed[] = [
  { name: 'Home router', host: '192.168.1.1', type: 'ROUTER', criticality: 'HIGH', checks: [['PING', null, 2], ['TCP', 80, 5]] },
  { name: 'Front door camera', host: '192.168.1.31', type: 'IOT', criticality: 'MEDIUM', checks: [['PING', null, 9]],
    outages: [{ daysAgo: 2.4, minutes: 34 }, { daysAgo: 17.2, minutes: 21 }] },
  { name: 'Photo storage', host: '192.168.1.20', type: 'SERVER', criticality: 'HIGH', checks: [['PING', null, 3], ['TCP', 445, 6]],
    outages: [{ daysAgo: 5.6, minutes: 131, handled: ['Making strange noises. I am replacing the disk.', 'New disk is in. All photos are still there.'] }] },
  { name: 'Family PC', host: '192.168.1.24', type: 'SERVER', criticality: 'LOW', checks: [['PING', null, 3]] },
  { name: 'Printer', host: '192.168.1.40', type: 'IOT', criticality: 'LOW', checks: [['PING', null, 12], ['TCP', 9100, 18]],
    outages: [{ daysAgo: 1.1, minutes: 48 }] },
  { name: 'Raspberry Pi', host: '192.168.1.50', type: 'SERVER', criticality: 'MEDIUM', checks: [['PING', null, 4], ['TCP', 22, 8]],
    outages: [{ daysAgo: 20.3, minutes: 175, handled: ['The power supply is broken, a new one is ordered.', 'Works again with the new power supply.'] }] },
  { name: 'Family website', host: 'www.example.com', type: 'WEBSITE', criticality: 'MEDIUM', cloud: true,
    checks: [['HTTP', 443, 84], ['TLS_EXPIRY', 443, 61]], outages: [{ daysAgo: 12.7, minutes: 6 }] },
  { name: 'Old laptop', host: '192.168.1.66', type: 'SERVER', criticality: 'LOW', pausedDaysAgo: 11, checks: [['PING', null, 7]] },
];

export interface PastOutage { device: Device; from: number; to: number; handled?: { by: string; taken: string; solved: string } }

/** Everything is counted back from the moment the page was opened, so the history always looks fresh. */
export function furnish(opened: number): { devices: Device[]; checks: WatchedCheck[]; past: PastOutage[] } {
  const start = opened - 40 * DAY;
  const at = new Date(start).toISOString();
  const devices: Device[] = [];
  const checks: WatchedCheck[] = [];
  const past: PastOutage[] = [];
  for (const [index, seed] of HOME.entries()) {
    const { name, host, type, criticality } = seed;
    const device: Device = {
      id: index + 1, name, host, type, criticality, location: seed.cloud ? 'CLOUD' : 'HOME', enabled: seed.pausedDaysAgo === undefined,
      createdAt: at, updatedAt: at, outages: [],
    };
    for (const { daysAgo, minutes, handled } of seed.outages ?? []) {
      const from = opened - daysAgo * DAY;
      const to = from + (minutes / 60) * HOUR;
      device.outages.push({ from, to });
      past.push({ device, from, to, handled: handled && { by: ANA, taken: handled[0], solved: handled[1] } });
    }
    for (const [order, [checkType, port, usualMs]] of seed.checks.entries()) {
      const id = checks.length + 1;
      checks.push({
        id, assetId: device.id, type: checkType, port, path: checkType === 'HTTP' ? '/' : null, tls: checkType === 'HTTP' || checkType === 'TLS_EXPIRY',
        intervalSeconds: order === 0 ? 10 : checkType === 'TLS_EXPIRY' ? 3600 : 30, timeoutMs: 3000, failureThreshold: order === 0 ? 2 : 3, enabled: true,
        since: Math.round(start + id * 3700), usualMs,
        gaps: seed.pausedDaysAgo === undefined ? [] : [{ from: opened - seed.pausedDaysAgo * DAY, to: null }],
      });
    }
    devices.push(device);
  }
  return { devices, checks, past: past.sort((a, b) => a.from - b.from) };
}

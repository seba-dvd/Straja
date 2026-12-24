import type { AssetType, CheckRequest, CheckStatusView, CheckType, Incident } from '../api/types';

/** Ports people meet at home, by the name they know. */
const PORTS: Record<number, string> = {
  22: 'SSH remote login', 53: 'DNS', 80: 'Web port', 443: 'Secure web port', 445: 'Windows file sharing',
  3389: 'Remote Desktop', 631: 'Printer', 9100: 'Printer', 8080: 'Web port',
};

export function checkName(check: Pick<CheckRequest, 'type' | 'port' | 'path'>): string {
  if (check.type === 'PING') return 'Switched on (ping)';
  if (check.type === 'HTTP') {
    const path = check.path && check.path !== '/' ? ` ${check.path}` : '';
    return `Web page${path} (port ${check.port})`;
  }
  if (check.type === 'TLS_EXPIRY') return `Security certificate (port ${check.port})`;
  const known = check.port === null ? undefined : PORTS[check.port];
  return known ? `${known} (port ${check.port})` : `Port ${check.port}`;
}

/** Why a check is not fine, as a sentence. */
export function problem(check: Pick<CheckStatusView, 'type' | 'port' | 'path' | 'currentStatus'>): string {
  if (check.type === 'PING') return check.currentStatus === 'DOWN' ? 'Does not answer ping' : 'Answers ping slowly';
  const name = checkName(check);
  if (check.type === 'TLS_EXPIRY') return check.currentStatus === 'DOWN' ? `${name} is not valid` : `${name} expires soon`;
  return check.currentStatus === 'DOWN' ? `${name} does not answer` : `${name} answers slowly`;
}

/** The services write short technical titles; people get a sentence with the device's name. */
export function incidentTitle(incident: Pick<Incident, 'type' | 'assetName' | 'title' | 'resolvedAt'>): string {
  const name = incident.assetName;
  if (!name) return incident.title;
  const solved = incident.resolvedAt !== null;
  if (incident.type === 'ASSET_DOWN') return `${name} ${solved ? 'was' : 'is'} offline`;
  if (incident.type === 'TLS_EXPIRING') return `The certificate of ${name} ${solved ? 'was about to expire' : 'expires soon'}`;
  return `${name} opened a new port`;
}

/** The same limits as the services use. */
export function riskWords(score: number | null): { level: 'high' | 'medium' | 'low' | 'unknown'; text: string } {
  if (score === null) return { level: 'unknown', text: 'Not checked yet' };
  if (score >= 75) return { level: 'high', text: 'Dangerous' };
  return score >= 25 ? { level: 'medium', text: 'Suspicious' } : { level: 'low', text: 'Low risk' };
}

export const actorName = (actor: string) => (actor === 'straja' || /^(client:)?[a-z]+-service$/.test(actor) ? 'Straja' : actor);

export function greeting(hour: number): string {
  if (hour < 5) return 'Good night';
  if (hour < 12) return 'Good morning';
  return hour < 18 ? 'Good afternoon' : 'Good evening';
}

export interface Probe { value: string; text: string; check: { type: CheckType; port: number | null; path: string | null; tls: boolean } | null }

/** The first check offered while adding a device, so nobody has to know port numbers. */
export const PROBES: readonly Probe[] = [
  { value: 'ping', text: 'It is switched on (ping)', check: { type: 'PING', port: null, path: null, tls: false } },
  { value: 'router', text: 'Its settings page (port 80)', check: { type: 'TCP', port: 80, path: null, tls: false } },
  { value: 'https', text: 'Its web page (https)', check: { type: 'HTTP', port: 443, path: '/', tls: true } },
  { value: 'http', text: 'Its web page (http)', check: { type: 'HTTP', port: 80, path: '/', tls: false } },
  { value: 'ssh', text: 'Remote login, SSH (Linux, Raspberry Pi)', check: { type: 'TCP', port: 22, path: null, tls: false } },
  { value: 'files', text: 'File sharing (Windows PC, NAS)', check: { type: 'TCP', port: 445, path: null, tls: false } },
  { value: 'port', text: 'Another port', check: { type: 'TCP', port: 0, path: null, tls: false } },
  { value: 'later', text: 'I will choose later', check: null },
];
export const DEFAULT_PROBE: Record<AssetType, string> = { ROUTER: 'ping', WEBSITE: 'https', SERVER: 'ping', VM: 'ssh', IOT: 'ping' };

const IPV4 = /^((25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)(\.(?!$)|$)){4}$/;
/** Good enough to offer a lookup; the server decides what is a valid public address. */
export const looksLikeIp = (text: string) => IPV4.test(text) || (/^[0-9a-f:.]+$/i.test(text) && text.split(':').length > 2);

const COUNTRIES = new Intl.DisplayNames('en', { type: 'region' });
export function country(code: string | null): string | null {
  if (!code) return null;
  try {
    return COUNTRIES.of(code) ?? code;
  } catch {
    return code;
  }
}

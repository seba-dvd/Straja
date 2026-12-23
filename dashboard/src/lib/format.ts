import type { CheckRequest } from '../api/types';

const LABELS: Record<string, string> = {
  UP: 'Up', DOWN: 'Down', DEGRADED: 'Degraded', UNKNOWN: 'No data',
  SERVER: 'Server', WEBSITE: 'Website', ROUTER: 'Router', IOT: 'IoT device', VM: 'Virtual machine',
  HOME: 'Home', CLOUD: 'Cloud',
  LOW: 'Low', MEDIUM: 'Medium', HIGH: 'High', CRITICAL: 'Critical', INFO: 'Info',
  OPEN: 'Open', ACKNOWLEDGED: 'Acknowledged', RESOLVED: 'Resolved', AUTO_RESOLVED: 'Recovered on its own',
  OPENED: 'Opened', DEDUPLICATED: 'Seen again', COMMENTED: 'Commented',
  HTTP: 'HTTP', TCP: 'TCP port', TLS_EXPIRY: 'TLS certificate',
  ASSET_DOWN: 'Asset down', TLS_EXPIRING: 'Certificate expiring', NEW_OPEN_PORT: 'New open port',
  TELEGRAM: 'Telegram', EMAIL: 'Email', SENT: 'Sent', FAILED: 'Failed', SKIPPED: 'Not sent',
  MONITOR: 'Monitoring', PROBE: 'Probe', HONEYPOT: 'Honeypot',
  VIEWER: 'Viewer', ANALYST: 'Analyst', ADMIN: 'Admin',
};

export const label = (value: string) => LABELS[value] ?? value;

export const plural = (count: number, one: string, many = `${one}s`) => `${count} ${count === 1 ? one : many}`;

export function duration(ms: number): string {
  const seconds = Math.max(0, Math.round(ms / 1000));
  if (seconds < 60) return `${seconds}s`;
  const minutes = Math.floor(seconds / 60);
  if (minutes < 60) return seconds % 60 && minutes < 10 ? `${minutes}m ${seconds % 60}s` : `${minutes}m`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return minutes % 60 ? `${hours}h ${minutes % 60}m` : `${hours}h`;
  const days = Math.floor(hours / 24);
  return hours % 24 ? `${days}d ${hours % 24}h` : `${days}d`;
}

export function ago(iso: string, now: number): string {
  const elapsed = now - Date.parse(iso);
  return elapsed < 5000 ? 'just now' : `${duration(elapsed)} ago`;
}

const DATE_TIME = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'medium' });
export const dateTime = (iso: string) => DATE_TIME.format(new Date(iso));

/** Never rounds an imperfect figure up to 100%. */
export function percent(value: number | null): string {
  if (value === null) return 'No data';
  return value === 100 ? '100%' : `${(Math.floor(value * 100) / 100).toFixed(2)}%`;
}

export const milliseconds = (value: number) => (value < 10 ? `${Number(value.toFixed(1))} ms` : `${Math.round(value)} ms`);

export function checkName(check: Pick<CheckRequest, 'type' | 'port' | 'path'>): string {
  if (check.type === 'HTTP') return `HTTP :${check.port}${check.path ?? ''}`;
  return check.type === 'TCP' ? `TCP :${check.port}` : `TLS certificate :${check.port}`;
}

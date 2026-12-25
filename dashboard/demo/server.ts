import type {
  Alert, Asset, AssetRequest, AssetStatus, AttackEvent, AttackStatus, AttackWindow, Check, CheckRequest, Incident, IncidentEvent, IntelStatus,
  OverallStatus, Page, Severity, TimeWindow,
} from '../src/api/types';
import { FINDINGS, practiceEvents, reputations, RULES, summarize } from './attack';
import { furnish, type Device } from './home';
import { lastRun, latency, latestResults, stateOf, uptime, type Span, type WatchedCheck } from './watch';

/** The same as in monitor-service: a device that stays offline is reported again. */
const REPEAT_MS = 5 * 60_000;
const SEVERITY = { LOW: 'MEDIUM', MEDIUM: 'HIGH', HIGH: 'CRITICAL' } as const;
const MONITOR = 'monitor-service';
const STRAJA = 'straja';
const VISITOR = 'visitor';
const HOST = /^[A-Za-z0-9]([A-Za-z0-9.:-]*[A-Za-z0-9])?$/;
const USUAL_MS = { PING: 4, TCP: 9, HTTP: 70, TLS_EXPIRY: 60 };
const NO_CONTENT = 204;

class Problem extends Error {
  readonly status: number;
  readonly errors?: Record<string, string>;
  constructor(status: number, detail: string, errors?: Record<string, string>) {
    super(detail);
    this.status = status;
    this.errors = errors;
  }
}

const iso = (at: number) => new Date(at).toISOString();

/** What the demo bar tells about the outage that the visitor caused. */
export interface Outage {
  deviceId: number;
  name: string;
  /** checking: too few failures for an incident. returning: plugged in, but not checked again. solved: the visitor closed the incident before that. */
  phase: 'checking' | 'alarm' | 'returning' | 'solved';
  incidentId: number | null;
  /** Seconds between two checks. */
  every: number;
}

/**
 * Straja's API inside the page: made-up devices, checks and attacks, and the same rules as the services for what
 * follows from them. It keeps everything in memory, so a reload starts again.
 */
export class DemoServer {
  private readonly now: () => number;
  private readonly devices: Device[];
  private checks: WatchedCheck[];
  private incidents: Incident[] = [];
  private events: IncidentEvent[] = [];
  private alerts: (Alert & { incidentId: number })[] = [];
  private attacks: AttackEvent[] = [];
  private readonly known;
  private readonly signalled = new Map<number, number>();
  private unplugged: { deviceId: number; span: Span; raised: boolean } | null = null;
  private lastId = 1000;

  constructor(now: () => number = Date.now) {
    this.now = now;
    const { devices, checks, past } = furnish(now());
    this.devices = devices;
    this.checks = checks;
    this.known = reputations(now());
    for (const { device, from, to, handled } of past) {
      const first = checks.find((check) => check.assetId === device.id);
      if (!first) continue;
      const evidence = `${first.type} check failed ${first.failureThreshold} times in a row`;
      const incident = this.raiseDown(device, evidence, from + first.intervalSeconds * 1000);
      for (let at = from + REPEAT_MS; at < to; at += REPEAT_MS) this.raiseDown(device, evidence, at);
      if (handled) {
        incident.ackedAt = iso(from + 9 * 60_000);
        this.record(incident, handled.by, 'ACKNOWLEDGED', handled.taken, from + 9 * 60_000);
        this.record(incident, handled.by, 'COMMENTED', handled.solved, to - 60_000);
      }
      this.close(incident, MONITOR, 'No failing checks any more', to);
      this.message(incident, 'RESOLVED', to);
    }
  }

  /** Replaces fetch. Nothing is ever sent anywhere. */
  readonly fetch = (path: string, init: { method?: string; body?: string } = {}): Promise<Response> => {
    let status = 200;
    let body: unknown;
    try {
      this.advance();
      body = this.answer(init.method ?? 'GET', new URL(path, 'http://demo.invalid'), init.body === undefined ? undefined : JSON.parse(init.body));
      if (body === undefined) status = NO_CONTENT;
    } catch (error) {
      if (!(error instanceof Problem)) throw error;
      status = error.status;
      body = { detail: error.message, errors: error.errors };
    }
    return Promise.resolve(new Response(status === NO_CONTENT ? null : JSON.stringify(body), { status }));
  };

  /** Opens and closes the incidents that are due, like the reconciler of monitor-service. True when one changed. */
  advance(): boolean {
    const now = this.now();
    let changed = false;
    for (const device of this.devices) {
      const failing = !device.enabled ? [] : this.checksOf(device.id)
        .map((check) => ({ check, ...stateOf(check, device.outages, now) })).filter((state) => state.failing);
      const worst = failing.toSorted((a, b) => b.failures - a.failures)[0];
      const last = this.signalled.get(device.id);
      if (worst && (last === undefined || now - last >= REPEAT_MS)) {
        const { check, failures, message } = worst;
        this.raiseDown(device, `${check.type} check${check.port === null ? '' : ` on port ${check.port}`} failed ${failures} times in a row: ${message}`, now);
        this.signalled.set(device.id, now);
        if (this.unplugged?.deviceId === device.id) this.unplugged.raised = true;
        changed = true;
      } else if (!worst && last !== undefined) {
        this.signalled.delete(device.id);
        this.recover(device.id, device.enabled ? 'No failing checks any more' : 'Monitoring of the asset was disabled', now);
        changed = true;
      }
    }
    if (this.unplugged && this.unplugged.span.to !== null && !this.signalled.has(this.unplugged.deviceId)) {
      this.unplugged = null;
      changed = true;
    }
    return changed;
  }

  /** Devices that the visitor can unplug: watched, and with a check that would notice it. */
  watched(): { id: number; name: string }[] {
    return this.devices.filter((device) => device.enabled && this.checksOf(device.id).some((check) => check.enabled)).map(({ id, name }) => ({ id, name }));
  }

  unplug(deviceId: number) {
    const device = this.device(deviceId);
    const now = this.now();
    // The newest check already fails, so that something happens at once.
    const last = Math.max(...this.checksOf(deviceId).map((check) => (check.enabled ? (lastRun(check, now) ?? now) : 0)));
    const span: Span = { from: last, to: null };
    device.outages.push(span);
    this.unplugged = { deviceId, span, raised: false };
    this.advance();
  }

  plugIn() {
    if (this.unplugged) this.unplugged.span.to = this.now();
    this.advance();
  }

  outage(): Outage | null {
    if (!this.unplugged) return null;
    const { deviceId, span, raised } = this.unplugged;
    const incident = this.openDown(deviceId);
    return {
      deviceId, name: this.device(deviceId).name, incidentId: incident?.id ?? null,
      phase: span.to !== null ? 'returning' : incident ? 'alarm' : raised ? 'solved' : 'checking',
      every: Math.min(...this.checksOf(deviceId).map((check) => check.intervalSeconds)),
    };
  }

  practised(): boolean {
    return this.attacks.length > 0;
  }

  private answer(method: string, url: URL, body: unknown): unknown {
    const query = url.searchParams;
    const [area, first, second] = url.pathname.replace('/api/', '').split('/');
    const id = Number(first);
    const route = `${method} ${area}`;

    if (route === 'GET assets') {
      if (first === 'status') return page(this.devices.map((device) => this.status(device)), query);
      const device = this.device(id);
      if (second === 'checks') return page(this.checksOf(id).map((check) => this.checkView(check)), query);
      if (second === 'uptime') return { assetId: id, ...uptime(this.checksOf(id), device.outages, query.get('window') as TimeWindow, this.now()) };
      return device;
    }
    if (route === 'POST assets') return second === 'checks' ? this.addCheck(id, body as CheckRequest) : this.addDevice(body as AssetRequest);
    if (route === 'PUT assets') return this.editDevice(id, body as AssetRequest);
    if (route === 'DELETE assets') return this.removeDevice(id);

    if (area === 'checks') {
      const check = this.check(id);
      if (method === 'PUT') return this.editCheck(check, body as CheckRequest);
      if (method === 'DELETE') {
        this.checks = this.checks.filter((other) => other !== check);
        return undefined;
      }
      const { outages } = this.device(check.assetId);
      if (second === 'latency') return latency(check, outages, query.get('window') as TimeWindow, this.now());
      return page(latestResults(check, outages, this.now(), Number(query.get('size'))), query);
    }

    if (area === 'incidents') {
      if (!first) {
        const wanted = (['status', 'severity', 'assetId'] as const).filter((key) => query.has(key));
        const found = this.incidents.filter((incident) => wanted.every((key) => String(incident[key]) === query.get(key)));
        return page(found.sort((a, b) => b.openedAt.localeCompare(a.openedAt) || b.id - a.id), query);
      }
      const incident = this.incident(id);
      if (method === 'POST') return this.respond(incident, second ?? '', (body as { comment: string | null }).comment);
      if (second === 'events') return page(this.events.filter((event) => event.incidentId === id).sort((a, b) => b.createdAt.localeCompare(a.createdAt) || b.id - a.id), query);
      if (second === 'alerts') return page(this.alerts.filter((alert) => alert.incidentId === id), query);
      return incident;
    }

    if (area === 'intel') {
      if (first === 'status') return { lookupsAvailable: true, configured: ['ABUSEIPDB', 'VIRUSTOTAL'], missing: [] } satisfies IntelStatus;
      if (first === 'ip') return this.lookup(decodeURIComponent(second ?? ''));
      return page(this.known, query);
    }

    if (area === 'attacks') {
      if (first === 'practice') return this.practice(method === 'POST');
      const events = query.get('source') === 'SIMULATION' ? this.attacks : [];
      if (first === 'summary') return summarize(events, query.get('window') as AttackWindow, this.now());
      if (first === 'events') return page(events.filter((event) => !query.has('ip') || event.srcIp === query.get('ip')), query);
      return {
        honeypotEnabled: false, honeypotEvents: 0, lastHoneypotEventAt: null, practiceEvents: this.attacks.length, lookupsEnabled: false,
        rules: RULES, rulesProblem: null,
      } satisfies AttackStatus;
    }
    throw new Problem(404, 'The demo does not know this.');
  }

  /* Devices and checks */

  private device(id: number): Device {
    return this.devices.find((device) => device.id === id) ?? notFound();
  }
  private check(id: number): WatchedCheck {
    return this.checks.find((check) => check.id === id) ?? notFound();
  }
  private checksOf(deviceId: number) {
    return this.checks.filter((check) => check.assetId === deviceId);
  }

  private status(device: Device): AssetStatus {
    const states = this.checksOf(device.id).map((check) => ({ check, ...stateOf(check, device.outages, this.now()) }));
    const run = states.filter((state) => state.check.enabled && state.status !== null);
    const overall: OverallStatus = run.length === 0 ? 'UNKNOWN' : run.some((state) => state.failing) ? 'DOWN' : run.some((state) => state.status !== 'UP') ? 'DEGRADED' : 'UP';
    const { id: assetId, name, host, type, criticality, location, enabled } = device;
    return {
      assetId, name, host, type, criticality, location, enabled, overall,
      checks: states.map(({ check, status, failures, failing, lastRun: last }) => ({
        checkId: check.id, type: check.type, port: check.port, path: check.path, enabled: check.enabled, currentStatus: status,
        consecutiveFailures: failures, failureThreshold: check.failureThreshold, failing, lastCheckedAt: last === null ? null : iso(last),
      })),
    };
  }

  private checkView(check: WatchedCheck): Check {
    const state = stateOf(check, this.device(check.assetId).outages, this.now());
    return {
      ...check, currentStatus: state.status, consecutiveFailures: state.failures, lastCheckedAt: state.lastRun === null ? null : iso(state.lastRun),
      nextRunAt: iso((state.lastRun ?? this.now()) + check.intervalSeconds * 1000),
    };
  }

  private addDevice(request: AssetRequest): Asset {
    validateDevice(request);
    const at = iso(this.now());
    const device: Device = { ...request, id: ++this.lastId, createdAt: at, updatedAt: at, outages: [] };
    this.devices.push(device);
    return device;
  }

  private editDevice(id: number, request: AssetRequest): Asset {
    validateDevice(request);
    const device = this.device(id);
    Object.assign(device, request, { updatedAt: iso(this.now()) });
    this.checksOf(id).forEach((check) => this.pauseOrResume(check));
    return device;
  }

  private removeDevice(id: number): undefined {
    this.devices.splice(this.devices.indexOf(this.device(id)), 1);
    this.checks = this.checks.filter((check) => check.assetId !== id);
    this.signalled.delete(id);
    this.recover(id, 'The device was deleted', this.now());
    if (this.unplugged?.deviceId === id) this.unplugged = null;
  }

  private addCheck(assetId: number, request: CheckRequest): Check {
    this.device(assetId);
    const check: WatchedCheck = { ...normalize(request), id: ++this.lastId, assetId, since: this.now(), gaps: [], usualMs: USUAL_MS[request.type] };
    this.checks.push(check);
    this.pauseOrResume(check);
    return this.checkView(check);
  }

  private editCheck(check: WatchedCheck, request: CheckRequest): Check {
    Object.assign(check, normalize(request));
    this.pauseOrResume(check);
    return this.checkView(check);
  }

  private pauseOrResume(check: WatchedCheck) {
    const runs = check.enabled && this.device(check.assetId).enabled;
    const gap = check.gaps.find((span) => span.to === null);
    if (!runs && !gap) check.gaps.push({ from: this.now(), to: null });
    if (runs && gap) gap.to = this.now();
  }

  /* Incidents */

  private incident(id: number): Incident {
    return this.incidents.find((incident) => incident.id === id) ?? notFound();
  }
  private openDown(deviceId: number) {
    return this.incidents.find((incident) => incident.assetId === deviceId && incident.type === 'ASSET_DOWN' && incident.resolvedAt === null);
  }

  private open(incident: Omit<Incident, 'id' | 'status' | 'occurrenceCount' | 'openedAt' | 'lastSeenAt' | 'ackedAt' | 'resolvedAt'>, actor: string, evidence: string, at: number): Incident {
    const opened: Incident = { ...incident, id: ++this.lastId, status: 'OPEN', occurrenceCount: 1, openedAt: iso(at), lastSeenAt: iso(at), ackedAt: null, resolvedAt: null };
    this.incidents.push(opened);
    this.record(opened, actor, 'OPENED', evidence, at);
    return opened;
  }

  private raiseDown(device: Device, evidence: string, at: number): Incident {
    const open = this.openDown(device.id);
    if (open) {
      open.occurrenceCount++;
      open.lastSeenAt = iso(at);
      this.record(open, MONITOR, 'DEDUPLICATED', `Occurrence #${open.occurrenceCount}: ${evidence}`, at);
      return open;
    }
    const severity: Severity = SEVERITY[device.criticality];
    const incident = this.open({
      assetId: device.id, assetName: device.name, source: 'MONITOR', type: 'ASSET_DOWN', severity, title: `Asset ${device.name} is DOWN`,
      mitreTechnique: null, srcIp: null, ruleId: null,
    }, MONITOR, evidence, at);
    this.message(incident, 'OPENED', at);
    return incident;
  }

  private recover(deviceId: number, reason: string, at: number) {
    const incident = this.openDown(deviceId);
    if (!incident) return;
    this.close(incident, MONITOR, reason, at);
    this.message(incident, 'RESOLVED', at);
  }

  private close(incident: Incident, actor: string, reason: string | null, at: number, action: 'RESOLVED' | 'AUTO_RESOLVED' = 'AUTO_RESOLVED') {
    incident.status = 'RESOLVED';
    incident.resolvedAt = iso(at);
    this.record(incident, actor, action, reason, at);
  }

  private respond(incident: Incident, action: string, comment: string | null): Incident {
    const now = this.now();
    if (action === 'comments') this.record(incident, VISITOR, 'COMMENTED', comment, now);
    else if (incident.status === 'RESOLVED') throw new Problem(409, 'This incident is already solved.');
    else if (action === 'ack') {
      incident.status = 'ACKNOWLEDGED';
      incident.ackedAt = iso(now);
      this.record(incident, VISITOR, 'ACKNOWLEDGED', comment, now);
    } else {
      this.close(incident, VISITOR, comment, now, 'RESOLVED');
      if (incident.type !== 'ATTACK' || this.alerts.some((alert) => alert.incidentId === incident.id)) this.message(incident, 'RESOLVED', now);
    }
    return incident;
  }

  private record(incident: Incident, actor: string, action: IncidentEvent['action'], comment: string | null, at: number) {
    this.events.push({ id: ++this.lastId, incidentId: incident.id, actor, action, comment, createdAt: iso(at) });
  }

  private message(incident: Incident, trigger: Alert['trigger'], at: number) {
    this.alerts.push({ id: ++this.lastId, incidentId: incident.id, channel: 'TELEGRAM', trigger, status: 'SENT', detail: null, createdAt: iso(at), sentAt: iso(at) });
  }

  /* Attacks and addresses */

  private practice(start: boolean): undefined {
    const now = this.now();
    for (const incident of this.incidents) {
      if (incident.source === 'SIMULATION' && incident.resolvedAt === null) this.close(incident, STRAJA, 'The practice data was removed', now);
    }
    this.attacks = start ? practiceEvents(now) : [];
    if (!start) return;
    for (const { rule: ruleId, ip, evidence } of FINDINGS) {
      const rule = RULES.find((candidate) => candidate.id === ruleId);
      if (!rule) continue;
      const incident = this.open({
        assetId: null, assetName: null, source: 'SIMULATION', type: 'ATTACK', severity: rule.severity, title: `Practice: ${rule.title} from ${ip}`,
        mitreTechnique: rule.mitre, srcIp: ip, ruleId,
      }, STRAJA, evidence, now);
      if (rule.sendsMessage) this.message(incident, 'OPENED', now);
    }
  }

  private lookup(ip: string) {
    const found = this.known.find((item) => item.ip === ip);
    // Never a verdict about an address that may belong to someone.
    if (!found) throw new Problem(422, 'The demo knows only made-up addresses. Choose one from the list below.');
    return found;
  }
}

function notFound(): never {
  throw new Problem(404, 'This item no longer exists.');
}

function page<T>(all: T[], query: URLSearchParams): Page<T> {
  const size = Number(query.get('size') ?? 20);
  const number = Number(query.get('page') ?? 0);
  return { content: all.slice(number * size, (number + 1) * size), page: number, size, totalElements: all.length, totalPages: Math.ceil(all.length / size) };
}

function validateDevice({ name, host }: AssetRequest) {
  const errors = { ...(!name && { name: 'must not be blank' }), ...(!HOST.test(host) && { host: 'must be a hostname or IP address' }) };
  if (Object.keys(errors).length > 0) throw new Problem(400, 'Some fields are not valid.', errors);
}

function normalize(request: CheckRequest): CheckRequest {
  if (request.timeoutMs >= request.intervalSeconds * 1000) throw new Problem(422, 'The wait for an answer must be shorter than the time between two checks.');
  const usual = request.type === 'PING' ? null : request.type === 'HTTP' && !request.tls ? 80 : 443;
  return { ...request, port: request.port ?? usual, path: request.type === 'HTTP' ? (request.path ?? '/') : null };
}

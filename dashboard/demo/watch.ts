import type { Check, CheckResult, CheckStatus, LatencyPoint, TimeWindow } from '../src/api/types';

/** A period in milliseconds, without its last moment. No end: it goes on. */
export interface Span { from: number; to: number | null }

/** The check as the API shows it, without what follows from its results, plus what the results are made of. */
export interface WatchedCheck extends Omit<Check, 'currentStatus' | 'consecutiveFailures' | 'lastCheckedAt' | 'nextRunAt'> {
  /** When the first result came. */
  since: number;
  /** Periods in which the check or its device was paused. */
  gaps: Span[];
  /** Usual response time. */
  usualMs: number;
}

const MINUTE = 60_000;
export const HOUR = 60 * MINUTE;
export const DAY = 24 * HOUR;
/** The same periods and columns as in monitor-service. */
const WINDOWS: Record<TimeWindow, { length: number; bucket: number }> = {
  '1h': { length: HOUR, bucket: MINUTE },
  '24h': { length: DAY, bucket: 15 * MINUTE },
  '7d': { length: 7 * DAY, bucket: 2 * HOUR },
  '30d': { length: 30 * DAY, bucket: 8 * HOUR },
};
const SAMPLES_PER_BUCKET = 20;
const MAX_FAILURES_COUNTED = 1000;

const covers = (span: Span, at: number) => at >= span.from && (span.to === null || at < span.to);
export const inside = (spans: Span[], at: number) => spans.some((span) => covers(span, at));

/** The same number between 0 and 1 for the same seed, so history does not change between two looks at it. */
function noise(seed: number): number {
  let x = Math.imul(seed ^ (seed >>> 15), 0x2c1b3c6d);
  x = Math.imul(x ^ (x >>> 12), 0x297a2d39);
  return ((x ^ (x >>> 15)) >>> 0) / 2 ** 32;
}

const step = (check: WatchedCheck) => check.intervalSeconds * 1000;
/** Results come at fixed moments, so any period can be computed without storing one. */
const nextRun = (check: WatchedCheck, at: number) => {
  const offset = check.since % step(check);
  return Math.max(check.since, Math.ceil((at - offset) / step(check)) * step(check) + offset);
};

/** The newest result up to that moment, or null when there is none yet. */
export function lastRun(check: WatchedCheck, at: number): number | null {
  let run = nextRun(check, at + 1) - step(check);
  for (let gap = check.gaps.find((g) => covers(g, run)); gap; gap = check.gaps.find((g) => covers(g, run))) {
    run = nextRun(check, gap.from) - step(check);
  }
  return run < check.since ? null : run;
}

/** Results from one moment up to, not including, another. */
function count(check: WatchedCheck, from: number, to: number): number {
  const all = (a: number, b: number) => (b <= a ? 0 : Math.max(0, Math.round((nextRun(check, b) - nextRun(check, a)) / step(check))));
  return check.gaps.reduce((sum, gap) => sum - all(Math.max(from, gap.from), Math.min(to, gap.to ?? to)), all(from, to));
}

const countDown = (check: WatchedCheck, outages: Span[], from: number, to: number) =>
  outages.reduce((sum, outage) => sum + count(check, Math.max(from, outage.from), Math.min(to, outage.to ?? to)), 0);

function responseTime(check: WatchedCheck, at: number): number {
  const seed = Math.floor(at / 1000) * 31 + check.id;
  const evening = 0.2 * Math.max(0, Math.sin(((at % DAY) / DAY) * 2 * Math.PI - Math.PI));
  const spike = noise(seed + 7) > 0.985 ? 2.5 : 1;
  return Math.max(1, Math.round(check.usualMs * (0.75 + 0.5 * noise(seed) + evening) * spike));
}

const FAILURE = (check: WatchedCheck) => (check.type === 'PING' ? 'No answer to ping' : `No answer within ${check.timeoutMs} ms`);
function success(check: WatchedCheck, latency: number, at: number): string {
  if (check.type === 'PING') return `Answered ping in ${latency} ms`;
  if (check.type === 'HTTP') return `HTTP 200 in ${latency} ms`;
  if (check.type === 'TCP') return `TCP connect to port ${check.port} in ${latency} ms`;
  return `Certificate expires in ${Math.floor((check.since + 113 * DAY - at) / DAY)} days`;
}

function result(check: WatchedCheck, outages: Span[], at: number): CheckResult {
  const down = inside(outages, at);
  const latencyMs = down ? null : responseTime(check, at);
  return {
    id: Math.floor(at / 1000), checkId: check.id, status: down ? 'DOWN' : 'UP', latencyMs,
    message: latencyMs === null ? FAILURE(check) : success(check, latencyMs, at),
    checkedAt: new Date(at).toISOString(),
  };
}

/** Newest first. */
export function latestResults(check: WatchedCheck, outages: Span[], now: number, size: number): CheckResult[] {
  const results: CheckResult[] = [];
  for (let run = lastRun(check, now); run !== null && results.length < size; run = lastRun(check, run - 1)) {
    results.push(result(check, outages, run));
  }
  return results;
}

export interface CheckState { status: CheckStatus | null; failures: number; failing: boolean; message: string | null; lastRun: number | null }

export function stateOf(check: WatchedCheck, outages: Span[], now: number): CheckState {
  const last = lastRun(check, now);
  if (last === null) return { status: null, failures: 0, failing: false, message: null, lastRun: null };
  let failures = 0;
  for (let run: number | null = last; run !== null && inside(outages, run) && failures < MAX_FAILURES_COUNTED; run = lastRun(check, run - 1)) failures++;
  const { status, message } = result(check, outages, last);
  return { status, failures, failing: check.enabled && failures >= check.failureThreshold, message, lastRun: last };
}

export function uptime(checks: WatchedCheck[], outages: Span[], window: TimeWindow, now: number) {
  const from = now - WINDOWS[window].length;
  const total = checks.reduce((sum, check) => sum + count(check, from, now + 1), 0);
  const down = checks.reduce((sum, check) => sum + countDown(check, outages, from, now + 1), 0);
  return { window, uptimePercent: total === 0 ? null : Math.round((10_000 * (total - down)) / total) / 100, totalResults: total, downResults: down };
}

export function latency(check: WatchedCheck, outages: Span[], window: TimeWindow, now: number) {
  const { length, bucket } = WINDOWS[window];
  const from = now - length;
  const points: LatencyPoint[] = [];
  for (let start = Math.floor(from / bucket) * bucket; start <= now; start += bucket) {
    const first = Math.max(start, from);
    const end = Math.min(start + bucket, now + 1);
    const totalResults = count(check, first, end);
    if (totalResults === 0) continue;
    const stride = Math.ceil(totalResults / SAMPLES_PER_BUCKET) * step(check);
    const times: number[] = [];
    for (let run = nextRun(check, first); run < end; run += stride) {
      if (!inside(outages, run) && !inside(check.gaps, run)) times.push(responseTime(check, run));
    }
    points.push({
      at: new Date(start).toISOString(),
      avgLatencyMs: times.length === 0 ? null : Math.round((10 * times.reduce((a, b) => a + b, 0)) / times.length) / 10,
      maxLatencyMs: times.length === 0 ? null : Math.max(...times),
      totalResults, downResults: countDown(check, outages, first, end),
    });
  }
  return { checkId: check.id, window, from: new Date(from).toISOString(), to: new Date(now).toISOString(), bucketSeconds: bucket / 1000, points };
}

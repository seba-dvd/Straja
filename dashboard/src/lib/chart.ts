import type { LatencyPoint, LatencySeries, TimeWindow } from '../api/types';

/** Splits the series where buckets are missing or had no successful result, so the line never bridges an outage. */
export function segments(series: LatencySeries): LatencyPoint[][] {
  const result: LatencyPoint[][] = [];
  let previous = Number.NaN;
  for (const point of series.points) {
    if (point.avgLatencyMs === null) {
      previous = Number.NaN;
      continue;
    }
    const at = Date.parse(point.at);
    // Checks can run less often than one bucket, so tolerate a single empty one.
    if (at - previous <= series.bucketSeconds * 2000) result.at(-1)?.push(point);
    else result.push([point]);
    previous = at;
  }
  return result;
}

/** Round axis steps from 0 to at least max: 1, 2 or 5 times a power of ten. */
export function ticks(max: number, count = 4): number[] {
  const raw = Math.max(max, 1) / count;
  const power = 10 ** Math.floor(Math.log10(raw));
  const step = [1, 2, 5, 10].map((factor) => factor * power).find((candidate) => candidate >= raw) ?? raw;
  const values = [0];
  while ((values.at(-1) ?? 0) < max || values.length < 2) values.push(Number((values.length * step).toPrecision(6)));
  return values;
}

export function timeLabel(at: number, window: TimeWindow): string {
  const options: Intl.DateTimeFormatOptions =
    window === '7d' || window === '30d'
      ? { day: 'numeric', month: 'short' }
      : { hour: '2-digit', minute: '2-digit' };
  return new Intl.DateTimeFormat('en-GB', options).format(at);
}

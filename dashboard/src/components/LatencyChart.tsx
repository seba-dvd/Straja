import { useEffect, useRef, useState, type KeyboardEvent, type PointerEvent } from 'react';
import type { LatencySeries } from '../api/types';
import { segments, ticks, timeLabel } from '../lib/chart';
import { dateTime, milliseconds, plural } from '../lib/format';

const HEIGHT = 240;
const PAD = { top: 14, right: 12, bottom: 28, left: 56 };

/** Mean latency per bucket as one line, with buckets that contain failures marked along the baseline. */
export function LatencyChart({ series }: { series: LatencySeries }) {
  const box = useRef<HTMLDivElement>(null);
  const [width, setWidth] = useState(640);
  const [hover, setHover] = useState<number | null>(null);

  useEffect(() => {
    if (!box.current) return;
    const observer = new ResizeObserver(([entry]) => {
      if (entry) setWidth(Math.max(240, entry.contentRect.width));
    });
    observer.observe(box.current);
    return () => observer.disconnect();
  }, []);

  const { points } = series;
  if (points.length === 0) {
    return <p className="chart-empty">No results in this period yet. The first ones appear after the check has run.</p>;
  }

  const from = Date.parse(series.from);
  const to = Date.parse(series.to);
  const bucket = series.bucketSeconds * 1000;
  const yTicks = ticks(Math.max(0, ...points.map((point) => point.avgLatencyMs ?? 0)));
  const yMax = yTicks.at(-1) ?? 1;
  const plotWidth = width - PAD.left - PAD.right;
  const plotHeight = HEIGHT - PAD.top - PAD.bottom;
  const base = PAD.top + plotHeight;
  const x = (at: number) => PAD.left + Math.min(1, Math.max(0, (at + bucket / 2 - from) / (to - from))) * plotWidth;
  const y = (value: number) => base - (value / yMax) * plotHeight;
  const xOf = (index: number) => x(Date.parse(points[index]?.at ?? series.from));

  const tickCount = width < 480 ? 3 : 6;
  const xTicks = Array.from({ length: tickCount }, (_, i) => from + ((to - from) * (i + 0.5)) / tickCount);
  const active = hover !== null && hover < points.length ? hover : null;
  const point = active === null ? undefined : points[active];
  const failures = points.reduce((sum, p) => sum + p.downResults, 0);

  const onMove = (event: PointerEvent<SVGSVGElement>) => {
    const at = event.clientX - event.currentTarget.getBoundingClientRect().left;
    let nearest = 0;
    points.forEach((_, i) => {
      if (Math.abs(xOf(i) - at) < Math.abs(xOf(nearest) - at)) nearest = i;
    });
    setHover(nearest);
  };
  const onKeyDown = (event: KeyboardEvent) => {
    const step = { ArrowLeft: -1, ArrowRight: 1 }[event.key];
    if (!step) return;
    event.preventDefault();
    setHover(Math.min(points.length - 1, Math.max(0, (active ?? (step > 0 ? -1 : points.length)) + step)));
  };

  return (
    <figure className="chart">
      <div ref={box} className="chart-plot">
        <svg
          width={width}
          height={HEIGHT}
          tabIndex={0}
          role="img"
          aria-label={`Latency over the last ${series.window}, ${plural(failures, 'failed check')}. Use the arrow keys to read values.`}
          onPointerMove={onMove}
          onPointerDown={onMove}
          onPointerLeave={() => setHover(null)}
          onBlur={() => setHover(null)}
          onKeyDown={onKeyDown}
        >
          {yTicks.map((tick) => (
            <g key={tick}>
              <line className="grid" x1={PAD.left} x2={width - PAD.right} y1={y(tick)} y2={y(tick)} />
              <text x={PAD.left - 8} y={y(tick) + 4} textAnchor="end">{milliseconds(tick)}</text>
            </g>
          ))}
          {xTicks.map((tick) => (
            <text key={tick} x={PAD.left + ((tick - from) / (to - from)) * plotWidth} y={HEIGHT - 8} textAnchor="middle">
              {timeLabel(tick, series.window)}
            </text>
          ))}
          {points.map((p, i) => p.downResults > 0 && (
            <rect key={p.at} className="failure" x={xOf(i) - 2} y={base - 14} width={4} height={14} rx={1} />
          ))}
          {segments(series).map((segment) => {
            const coordinates = segment.map((p) => `${x(Date.parse(p.at))},${y(p.avgLatencyMs ?? 0)}`);
            return segment.length === 1 ? (
              <circle key={segment[0]?.at} className="dot" cx={coordinates[0]?.split(',')[0]} cy={coordinates[0]?.split(',')[1]} r={3} />
            ) : (
              <polyline key={segment[0]?.at} className="line" points={coordinates.join(' ')} />
            );
          })}
          {active !== null && (
            <>
              <line className="crosshair" x1={xOf(active)} x2={xOf(active)} y1={PAD.top} y2={base} />
              {point?.avgLatencyMs != null && <circle className="dot dot-active" cx={xOf(active)} cy={y(point.avgLatencyMs)} r={5} />}
            </>
          )}
        </svg>
        {active !== null && point && (
          <div className="tooltip" role="status" style={xOf(active) > width / 2 ? { right: width - xOf(active) + 12 } : { left: xOf(active) + 12 }}>
            <strong>{point.avgLatencyMs === null ? 'No answer' : milliseconds(point.avgLatencyMs)}</strong>
            <span>{dateTime(point.at)}</span>
            {point.maxLatencyMs !== null && <span>Slowest {milliseconds(point.maxLatencyMs)}</span>}
            <span>{point.downResults > 0 ? `${point.downResults} of ${plural(point.totalResults, 'check')} failed` : `${plural(point.totalResults, 'check')}, none failed`}</span>
          </div>
        )}
      </div>
      <figcaption>
        <span>Average latency per {series.bucketSeconds < 3600 ? plural(series.bucketSeconds / 60, 'minute') : plural(series.bucketSeconds / 3600, 'hour')}.</span>
        {failures > 0 && <span className="failure-key">Red marks: failed checks</span>}
      </figcaption>
      <details>
        <summary>Show as a table</summary>
        <div className="scroll table-tall">
          <table>
            <thead><tr><th>Time</th><th className="num">Average</th><th className="num">Slowest</th><th className="num">Failed</th></tr></thead>
            <tbody>
              {points.toReversed().map((p) => (
                <tr key={p.at}>
                  <td>{dateTime(p.at)}</td>
                  <td className="num">{p.avgLatencyMs === null ? 'No answer' : milliseconds(p.avgLatencyMs)}</td>
                  <td className="num">{p.maxLatencyMs === null ? '' : milliseconds(p.maxLatencyMs)}</td>
                  <td className="num">{p.downResults} of {p.totalResults}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </figure>
  );
}

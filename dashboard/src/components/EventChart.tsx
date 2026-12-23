import { useState, type KeyboardEvent, type PointerEvent } from 'react';
import type { AttackSummary, AttackWindow } from '../api/types';
import { ticks, timeLabel } from '../lib/chart';
import { dateTime, duration, plural } from '../lib/format';
import { useWidth } from '../lib/useWidth';

const HEIGHT = 200;
const PAD = { top: 14, right: 8, bottom: 28, left: 44 };
const GAP = 2;

/** Recorded actions per time bucket, one column each. */
export function EventChart({ summary, window }: { summary: AttackSummary; window: AttackWindow }) {
  const { box, width } = useWidth();
  const [hover, setHover] = useState<number | null>(null);
  const { timeline } = summary;
  const yTicks = ticks(Math.max(4, ...timeline.map((point) => point.events)));
  const yMax = yTicks.at(-1) ?? 1;
  const slot = (width - PAD.left - PAD.right) / timeline.length;
  const base = HEIGHT - PAD.bottom;
  const y = (value: number) => base - (value / yMax) * (base - PAD.top);
  const labelEvery = Math.ceil(timeline.length / (width < 480 ? 3 : 6));
  const active = hover === null ? undefined : timeline[hover];
  const middle = PAD.left + ((hover ?? 0) + 0.5) * slot;

  const onMove = (event: PointerEvent<SVGSVGElement>) => {
    const index = Math.floor((event.clientX - event.currentTarget.getBoundingClientRect().left - PAD.left) / slot);
    setHover(Math.min(timeline.length - 1, Math.max(0, index)));
  };
  const onKeyDown = (event: KeyboardEvent) => {
    const step = { ArrowLeft: -1, ArrowRight: 1 }[event.key];
    if (!step) return;
    event.preventDefault();
    setHover(Math.min(timeline.length - 1, Math.max(0, (hover ?? (step > 0 ? -1 : timeline.length)) + step)));
  };

  return (
    <figure className="chart">
      <div ref={box} className="chart-plot">
        <svg
          width={width} height={HEIGHT} tabIndex={0} role="img"
          aria-label={`${plural(summary.events, 'recorded action')} in the last ${window}. Use the arrow keys to read values.`}
          onPointerMove={onMove} onPointerDown={onMove} onPointerLeave={() => setHover(null)}
          onBlur={() => setHover(null)} onKeyDown={onKeyDown}
        >
          {yTicks.map((tick) => (
            <g key={tick}>
              <line className="grid" x1={PAD.left} x2={width - PAD.right} y1={y(tick)} y2={y(tick)} />
              <text x={PAD.left - 8} y={y(tick) + 4} textAnchor="end">{tick}</text>
            </g>
          ))}
          {timeline.map((point, i) => {
            const left = PAD.left + i * slot + GAP / 2;
            const columnWidth = Math.max(1, slot - GAP);
            const radius = Math.min(4, columnWidth / 2, base - y(point.events));
            return (
              <g key={point.at}>
                {point.events > 0 && (
                  <path
                    className={i === hover ? 'column-active' : 'column'}
                    d={`M${left},${base}V${y(point.events) + radius}q0,${-radius} ${radius},${-radius}h${columnWidth - 2 * radius}q${radius},0 ${radius},${radius}V${base}Z`}
                  />
                )}
                {i % labelEvery === Math.floor(labelEvery / 2) && (
                  <text x={left + columnWidth / 2} y={HEIGHT - 8} textAnchor="middle">{timeLabel(Date.parse(point.at), window)}</text>
                )}
              </g>
            );
          })}
        </svg>
        {active && (
          <div className="tooltip" role="status" style={middle > width / 2 ? { right: width - middle + 12 } : { left: middle + 12 }}>
            <strong>{plural(active.events, 'action')}</strong>
            <span>From {dateTime(active.at)}</span>
          </div>
        )}
      </div>
      <figcaption><span>Each column is {duration(summary.bucketSeconds * 1000)}.</span></figcaption>
      <details>
        <summary>Show as a table</summary>
        <div className="scroll table-tall">
          <table>
            <thead><tr><th>From</th><th className="num">Actions</th></tr></thead>
            <tbody>
              {timeline.toReversed().map((point) => <tr key={point.at}><td>{dateTime(point.at)}</td><td className="num">{point.events}</td></tr>)}
            </tbody>
          </table>
        </div>
      </details>
    </figure>
  );
}

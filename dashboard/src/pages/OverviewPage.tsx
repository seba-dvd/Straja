import { ArrowRight } from 'lucide-react';
import { Link } from 'react-router';
import { useActiveIncidents, useAssetStatuses, useIncidents } from '../api/hooks';
import { SEVERITIES, type AssetStatus, type OverallStatus } from '../api/types';
import { useSession } from '../auth/session';
import { AssetIcon } from '../components/AssetIcon';
import { IncidentList } from '../components/IncidentList';
import { WatchScene } from '../components/WatchScene';
import { Ago, LoadError, Skeleton, StatusBadge } from '../components/ui';
import { label, plural } from '../lib/format';
import { greeting, problem } from '../lib/words';
import { useNow } from '../lib/useNow';

const ORDER: OverallStatus[] = ['DOWN', 'DEGRADED', 'UNKNOWN', 'UP'];

function headline(count: Record<OverallStatus, number>, watched: AssetStatus[]): { tone: string; text: string } {
  const only = (status: OverallStatus) => watched.find((asset) => asset.overall === status)?.name;
  if (count.DOWN > 0) return { tone: 'down', text: count.DOWN === 1 ? `${only('DOWN')} is offline` : `${count.DOWN} of ${watched.length} devices are offline` };
  if (count.DEGRADED > 0) return { tone: 'degraded', text: count.DEGRADED === 1 ? `${only('DEGRADED')} needs a look` : `${count.DEGRADED} devices need a look` };
  if (count.UP === 0) return { tone: 'unknown', text: 'Waiting for the first results' };
  return { tone: 'up', text: count.UNKNOWN === 0 ? 'Everything is online' : `${count.UP} online, ${count.UNKNOWN} without data` };
}

function reason(asset: AssetStatus): string {
  const bad = asset.checks.filter((check) => check.enabled && check.currentStatus && check.currentStatus !== 'UP');
  return bad.map(problem).join('. ');
}

export function OverviewPage() {
  const now = useNow();
  const { canEdit, username } = useSession();
  const statuses = useAssetStatuses();
  const active = useActiveIncidents();
  const recent = useIncidents({ size: 6 });

  if (statuses.isPending) return <Skeleton rows={5} />;
  if (!statuses.data) return <LoadError error={statuses.error} retry={() => void statuses.refetch()} />;

  if (statuses.data.length === 0) return <GettingStarted canEdit={canEdit} />;

  const watched = statuses.data.filter((asset) => asset.enabled);
  const paused = statuses.data.length - watched.length;
  const count = { UP: 0, DOWN: 0, DEGRADED: 0, UNKNOWN: 0 };
  for (const asset of watched) count[asset.overall]++;
  const live = watched.length === 0 ? { tone: 'unknown', text: 'Watching is paused' } : headline(count, watched);
  // Old results must never look like good news.
  const { tone, text } = statuses.isError ? { tone: 'unknown', text: 'Straja lost its connection' } : live;
  const attention = watched
    .filter((asset) => asset.overall === 'DOWN' || asset.overall === 'DEGRADED')
    .sort((a, b) => ORDER.indexOf(a.overall) - ORDER.indexOf(b.overall));
  const wall = watched.toSorted((a, b) => ORDER.indexOf(a.overall) - ORDER.indexOf(b.overall) || a.name.localeCompare(b.name));

  return (
    <>
      <section className={`hero hero-${tone}`}>
        <WatchScene tone={tone} />
        <div className="hero-text">
          <p>{greeting(new Date(now).getHours())}, {username}</p>
          <h1>{text}</h1>
          <p>
            {statuses.isError ? `Trying again. The last news was “${live.text}”, ` : 'Updated '}
            <Ago at={new Date(statuses.dataUpdatedAt).toISOString()} now={now} />
            {paused > 0 && `. ${plural(paused, 'device')} paused.`}
          </p>
          <dl className="tally">
            {ORDER.toReversed().filter((status) => count[status] > 0).map((status) => (
              <div key={status}><dd>{count[status]}</dd><dt>{label(status)}</dt></div>
            ))}
          </dl>
        </div>
      </section>

      {attention.length > 0 && (
        <section>
          <h2>Needs attention</h2>
          <ul className="rows">
            {attention.map((asset) => (
              <li key={asset.assetId}>
                <Link className="row" to={`/assets/${asset.assetId}`}>
                  <StatusBadge status={asset.overall} />
                  <span className="row-main"><strong>{asset.name}</strong><small>{reason(asset)}</small></span>
                  <ArrowRight aria-hidden="true" />
                </Link>
              </li>
            ))}
          </ul>
        </section>
      )}

      <section>
        <header className="section-head"><h2>Your devices</h2><Link to="/assets">See all</Link></header>
        <ul className="wall">
          {wall.map((asset) => (
            <li key={asset.assetId}>
              <Link to={`/assets/${asset.assetId}`} className={`tile tile-${asset.overall.toLowerCase()}`}>
                <span className="tile-name"><AssetIcon type={asset.type} /><strong>{asset.name}</strong></span>
                <StatusBadge status={asset.overall} />
              </Link>
            </li>
          ))}
        </ul>
      </section>

      <div className="columns">
        <section>
          <h2>Open now</h2>
          {active.isPending ? <Skeleton rows={2} />
            : !active.data ? <LoadError error={active.error} retry={() => void active.refetch()} />
            : active.data.length === 0 ? <p className="muted">Nothing. Straja tells you here when a device goes offline.</p>
            : (
              <ul className="bars">
                {SEVERITIES.map((severity) => ({ severity, total: active.data.filter((i) => i.severity === severity).length }))
                  .filter(({ total }) => total > 0)
                  .map(({ severity, total }) => (
                    <li key={severity}>
                      <Link to={`/incidents?severity=${severity}`}>{label(severity)}</Link>
                      <span className="bar"><span className={`bar-${severity.toLowerCase()}`} style={{ width: `${(100 * total) / active.data.length}%` }} /></span>
                      <b>{total}</b>
                    </li>
                  ))}
              </ul>
            )}
        </section>
        <section>
          <header className="section-head"><h2>Latest incidents</h2><Link to="/incidents?status=ALL">See all</Link></header>
          {recent.isPending ? <Skeleton rows={3} />
            : !recent.data ? <LoadError error={recent.error} retry={() => void recent.refetch()} />
            : recent.data.content.length === 0 ? <p className="muted">No problems so far.</p>
            : <IncidentList incidents={recent.data.content} now={now} />}
        </section>
      </div>
    </>
  );
}

function GettingStarted({ canEdit }: { canEdit: boolean }) {
  return (
    <section className="start">
      <h1>Let’s watch your first device</h1>
      <p>Straja checks your devices around the clock and tells you when one goes offline.</p>
      <ol>
        <li><strong>Find its address.</strong> Your router’s device list shows one for each device, like <code>192.168.1.20</code>.</li>
        <li><strong>Allow it.</strong> Straja only checks what you own. Put the address in <code>MONITOR_ALLOWED_TARGETS</code> in the <code>.env</code> file and run the start file again.</li>
        <li><strong>Add it here.</strong> Give it a name and say what it is. Straja does the rest.</li>
      </ol>
      {canEdit
        ? <Link className="btn btn-primary btn-lg" to="/assets?new=1">Add your first device</Link>
        : <p className="muted">Ask an analyst or an admin to add the first device.</p>}
    </section>
  );
}

import { ArrowRight } from 'lucide-react';
import { Link } from 'react-router';
import { useActiveIncidents, useAssetStatuses, useIncidents } from '../api/hooks';
import { SEVERITIES, type AssetStatus, type OverallStatus } from '../api/types';
import { useSession } from '../auth/session';
import { IncidentList } from '../components/IncidentList';
import { Ago, LoadError, Skeleton, StatusBadge } from '../components/ui';
import { checkName, label, plural } from '../lib/format';
import { useNow } from '../lib/useNow';

const ORDER: OverallStatus[] = ['DOWN', 'DEGRADED', 'UNKNOWN', 'UP'];

function headline(count: Record<OverallStatus, number>, total: number): { tone: string; text: string } {
  if (count.DOWN > 0) return { tone: 'down', text: count.DOWN === total ? 'Everything is down' : `${count.DOWN} of ${plural(total, 'asset')} down` };
  if (count.DEGRADED > 0) return { tone: 'degraded', text: `${plural(count.DEGRADED, 'asset')} degraded` };
  if (count.UP === 0) return { tone: 'unknown', text: 'Waiting for the first results' };
  return { tone: 'up', text: count.UP === total ? 'All assets are up' : `${count.UP} up, ${count.UNKNOWN} without data` };
}

function reason(asset: AssetStatus): string {
  const bad = asset.checks.filter((check) => check.enabled && check.currentStatus && check.currentStatus !== 'UP');
  return bad
    .map((check) => `${checkName(check)} ${check.currentStatus === 'DOWN' ? `failed ${plural(check.consecutiveFailures, 'time')} in a row` : 'is degraded'}`)
    .join('; ');
}

export function OverviewPage() {
  const now = useNow();
  const { canEdit } = useSession();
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
  const { tone, text } = watched.length === 0 ? { tone: 'unknown', text: 'Monitoring is paused' } : headline(count, watched.length);
  const attention = watched
    .filter((asset) => asset.overall === 'DOWN' || asset.overall === 'DEGRADED')
    .sort((a, b) => ORDER.indexOf(a.overall) - ORDER.indexOf(b.overall));
  const wall = watched.toSorted((a, b) => ORDER.indexOf(a.overall) - ORDER.indexOf(b.overall) || a.name.localeCompare(b.name));

  return (
    <>
      <section className={`hero hero-${tone}`}>
        <div>
          <h1>{text}</h1>
          <p>
            {statuses.isError ? 'Live updates stopped. Last update ' : 'Updated '}
            <Ago at={new Date(statuses.dataUpdatedAt).toISOString()} now={now} />
            {paused > 0 && `. ${plural(paused, 'asset')} paused.`}
          </p>
        </div>
        <dl className="tally">
          {ORDER.toReversed().filter((status) => count[status] > 0).map((status) => (
            <div key={status}><dd>{count[status]}</dd><dt>{label(status)}</dt></div>
          ))}
        </dl>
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
        <header className="section-head"><h2>Watch wall</h2><Link to="/assets">All assets</Link></header>
        <ul className="wall">
          {wall.map((asset) => (
            <li key={asset.assetId}>
              <Link to={`/assets/${asset.assetId}`} className={`tile tile-${asset.overall.toLowerCase()}`}>
                <strong>{asset.name}</strong>
                <StatusBadge status={asset.overall} />
              </Link>
            </li>
          ))}
        </ul>
      </section>

      <div className="columns">
        <section>
          <h2>Active incidents</h2>
          {active.isPending ? <Skeleton rows={2} />
            : !active.data ? <LoadError error={active.error} retry={() => void active.refetch()} />
            : active.data.length === 0 ? <p className="muted">None. Straja opens one when an asset goes down.</p>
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
          <header className="section-head"><h2>Latest incidents</h2><Link to="/incidents?status=ALL">History</Link></header>
          {recent.isPending ? <Skeleton rows={3} />
            : !recent.data ? <LoadError error={recent.error} retry={() => void recent.refetch()} />
            : recent.data.content.length === 0 ? <p className="muted">No incidents so far.</p>
            : <IncidentList incidents={recent.data.content} now={now} />}
        </section>
      </div>
    </>
  );
}

function GettingStarted({ canEdit }: { canEdit: boolean }) {
  return (
    <section className="start">
      <h1>Nothing to watch yet</h1>
      <p>Straja only checks machines you own and have put on its allowlist.</p>
      <ol>
        <li><strong>Allow the host.</strong> Add it to <code>MONITOR_ALLOWED_TARGETS</code> in <code>.env</code> and restart monitor-service. The demo targets <code>demo-nginx</code> and <code>demo-ssh</code> are in the example file.</li>
        <li><strong>Add it as an asset.</strong> Give it a name and say how critical it is.</li>
        <li><strong>Choose what to check.</strong> A web page, a port or a TLS certificate.</li>
      </ol>
      {canEdit
        ? <Link className="btn btn-primary btn-lg" to="/assets?new=1">Add your first asset</Link>
        : <p className="muted">Ask an analyst or an admin to add the first asset.</p>}
    </section>
  );
}

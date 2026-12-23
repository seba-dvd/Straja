import { Plus } from 'lucide-react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { useAssetStatuses } from '../api/hooks';
import type { OverallStatus } from '../api/types';
import { useSession } from '../auth/session';
import { AssetForm } from '../components/AssetForm';
import { Ago, Empty, LoadError, Segmented, Skeleton, StatusBadge } from '../components/ui';
import { checkName, label, plural } from '../lib/format';
import { useNow } from '../lib/useNow';

const FILTERS = ['ALL', 'DOWN', 'DEGRADED', 'UP', 'UNKNOWN'] as const;

export function AssetsPage() {
  const now = useNow();
  const navigate = useNavigate();
  const { canEdit } = useSession();
  const [params, setParams] = useSearchParams();
  const { data, isPending, error, refetch } = useAssetStatuses();

  const set = (key: string, value: string) =>
    setParams((current) => {
      if (value) current.set(key, value);
      else current.delete(key);
      return current;
    }, { replace: true });

  const search = params.get('q') ?? '';
  const status = (params.get('status') ?? 'ALL') as OverallStatus | 'ALL';
  const shown = (data ?? [])
    .filter((asset) => status === 'ALL' || asset.overall === status)
    .filter((asset) => `${asset.name} ${asset.host} ${label(asset.type)}`.toLowerCase().includes(search.trim().toLowerCase()))
    .sort((a, b) => a.name.localeCompare(b.name));
  const add = canEdit && <button className="btn btn-primary" onClick={() => set('new', '1')}><Plus aria-hidden="true" /> Add asset</button>;

  return (
    <>
      <header className="page-head"><h1>Assets</h1>{add}</header>
      {isPending ? <Skeleton rows={5} />
        : !data ? <LoadError error={error} retry={() => void refetch()} />
        : data.length === 0 ? <Empty title="No assets yet" action={add}>Add a server, website or device that you own to start watching it.</Empty>
        : (
          <>
            <div className="filters">
              <input type="search" aria-label="Search assets" placeholder="Name, host or type" value={search} onChange={(event) => set('q', event.target.value)} />
              <Segmented legend="Filter by status" value={status} onChange={(value) => set('status', value === 'ALL' ? '' : value)}
                options={FILTERS.map((value) => ({
                  value,
                  label: value === 'ALL' ? `All ${data.length}` : `${label(value)} ${data.filter((asset) => asset.overall === value).length}`,
                }))} />
            </div>
            {shown.length === 0 ? (
              <Empty title="No matching assets" action={<button className="btn" onClick={() => setParams({}, { replace: true })}>Clear filters</button>}>
                Try another name or status.
              </Empty>
            ) : (
              <ul className="cards">
                {shown.map((asset) => {
                  const last = asset.checks.map((check) => check.lastCheckedAt).filter((at) => at !== null).sort().at(-1);
                  return (
                    <li key={asset.assetId}>
                      <Link to={`/assets/${asset.assetId}`} className={`card tile-${asset.overall.toLowerCase()}`}>
                        <span className="card-top"><strong>{asset.name}</strong><StatusBadge status={asset.overall} /></span>
                        <code>{asset.host}</code>
                        <span className="card-checks">
                          {asset.checks.length === 0 ? 'No checks yet' : asset.checks.map(checkName).slice(0, 2).join(', ')}
                          {asset.checks.length > 2 && ` and ${asset.checks.length - 2} more`}
                        </span>
                        <small>
                          {label(asset.type)}, {label(asset.criticality).toLowerCase()} criticality.{' '}
                          {!asset.enabled ? 'Paused' : last ? <>Checked <Ago at={last} now={now} /></> : 'Not checked yet'}
                        </small>
                      </Link>
                    </li>
                  );
                })}
              </ul>
            )}
            <p className="sr-only" role="status">{plural(shown.length, 'asset')} shown</p>
          </>
        )}
      {canEdit && params.has('new') && (
        <AssetForm onClose={() => set('new', '')} onSaved={(asset) => void navigate(`/assets/${asset.id}?check=new`, { replace: true })} />
      )}
    </>
  );
}

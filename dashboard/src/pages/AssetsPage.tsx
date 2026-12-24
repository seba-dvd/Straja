import { Plus } from 'lucide-react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { useAssetStatuses } from '../api/hooks';
import type { OverallStatus } from '../api/types';
import { useSession } from '../auth/session';
import { AddDevice } from '../components/AssetForm';
import { AssetIcon } from '../components/AssetIcon';
import { Ago, Empty, LoadError, PageTitle, Segmented, Skeleton, StatusBadge } from '../components/ui';
import { label, plural } from '../lib/format';
import { checkName } from '../lib/words';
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
  const add = canEdit && <button className="btn btn-primary" onClick={() => set('new', '1')}><Plus aria-hidden="true" /> Add device</button>;

  return (
    <>
      <header className="page-head"><PageTitle area="devices" />{add}</header>
      {isPending ? <Skeleton rows={5} />
        : !data ? <LoadError error={error} retry={() => void refetch()} />
        : data.length === 0 ? <Empty title="No devices yet" action={add}>Add your router, computer or website, and Straja tells you when it goes offline.</Empty>
        : (
          <>
            <div className="filters">
              <input type="search" aria-label="Search devices" placeholder="Name, address or type" value={search} onChange={(event) => set('q', event.target.value)} />
              <Segmented legend="Filter by status" value={status} onChange={(value) => set('status', value === 'ALL' ? '' : value)}
                options={FILTERS.map((value) => ({
                  value,
                  label: value === 'ALL' ? `All ${data.length}` : `${label(value)} ${data.filter((asset) => asset.overall === value).length}`,
                }))} />
            </div>
            {shown.length === 0 ? (
              <Empty title="No matching devices" action={<button className="btn" onClick={() => setParams({}, { replace: true })}>Clear filters</button>}>
                Try another name or status.
              </Empty>
            ) : (
              <ul className="cards">
                {shown.map((asset) => {
                  const last = asset.checks.map((check) => check.lastCheckedAt).filter((at) => at !== null).sort().at(-1);
                  return (
                    <li key={asset.assetId}>
                      <Link to={`/assets/${asset.assetId}`} className={`card tile-${asset.overall.toLowerCase()}`}>
                        <span className="card-top"><AssetIcon type={asset.type} /><strong>{asset.name}</strong><StatusBadge status={asset.overall} /></span>
                        <code>{asset.host}</code>
                        <span className="card-checks">
                          {asset.checks.length === 0 ? 'No checks yet' : asset.checks.map(checkName).slice(0, 2).join(', ')}
                          {asset.checks.length > 2 && ` and ${asset.checks.length - 2} more`}
                        </span>
                        <small>
                          {label(asset.type)}.{' '}
                          {!asset.enabled ? 'Paused' : last ? <>Checked <Ago at={last} now={now} /></> : 'Not checked yet'}
                        </small>
                      </Link>
                    </li>
                  );
                })}
              </ul>
            )}
            <p className="sr-only" role="status">{plural(shown.length, 'device')} shown</p>
          </>
        )}
      {canEdit && params.has('new') && (
        <AddDevice onClose={() => set('new', '')} onAdded={(asset, watched) => void navigate(`/assets/${asset.id}${watched ? '' : '?check=new'}`, { replace: true })} />
      )}
    </>
  );
}

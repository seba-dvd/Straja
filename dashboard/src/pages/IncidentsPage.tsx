import { useSearchParams } from 'react-router';
import { useIncidents } from '../api/hooks';
import { INCIDENT_STATUSES, SEVERITIES, type IncidentStatus, type Severity } from '../api/types';
import { IncidentList } from '../components/IncidentList';
import { Empty, LoadError, PageTitle, Segmented, Skeleton } from '../components/ui';
import { label, plural } from '../lib/format';
import { useNow } from '../lib/useNow';

const STATUSES = [...INCIDENT_STATUSES, 'ALL'] as const;

export function IncidentsPage() {
  const now = useNow();
  const [params, setParams] = useSearchParams();
  // A link that only names a severity means every status, otherwise start with what is open.
  const requested = params.get('status') as IncidentStatus | 'ALL' | null;
  const status = STATUSES.find((value) => value === requested) ?? (params.has('severity') ? 'ALL' : 'OPEN');
  const severity = SEVERITIES.find((value) => value === params.get('severity'));
  const page = Math.max(0, Number(params.get('page')) || 0);
  const { data, isPending, error, refetch } = useIncidents({ status: status === 'ALL' ? undefined : status, severity, page, size: 20 });

  const show = (next: { status?: string; severity?: string; page?: number }) => {
    const query = new URLSearchParams({ status: next.status ?? status });
    const nextSeverity = next.severity ?? severity;
    if (nextSeverity) query.set('severity', nextSeverity);
    if (next.page) query.set('page', String(next.page));
    setParams(query);
  };

  return (
    <>
      <header className="page-head"><PageTitle area="incidents" /></header>
      <div className="filters">
        <Segmented legend="Filter by status" value={status} onChange={(value) => show({ status: value })}
          options={STATUSES.map((value) => ({ value, label: value === 'ALL' ? 'All' : label(value) }))} />
        <select aria-label="Severity" value={severity ?? ''} onChange={(event) => show({ severity: event.target.value as Severity | '' })}>
          <option value="">Any severity</option>
          {SEVERITIES.map((value) => <option key={value} value={value}>{label(value)}</option>)}
        </select>
      </div>
      {isPending ? <Skeleton rows={5} />
        : !data ? <LoadError error={error} retry={() => void refetch()} />
        : data.content.length === 0 ? (
          <Empty
            title={status === 'OPEN' && !severity ? 'No open incidents' : 'No matching incidents'}
            action={status !== 'ALL' || severity ? <button className="btn" onClick={() => setParams({ status: 'ALL' })}>Show all incidents</button> : undefined}
          >
            {status === 'OPEN' && !severity ? 'Nothing needs you right now. If something goes offline, it shows up here.' : 'Nothing fits these filters.'}
          </Empty>
        ) : (
          <>
            <IncidentList incidents={data.content} now={now} />
            <nav className="pager" aria-label="Pages">
              <button className="btn" disabled={page === 0} onClick={() => show({ page: page - 1 })}>Newer</button>
              <span>{plural(data.totalElements, 'incident')}, page {page + 1} of {data.totalPages}</span>
              <button className="btn" disabled={page + 1 >= data.totalPages} onClick={() => show({ page: page + 1 })}>Older</button>
            </nav>
          </>
        )}
    </>
  );
}

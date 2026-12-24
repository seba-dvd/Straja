import { useQueryClient } from '@tanstack/react-query';
import { ChevronLeft, Pencil, Plus, Trash2 } from 'lucide-react';
import { useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router';
import { useAsset, useAssetStatuses, useChecks, useIncidents, useLatency, useLatestResults, useUptime } from '../api/hooks';
import { TIME_WINDOWS, type Check, type TimeWindow } from '../api/types';
import { useSession } from '../auth/session';
import { EditDevice } from '../components/AssetForm';
import { CheckForm } from '../components/CheckForm';
import { ConfirmRemove } from '../components/ConfirmRemove';
import { IncidentList } from '../components/IncidentList';
import { LatencyChart } from '../components/LatencyChart';
import { Ago, Empty, LoadError, Segmented, Skeleton, StatusBadge } from '../components/ui';
import { duration, label, milliseconds, percent, plural } from '../lib/format';
import { checkName } from '../lib/words';
import { useNow } from '../lib/useNow';

export function AssetPage() {
  const id = Number(useParams().id);
  // A new key per asset resets the selected check and any open dialog.
  return <AssetDetail key={id} id={id} />;
}

type Open = 'edit' | 'remove' | { edit: Check } | { remove: Check } | null;

function AssetDetail({ id }: { id: number }) {
  const now = useNow();
  const navigate = useNavigate();
  const client = useQueryClient();
  const { canEdit, canDelete } = useSession();
  const [params, setParams] = useSearchParams();
  const [open, setOpen] = useState<Open>(null);
  const [selected, setSelected] = useState<number | null>(null);
  const asset = useAsset(id);
  const checks = useChecks(id);
  const status = useAssetStatuses().data?.find((item) => item.assetId === id);
  const incidents = useIncidents({ assetId: id, size: 5 });

  if (asset.isPending) return <Skeleton rows={6} />;
  if (!asset.data) {
    return (
      <>
        <LoadError error={asset.error} retry={() => void asset.refetch()} />
        <Link className="back" to="/assets"><ChevronLeft aria-hidden="true" /> Devices</Link>
      </>
    );
  }

  const { name, host, type, criticality, location, enabled } = asset.data;
  const current = checks.data?.find((check) => check.id === selected) ?? checks.data?.[0];
  const adding = canEdit && params.get('check') === 'new';
  const setAdding = (value: boolean) => setParams(value ? { check: 'new' } : {}, { replace: true });
  const close = () => setOpen(null);
  const addCheck = canEdit && <button className="btn" onClick={() => setAdding(true)}><Plus aria-hidden="true" /> Add check</button>;

  return (
    <>
      <Link className="back" to="/assets"><ChevronLeft aria-hidden="true" /> Devices</Link>
      <header className="page-head">
        <div>
          <h1>{name}</h1>
          <p className="facts">
            {status && <StatusBadge status={status.overall} />}
            <code>{host}</code>
            <span>{label(type)}, {label(location).toLowerCase()}, {label(criticality).toLowerCase()} importance</span>
            {!enabled && <span className="tag">Paused</span>}
          </p>
        </div>
        <div className="actions">
          {canEdit && <button className="btn" onClick={() => setOpen('edit')}><Pencil aria-hidden="true" /> Edit</button>}
          {canDelete && <button className="btn" onClick={() => setOpen('remove')}><Trash2 aria-hidden="true" /> Delete</button>}
        </div>
      </header>

      <section aria-label="Time online" className="uptimes">
        {TIME_WINDOWS.map((window) => <UptimeFigure key={window} id={id} window={window} />)}
      </section>

      <section>
        <header className="section-head"><h2>What Straja checks</h2>{addCheck}</header>
        {checks.isPending ? <Skeleton />
          : !checks.data ? <LoadError error={checks.error} retry={() => void checks.refetch()} />
          : checks.data.length === 0 ? <Empty title="No checks yet" action={addCheck}>Straja does not know how to tell whether this device is online. Add a check to start watching it.</Empty>
          : (
            <>
              <ul className="rows">
                {checks.data.map((check) => (
                  <li key={check.id} className={check === current ? 'row row-selected' : 'row'}>
                    <StatusBadge status={check.enabled ? (check.currentStatus ?? 'UNKNOWN') : 'UNKNOWN'} />
                    <span className="row-main">
                      <button className="link" aria-pressed={check === current} onClick={() => setSelected(check.id)}>{checkName(check)}</button>
                      <small>
                        {check.enabled ? `Every ${duration(check.intervalSeconds * 1000)}. Alerts after ${plural(check.failureThreshold, 'failure')} in a row. ` : 'Turned off. '}
                        {check.lastCheckedAt && <>Checked <Ago at={check.lastCheckedAt} now={now} />.</>}
                      </small>
                    </span>
                    {canEdit && <button className="btn btn-icon" aria-label={`Edit ${checkName(check)}`} onClick={() => setOpen({ edit: check })}><Pencil /></button>}
                    {canDelete && <button className="btn btn-icon" aria-label={`Delete ${checkName(check)}`} onClick={() => setOpen({ remove: check })}><Trash2 /></button>}
                  </li>
                ))}
              </ul>
              {current && <CheckHistory key={current.id} check={current} now={now} />}
            </>
          )}
      </section>

      <section>
        <h2>Incidents</h2>
        {incidents.isPending ? <Skeleton rows={2} />
          : !incidents.data ? <LoadError error={incidents.error} retry={() => void incidents.refetch()} />
          : incidents.data.content.length === 0 ? <p className="muted">No problems so far.</p>
          : <IncidentList incidents={incidents.data.content} now={now} />}
      </section>

      {adding && <CheckForm assetId={id} onClose={() => setAdding(false)} onSaved={() => setAdding(false)} />}
      {open === 'edit' && <EditDevice asset={asset.data} onClose={close} />}
      {open === 'remove' && (
        <ConfirmRemove
          title={`Delete ${name}?`}
          text="Its checks and all their results are deleted too. An open incident is closed, and its incidents stay in the history. This cannot be undone."
          path={`/api/assets/${id}`}
          onClose={close}
          onRemoved={() => {
            void navigate('/assets', { replace: true });
            void client.invalidateQueries({ queryKey: ['assets', 'status'] });
          }}
        />
      )}
      {open && typeof open === 'object' && 'edit' in open && <CheckForm assetId={id} check={open.edit} onClose={close} onSaved={close} />}
      {open && typeof open === 'object' && 'remove' in open && (
        <ConfirmRemove
          title={`Delete ${checkName(open.remove)}?`}
          text="All results of this check are deleted too. This cannot be undone."
          path={`/api/checks/${open.remove.id}`}
          onClose={close}
          onRemoved={() => {
            close();
            void client.invalidateQueries({ queryKey: ['assets'] });
          }}
        />
      )}
    </>
  );
}

const WINDOW_LABEL: Record<TimeWindow, string> = { '1h': 'Last hour', '24h': '24 hours', '7d': '7 days', '30d': '30 days' };

function UptimeFigure({ id, window }: { id: number; window: TimeWindow }) {
  const { data, isError } = useUptime(id, window);
  return (
    <div className="figure">
      <span>{WINDOW_LABEL[window]}</span>
      <strong>{data ? percent(data.uptimePercent) : isError ? 'Unavailable' : '…'}</strong>
      <small>{data && data.totalResults > 0 && (data.downResults === 0 ? 'online the whole time' : `online, ${plural(data.downResults, 'failed check')}`)}</small>
    </div>
  );
}

function CheckHistory({ check, now }: { check: Check; now: number }) {
  const [window, setWindow] = useState<TimeWindow>('1h');
  const latency = useLatency(check.id, window);
  const results = useLatestResults(check.id);
  return (
    <div className="history">
      <header className="section-head">
        <h3>Response time: {checkName(check)}</h3>
        <Segmented legend="Period" value={window} onChange={setWindow} options={TIME_WINDOWS.map((value) => ({ value, label: value }))} />
      </header>
      {latency.isPending ? <Skeleton rows={4} />
        : !latency.data ? <LoadError error={latency.error} retry={() => void latency.refetch()} />
        : <LatencyChart series={latency.data} />}
      {results.data && results.data.content.length > 0 && (
        <details>
          <summary>Latest results</summary>
          <div className="scroll">
            <table>
              <thead><tr><th>Result</th><th>When</th><th className="num">Response time</th><th>Message</th></tr></thead>
              <tbody>
                {results.data.content.map((result) => (
                  <tr key={result.id}>
                    <td><StatusBadge status={result.status} /></td>
                    <td><Ago at={result.checkedAt} now={now} /></td>
                    <td className="num">{result.latencyMs === null ? '' : milliseconds(result.latencyMs)}</td>
                    <td className="wrap">{result.message}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </details>
      )}
    </div>
  );
}

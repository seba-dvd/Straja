import { ChevronLeft } from 'lucide-react';
import { useState } from 'react';
import { Link, useParams } from 'react-router';
import { useIncident, useIncidentAction, useIncidentAlerts, useIncidentEvents } from '../api/hooks';
import type { IncidentEvent } from '../api/types';
import { useSession } from '../auth/session';
import { Ago, IncidentBadge, LoadError, SeverityBadge, Skeleton } from '../components/ui';
import { dateTime, duration, label } from '../lib/format';
import { groupRepeats } from '../lib/timeline';
import { useNow } from '../lib/useNow';

export function IncidentPage() {
  const id = Number(useParams().id);
  return <IncidentDetail key={id} id={id} />;
}

function IncidentDetail({ id }: { id: number }) {
  const now = useNow();
  const { canEdit } = useSession();
  const { data: incident, isPending, error, refetch } = useIncident(id);
  const events = useIncidentEvents(id);
  const alerts = useIncidentAlerts(id);

  const back = <Link className="back" to="/incidents"><ChevronLeft aria-hidden="true" /> Incidents</Link>;
  if (isPending) return <Skeleton rows={6} />;
  if (!incident) return <><LoadError error={error} retry={() => void refetch()} />{back}</>;

  const end = incident.resolvedAt ? Date.parse(incident.resolvedAt) : now;
  const hidden = events.data ? events.data.totalElements - events.data.content.length : 0;

  return (
    <>
      {back}
      <header className="page-head">
        <div>
          <h1>{incident.title}</h1>
          <p className="facts">
            <SeverityBadge severity={incident.severity} />
            <IncidentBadge status={incident.status} />
            <span>{label(incident.type)}</span>
            {incident.mitreTechnique && <span className="tag">MITRE {incident.mitreTechnique}</span>}
          </p>
        </div>
      </header>

      <section aria-label="Key facts" className="uptimes">
        <div className="figure"><span>{incident.resolvedAt ? 'Lasted' : 'Ongoing for'}</span><strong>{duration(end - Date.parse(incident.openedAt))}</strong><small>Since {dateTime(incident.openedAt)}</small></div>
        <div className="figure"><span>Times seen</span><strong>{incident.occurrenceCount}</strong><small>Last <Ago at={incident.lastSeenAt} now={now} /></small></div>
        <div className="figure"><span>Asset</span><strong>{incident.assetId ? <Link to={`/assets/${incident.assetId}`}>{incident.assetName}</Link> : 'None'}</strong><small>Reported by {label(incident.source).toLowerCase()}</small></div>
      </section>

      <div className="columns columns-wide">
        <section>
          <h2>What happened</h2>
          {events.isPending ? <Skeleton rows={4} />
            : !events.data ? <LoadError error={events.error} retry={() => void events.refetch()} />
            : (
              <ol className="timeline">
                {groupRepeats(events.data.content).map((entry) => <TimelineEntry key={entry.event.id} {...entry} now={now} />)}
              </ol>
            )}
          {hidden > 0 && <p className="muted">{hidden} older entries are not shown. The API has the full audit log.</p>}
        </section>
        <div>
          {canEdit && <Triage id={id} status={incident.status} />}
          <section>
            <h2>Alerts</h2>
            {alerts.isPending ? <Skeleton rows={1} />
              : !alerts.data ? <LoadError error={alerts.error} retry={() => void alerts.refetch()} />
              : alerts.data.length === 0 ? <p className="muted">No alerts yet.</p>
              : (
                <ul className="alerts">
                  {alerts.data.map((alert) => (
                    <li key={alert.id}>
                      <strong>{label(alert.channel)}: {label(alert.status).toLowerCase()}</strong>
                      <small>When {label(alert.trigger).toLowerCase()}, <Ago at={alert.sentAt ?? alert.createdAt} now={now} />{alert.detail && `. ${alert.detail}`}</small>
                    </li>
                  ))}
                </ul>
              )}
          </section>
        </div>
      </div>
    </>
  );
}

function TimelineEntry({ event, repeats, now }: { event: IncidentEvent; repeats: number; now: number }) {
  return (
    <li className={`event event-${event.action.toLowerCase()}`}>
      <strong>{label(event.action)}{repeats > 1 && ` ${repeats} times`}</strong>
      <small>{event.actor}, <Ago at={event.createdAt} now={now} /></small>
      {event.comment && <p>{event.comment}</p>}
    </li>
  );
}

function Triage({ id, status }: { id: number; status: string }) {
  const [comment, setComment] = useState('');
  const { mutate, isPending, error } = useIncidentAction(id);
  const run = (action: 'ack' | 'resolve' | 'comments') =>
    mutate({ action, comment: comment.trim() }, { onSuccess: () => setComment('') });
  return (
    <section className="triage">
      <h2>Respond</h2>
      <label htmlFor="comment">Comment</label>
      <textarea id="comment" rows={3} maxLength={1000} value={comment} onChange={(event) => setComment(event.target.value)}
        placeholder={status === 'RESOLVED' ? 'What was the cause?' : 'Optional when you acknowledge or resolve'} />
      {error && <p className="notice notice-down" role="alert">{error.message}</p>}
      <div className="actions">
        {status === 'OPEN' && <button className="btn btn-primary" disabled={isPending} onClick={() => run('ack')}>Acknowledge</button>}
        {status !== 'RESOLVED' && <button className="btn" disabled={isPending} onClick={() => run('resolve')}>Resolve</button>}
        <button className="btn" disabled={isPending || !comment.trim()} onClick={() => run('comments')}>Add comment</button>
      </div>
    </section>
  );
}

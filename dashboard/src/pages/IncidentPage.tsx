import { ChevronLeft } from 'lucide-react';
import { useState } from 'react';
import { Link, useParams } from 'react-router';
import { useIncident, useIncidentAction, useIncidentAlerts, useIncidentEvents } from '../api/hooks';
import type { IncidentEvent } from '../api/types';
import { useSession } from '../auth/session';
import { Ago, IncidentBadge, LoadError, SeverityBadge, Skeleton } from '../components/ui';
import { dateTime, duration, label, plural } from '../lib/format';
import { groupRepeats } from '../lib/timeline';
import { actorName, incidentTitle } from '../lib/words';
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
          <h1>{incidentTitle(incident)}</h1>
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
        <div className="figure"><span>Last seen</span><strong><Ago at={incident.lastSeenAt} now={now} /></strong><small>{plural(incident.occurrenceCount, 'report')}</small></div>
        <div className="figure"><span>Device</span><strong>{incident.assetId ? <Link to={`/assets/${incident.assetId}`}>{incident.assetName}</Link> : 'None'}</strong><small>Found by {label(incident.source)}</small></div>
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
          {incident.type === 'ASSET_DOWN' && !incident.resolvedAt && <OfflineHelp />}
          {canEdit && <Triage id={id} status={incident.status} />}
          <section>
            <h2>Messages sent</h2>
            {alerts.isPending ? <Skeleton rows={1} />
              : !alerts.data ? <LoadError error={alerts.error} retry={() => void alerts.refetch()} />
              : alerts.data.length === 0 ? <p className="muted">None yet.</p>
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

function OfflineHelp() {
  return (
    <section className="triage">
      <h2>What to try</h2>
      <ol className="steps">
        <li>Is it switched on and plugged in? For Wi-Fi devices, are others online?</li>
        <li>Restart it and give it a minute.</li>
        <li>Did its address change? Compare it with the device list on your router.</li>
      </ol>
      <p className="muted">When it answers again, Straja closes this incident for you.</p>
    </section>
  );
}

function TimelineEntry({ event, repeats, now }: { event: IncidentEvent; repeats: number; now: number }) {
  return (
    <li className={`event event-${event.action.toLowerCase()}`}>
      <strong>{label(event.action)}{repeats > 1 && ` ${repeats} times`}</strong>
      <small>{actorName(event.actor)}, <Ago at={event.createdAt} now={now} /></small>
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
      <h2>Your response</h2>
      <label htmlFor="comment">Note</label>
      <textarea id="comment" rows={3} maxLength={1000} value={comment} onChange={(event) => setComment(event.target.value)}
        placeholder={status === 'RESOLVED' ? 'What was the cause?' : 'Optional note, for example what you tried'} />
      {error && <p className="notice notice-down" role="alert">{error.message}</p>}
      <div className="actions">
        {status === 'OPEN' && <button className="btn btn-primary" disabled={isPending} onClick={() => run('ack')}>I’m on it</button>}
        {status !== 'RESOLVED' && <button className="btn" disabled={isPending} onClick={() => run('resolve')}>Mark as solved</button>}
        <button className="btn" disabled={isPending || !comment.trim()} onClick={() => run('comments')}>Add note</button>
      </div>
    </section>
  );
}

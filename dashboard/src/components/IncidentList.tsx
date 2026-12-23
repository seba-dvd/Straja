import { Link } from 'react-router';
import type { Incident } from '../api/types';
import { duration } from '../lib/format';
import { Ago, IncidentBadge, SeverityBadge } from './ui';

export function IncidentList({ incidents, now }: { incidents: Incident[]; now: number }) {
  return (
    <ul className="rows">
      {incidents.map((incident) => (
        <li key={incident.id}>
          <Link className="row incident-row" to={`/incidents/${incident.id}`}>
            <SeverityBadge severity={incident.severity} />
            <span className="row-main">
              <strong>{incident.title}</strong>
              <small>
                Opened <Ago at={incident.openedAt} now={now} />
                {incident.resolvedAt
                  ? `, lasted ${duration(Date.parse(incident.resolvedAt) - Date.parse(incident.openedAt))}`
                  : incident.occurrenceCount > 1 && `, seen ${incident.occurrenceCount} times`}
              </small>
            </span>
            <IncidentBadge status={incident.status} />
          </Link>
        </li>
      ))}
    </ul>
  );
}

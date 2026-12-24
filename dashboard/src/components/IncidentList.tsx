import { Link } from 'react-router';
import type { Incident } from '../api/types';
import { duration } from '../lib/format';
import { incidentTitle } from '../lib/words';
import { Ago, IncidentBadge, SeverityBadge } from './ui';

export function IncidentList({ incidents, now }: { incidents: Incident[]; now: number }) {
  return (
    <ul className="rows">
      {incidents.map((incident) => (
        <li key={incident.id}>
          <Link className="row incident-row" to={`/incidents/${incident.id}`}>
            <SeverityBadge severity={incident.severity} />
            <span className="row-main">
              <strong>{incidentTitle(incident)}</strong>
              <small>
                Started <Ago at={incident.openedAt} now={now} />
                {incident.resolvedAt
                  ? `, lasted ${duration(Date.parse(incident.resolvedAt) - Date.parse(incident.openedAt))}`
                  : ', still going on'}
              </small>
            </span>
            <IncidentBadge status={incident.status} />
          </Link>
        </li>
      ))}
    </ul>
  );
}

import { useEffect, useRef } from 'react';
import { useActiveIncidents } from '../api/hooks';
import type { Incident } from '../api/types';
import { incidentTitle } from '../lib/words';
import { useToast } from './toast-context';

const MAX_TOASTS = 2;

/** Announces incidents that open or close while the dashboard is open, and counts them in the tab title. */
export function useIncidentWatch(): number {
  const { data } = useActiveIncidents();
  const toast = useToast();
  const known = useRef<Map<number, Incident> | null>(null);

  useEffect(() => {
    if (!data) return;
    const current = new Map(data.map((incident) => [incident.id, incident]));
    const previous = known.current;
    known.current = current;
    document.title = data.length > 0 ? `(${data.length}) Straja` : 'Straja';
    // The first load is the starting point, not news.
    if (!previous) return;
    const opened = [...current.values()].filter((incident) => !previous.has(incident.id));
    const closed = [...previous.values()].filter((incident) => !current.has(incident.id));
    // One attack can open many incidents at once; a pile of messages would hide the page.
    if (opened.length > MAX_TOASTS) toast({ tone: 'down', title: `${opened.length} new incidents`, text: 'Straja found several problems at once.', to: '/incidents' });
    else opened.forEach((incident) => toast({ tone: 'down', title: 'New incident', text: incidentTitle(incident), to: `/incidents/${incident.id}` }));
    if (closed.length > MAX_TOASTS) toast({ tone: 'up', title: `${closed.length} incidents solved`, text: 'They no longer need you.', to: '/incidents?status=RESOLVED' });
    else closed.forEach((incident) => toast({ tone: 'up', title: 'Solved', text: incidentTitle({ ...incident, resolvedAt: '' }), to: `/incidents/${incident.id}` }));
  }, [data, toast]);

  return data?.length ?? 0;
}

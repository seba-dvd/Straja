import { useEffect, useRef } from 'react';
import { useActiveIncidents } from '../api/hooks';
import type { Incident } from '../api/types';
import { incidentTitle } from '../lib/words';
import { useToast } from './toast-context';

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
    for (const incident of current.values()) {
      if (!previous.has(incident.id)) {
        toast({ tone: 'down', title: 'New incident', text: incidentTitle(incident), to: `/incidents/${incident.id}` });
      }
    }
    for (const incident of previous.values()) {
      if (!current.has(incident.id)) {
        toast({ tone: 'up', title: 'Solved', text: incidentTitle({ ...incident, resolvedAt: '' }), to: `/incidents/${incident.id}` });
      }
    }
  }, [data, toast]);

  return data?.length ?? 0;
}

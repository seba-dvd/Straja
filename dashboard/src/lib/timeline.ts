import type { IncidentEvent } from '../api/types';

/** Folds consecutive "seen again" events into the newest one, so people's actions stand out. */
export function groupRepeats(events: IncidentEvent[]): { event: IncidentEvent; repeats: number }[] {
  const groups: { event: IncidentEvent; repeats: number }[] = [];
  for (const event of events) {
    const last = groups.at(-1);
    if (last?.event.action === 'DEDUPLICATED' && event.action === 'DEDUPLICATED') last.repeats++;
    else groups.push({ event, repeats: 1 });
  }
  return groups;
}

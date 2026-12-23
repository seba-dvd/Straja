import { useState, type KeyboardEvent } from 'react';
import { useNavigate } from 'react-router';
import { useActiveIncidents, useAssetStatuses } from '../api/hooks';
import { useSession } from '../auth/session';
import { label } from '../lib/format';
import { incidentTitle, looksLikeIp } from '../lib/words';
import { Dialog } from './ui';

const MAX_RESULTS = 9;

export function QuickSearch({ onClose }: { onClose: () => void }) {
  const navigate = useNavigate();
  const { canEdit } = useSession();
  const { data: assets = [] } = useAssetStatuses();
  const { data: incidents = [] } = useActiveIncidents();
  const [query, setQuery] = useState('');
  const [active, setActive] = useState(0);

  const typed = query.trim();
  const entries = [
    ...(canEdit && looksLikeIp(typed) ? [{ to: `/lookup?ip=${encodeURIComponent(typed)}`, title: `Look up ${typed}`, detail: 'Is it dangerous?' }] : []),
    ...incidents.map((i) => ({ to: `/incidents/${i.id}`, title: incidentTitle(i), detail: `Incident, ${label(i.severity)}` })),
    ...assets.map((a) => ({ to: `/assets/${a.assetId}`, title: a.name, detail: `${a.host}, ${label(a.overall)}` })),
    ...(canEdit ? [{ to: '/assets?new=1', title: 'Add a device', detail: 'Action' }] : []),
    { to: '/', title: 'Home', detail: 'Page' },
    { to: '/assets', title: 'Devices', detail: 'Page' },
    { to: '/incidents', title: 'Incidents', detail: 'Page' },
    { to: '/attacks', title: 'Attacks', detail: 'Page' },
    { to: '/lookup', title: 'IP lookup', detail: 'Page' },
  ];
  const words = query.toLowerCase().split(/\s+/);
  const matches = entries
    .filter((entry) => words.every((word) => `${entry.title} ${entry.detail}`.toLowerCase().includes(word)))
    .slice(0, MAX_RESULTS);
  const selected = Math.min(active, matches.length - 1);

  const go = (to: string) => {
    onClose();
    void navigate(to);
  };
  const onKeyDown = (event: KeyboardEvent) => {
    const step = { ArrowDown: 1, ArrowUp: -1 }[event.key];
    if (step && matches.length > 0) {
      event.preventDefault();
      setActive((selected + step + matches.length) % matches.length);
    } else if (event.key === 'Enter') {
      const match = matches[selected];
      if (match) go(match.to);
    }
  };

  return (
    <Dialog title="Search" onClose={onClose} className="quick">
      <input
        type="search"
        role="combobox"
        aria-expanded="true"
        aria-controls="quick-results"
        aria-activedescendant={matches.length > 0 ? `quick-${selected}` : undefined}
        aria-label="Search devices, incidents and pages"
        placeholder="Device, incident or IP address"
        autoFocus
        value={query}
        onKeyDown={onKeyDown}
        onChange={(event) => {
          setQuery(event.target.value);
          setActive(0);
        }}
      />
      <ul id="quick-results" role="listbox" aria-label="Results">
        {matches.map((match, index) => (
          <li
            key={match.to}
            id={`quick-${index}`}
            role="option"
            aria-selected={index === selected}
            onMouseMove={() => setActive(index)}
            onClick={() => go(match.to)}
          >
            <span>{match.title}</span>
            <small>{match.detail}</small>
          </li>
        ))}
      </ul>
      {matches.length === 0 && <p className="muted">Nothing matches “{query}”.</p>}
    </Dialog>
  );
}

import { useQueryClient } from '@tanstack/react-query';
import { Plug, Swords, Unplug } from 'lucide-react';
import { useEffect, useState, type ReactNode } from 'react';
import { Link, matchPath, useLocation } from 'react-router';
import { useToast } from '../src/components/toast-context';
import { DEMO_NOTE } from './auth';
import type { DemoServer, Outage } from './server';

const REPOSITORY = 'https://github.com/seba-dvd/Straja';
const FIRST_CHOICE = 'Front door camera';
/** The server moves on by itself, and the page has to notice it sooner than its own refresh every 10 seconds. */
const TICK_MS = 1000;

const wording = ({ name, phase, every }: Outage) => ({
  checking: `${name} does not answer. Straja checks again within ${every} seconds.`,
  alarm: `Straja opened an incident about ${name}.`,
  solved: `You closed the incident, but ${name} still does not answer.`,
  returning: `${name} has power again. Straja notices it within ${every} seconds.`,
})[phase];

/** Always visible: says that the data is made up, and lets the visitor cause something to look at. */
export function DemoBar({ server }: { server: DemoServer }) {
  const client = useQueryClient();
  const toast = useToast();
  const { pathname } = useLocation();
  const [outage, setOutage] = useState(() => server.outage());
  const [survived, setSurvived] = useState(false);

  useEffect(() => {
    const timer = setInterval(() => {
      if (!server.advance()) return;
      setOutage(server.outage());
      void client.invalidateQueries();
    }, TICK_MS);
    return () => clearInterval(timer);
  }, [client, server]);

  useEffect(() => {
    const onNote = (event: Event) => toast({ tone: 'up', title: 'The demo has no accounts', text: (event as CustomEvent<string>).detail });
    window.addEventListener(DEMO_NOTE, onNote);
    return () => window.removeEventListener(DEMO_NOTE, onNote);
  }, [toast]);

  const run = (action: () => void) => {
    action();
    setOutage(server.outage());
    void client.invalidateQueries();
  };

  const devices = server.watched();
  const opened = Number(matchPath('/assets/:id', pathname)?.params.id);
  const device = devices.find(({ id }) => id === opened) ?? devices.find(({ name }) => name === FIRST_CHOICE) ?? devices[0];

  let text: ReactNode;
  let action: ReactNode;
  if (outage) {
    text = <>{wording(outage)}{outage.incidentId !== null && outage.phase === 'alarm' && <> <Link to={`/incidents/${outage.incidentId}`}>Open the incident</Link></>}</>;
    action = outage.phase !== 'returning' && (
      <button className="btn demo-action" onClick={() => run(() => { setSurvived(outage.incidentId !== null); server.plugIn(); })}><Plug aria-hidden="true" /> Plug it in</button>
    );
  } else if (survived && !server.practised()) {
    text = 'The incident closed on its own. Next, watch an attacker.';
    action = <Link className="btn demo-action" to="/attacks"><Swords aria-hidden="true" /> See attacks</Link>;
  } else {
    text = device && `Unplug “${device.name}” and see what Straja does.`;
    action = device && <button className="btn demo-action" onClick={() => run(() => server.unplug(device.id))}><Unplug aria-hidden="true" /> Unplug it</button>;
  }

  return (
    <aside className="demo-bar" aria-label="Demo">
      <div>
        <p className="demo-label"><strong>Demo with made-up data</strong> <a href={REPOSITORY}>Get Straja</a></p>
        <p role="status">{text}</p>
      </div>
      {action}
    </aside>
  );
}

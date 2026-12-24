import { CircleAlert, CircleCheck, CircleDashed, ShieldAlert } from 'lucide-react';
import { Link, useSearchParams } from 'react-router';
import { useAttackEvents, useAttackStatus, useAttackSummary, usePractice } from '../api/hooks';
import {
  ATTACK_WINDOWS, type AttackEvent, type AttackSource, type AttackStatus, type AttackSummary, type AttackWindow, type ValueCount,
} from '../api/types';
import { useSession } from '../auth/session';
import { EventChart } from '../components/EventChart';
import { Ago, LoadError, PageTitle, Segmented, SeverityBadge, Skeleton } from '../components/ui';
import { label, plural } from '../lib/format';
import { useNow } from '../lib/useNow';
import { country, riskWords } from '../lib/words';

const WINDOW_TEXT: Record<AttackWindow, string> = { '24h': '24 hours', '7d': '7 days', '30d': '30 days' };
const RISK_ICON = { high: ShieldAlert, medium: CircleAlert, low: CircleCheck, unknown: CircleDashed };

export function AttacksPage() {
  const now = useNow();
  const { canEdit } = useSession();
  const [params, setParams] = useSearchParams();
  const status = useAttackStatus();
  const practice = usePractice();

  const requested = params.get('source');
  const source: AttackSource = requested === 'HONEYPOT' || requested === 'SIMULATION' ? requested
    : status.data?.honeypotEvents === 0 && status.data.practiceEvents > 0 ? 'SIMULATION' : 'HONEYPOT';
  const window = ATTACK_WINDOWS.find((value) => value === params.get('window')) ?? '24h';
  const ip = params.get('ip') ?? '';
  const page = Math.max(0, Number(params.get('page')) || 0);
  const count = status.data ? (source === 'HONEYPOT' ? status.data.honeypotEvents : status.data.practiceEvents) : 0;
  const summary = useAttackSummary(source, window, count > 0);

  const show = (next: { source?: AttackSource; window?: AttackWindow; ip?: string; page?: number }) => {
    const query = new URLSearchParams({ source: next.source ?? source, window: next.window ?? window });
    // Another source has other attackers, and another attacker starts at the first page.
    const nextIp = next.ip ?? (next.source ? '' : ip);
    if (nextIp) query.set('ip', nextIp);
    if (next.page) query.set('page', String(next.page));
    setParams(query, { preventScrollReset: true });
  };
  const run = (action: 'start' | 'remove') =>
    practice.mutate(action, { onSuccess: () => setParams(action === 'start' ? { source: 'SIMULATION' } : {}) });

  if (status.isPending) return <Skeleton rows={5} />;
  if (!status.data) return <LoadError error={status.error} retry={() => void status.refetch()} />;
  const both = status.data.honeypotEvents > 0 && status.data.practiceEvents > 0;

  return (
    <>
      <header className="page-head">
        <div>
          <PageTitle area="attacks" />
          <p className="muted">What strangers try on your honeypot: a fake computer that exists only to be attacked, far away from your home.</p>
        </div>
        {(count > 0 || both) && (
          <div className="actions">
            {both && (
              <Segmented legend="Data" value={source} onChange={(value) => show({ source: value })}
                options={[{ value: 'HONEYPOT', label: 'Real' }, { value: 'SIMULATION', label: 'Practice' }]} />
            )}
            <Segmented legend="Period" value={window} onChange={(value) => show({ window: value })}
              options={ATTACK_WINDOWS.map((value) => ({ value, label: value }))} />
          </div>
        )}
      </header>

      {status.data.rulesProblem && (
        <p className="notice notice-down" role="alert">
          The detection rules on disk have a mistake, so {status.data.rules.length > 0 ? 'the last good ones stay in use' : 'no rule is in use'}: {status.data.rulesProblem}
        </p>
      )}
      {practice.error && <p className="notice notice-down" role="alert">{practice.error.message}</p>}
      {source === 'SIMULATION' && count > 0 && (
        <div className="notice">
          <span><strong>This is practice.</strong> The attack is made up. Nobody attacked you.</span>
          {canEdit && (
            <span className="actions">
              <button className="btn" disabled={practice.isPending} onClick={() => run('start')}>Play it again</button>
              <button className="btn" disabled={practice.isPending} onClick={() => run('remove')}>Remove practice data</button>
            </span>
          )}
        </div>
      )}

      {count === 0
        ? <Start canEdit={canEdit} busy={practice.isPending} connected={status.data.honeypotEnabled} onStart={() => run('start')} />
        : summary.isPending ? <Skeleton rows={6} />
        : !summary.data ? <LoadError error={summary.error} retry={() => void summary.refetch()} />
        : <Summary summary={summary.data} source={source} window={window} now={now} onPick={(value) => show({ ip: value })} />}

      {count > 0 && <Events key={`${source}${ip}`} source={source} ip={ip} page={page} now={now} onShow={show} />}
      <Rules status={status.data} />
    </>
  );
}

function Start({ canEdit, busy, connected, onStart }: { canEdit: boolean; busy: boolean; connected: boolean; onStart: () => void }) {
  return (
    <section className="start">
      <h2>{connected ? 'The honeypot is allowed in, but has not sent anything yet' : 'See how it works, without any risk'}</h2>
      <p>
        Play a practice attack: someone guesses a password, breaks into the fake computer and downloads malware.
        Straja notices it, opens incidents and sends messages as it would for a real one. Nothing is really attacked.
      </p>
      {canEdit
        ? <button className="btn btn-primary btn-lg" disabled={busy} onClick={onStart}>{busy ? 'Starting…' : 'Play a practice attack'}</button>
        : <p className="muted">Ask an analyst or an admin to start it.</p>}
      <details>
        <summary>Set up a real honeypot</summary>
        <div className="more">
          <p>It needs a small rented server on the internet. It must never run in your home network, because it invites attackers in.</p>
          <p>The steps are in <code>docs/honeypot-setup.md</code>.</p>
        </div>
      </details>
    </section>
  );
}

function Summary({ summary, source, window, now, onPick }: {
  summary: AttackSummary; source: AttackSource; window: AttackWindow; now: number; onPick: (ip: string) => void;
}) {
  if (summary.events === 0) return <p className="chart-empty">Nothing in the last {WINDOW_TEXT[window]}. Try a longer period.</p>;
  return (
    <>
      <section aria-label="Totals" className="uptimes">
        <Figure name="Attackers" value={summary.attackers} note="different addresses" />
        <Figure name="Actions recorded" value={summary.events} note={`in the last ${WINDOW_TEXT[window]}`} />
        <Figure name="Passwords tried" value={summary.loginsTried} note="most by programs" />
        <Figure name="Got in" value={summary.loginsSucceeded} note="only to the fake computer" bad={summary.loginsSucceeded > 0} />
      </section>
      <section>
        <h2>When they came</h2>
        <EventChart summary={summary} window={window} />
      </section>
      <section>
        <h2>Who attacked most</h2>
        <ul className="rows">
          {summary.topAttackers.map((attacker) => {
            const { level, text } = riskWords(attacker.riskScore);
            const Icon = RISK_ICON[level];
            return (
              <li key={attacker.ip} className="row attacker-row">
                <span className={`status risk-${level}`}><Icon aria-hidden="true" /> {text}</span>
                <span className="row-main">
                  <button className="link link-strong" onClick={() => onPick(attacker.ip)} title="Show what this address did"><code>{attacker.ip}</code></button>
                  <small>{[country(attacker.countryCode), attacker.networkOwner].filter(Boolean).join(', ') || 'Location not known yet'}</small>
                </span>
                <span className="points"><strong>{attacker.events}</strong><small>{attacker.events === 1 ? 'action' : 'actions'}, last <Ago at={attacker.lastSeenAt} now={now} /></small></span>
              </li>
            );
          })}
        </ul>
      </section>
      <div className="lists">
        <Top title="Passwords they tried" note="Never use one of these." values={summary.topPasswords} code />
        <Top title="Usernames they tried" values={summary.topUsernames} code />
        <Top title="Commands they typed" values={summary.topCommands} code />
        <Top title="Where they came from" note={source === 'HONEYPOT' ? 'Counts attackers. The real person can be anywhere.' : 'Counts attackers. Made up, like the rest.'}
          values={summary.topCountries.map((item) => ({ value: country(item.countryCode) ?? item.countryCode, count: item.attackers }))} />
      </div>
    </>
  );
}

const Figure = ({ name, value, note, bad }: { name: string; value: number; note: string; bad?: boolean }) => (
  <div className={bad ? 'figure figure-bad' : 'figure'}><span>{name}</span><strong>{value.toLocaleString('en')}</strong><small>{note}</small></div>
);

function Top({ title, note, values, code }: { title: string; note?: string; values: ValueCount[]; code?: boolean }) {
  const most = Math.max(1, ...values.map((item) => item.count));
  return (
    <section>
      <h2>{title}</h2>
      {note && <p className="muted">{note}</p>}
      {values.length === 0 ? <p className="muted">Nothing yet.</p> : (
        <ol className="bars">
          {values.map((item) => (
            <li key={item.value}>
              {code ? <code title={item.value}>{item.value}</code> : <span>{item.value}</span>}
              <b>{item.count}</b>
              <span className="bar"><span style={{ width: `${(100 * item.count) / most}%` }} /></span>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}

function detail(event: AttackEvent): string | null {
  if (event.command) return event.command;
  if (event.username === null && event.password === null) return null;
  return `${event.username ?? '(no name)'} / ${event.password ?? '(no password)'}`;
}

function Events({ source, ip, page, now, onShow }: {
  source: AttackSource; ip: string; page: number; now: number; onShow: (next: { ip?: string; page?: number }) => void;
}) {
  const { canEdit } = useSession();
  const { data, isPending, error, refetch } = useAttackEvents(source, ip, page, true);
  return (
    <section>
      <header className="section-head">
        <h2>{ip ? <>What <code>{ip}</code> did</> : 'Step by step'}</h2>
        {ip && (
          <span className="actions">
            {canEdit && source === 'HONEYPOT' && <Link className="btn" to={`/lookup?ip=${encodeURIComponent(ip)}`}>Look up this address</Link>}
            <button className="btn" onClick={() => onShow({ ip: '' })}>Show everyone</button>
          </span>
        )}
      </header>
      {isPending ? <Skeleton rows={4} />
        : !data ? <LoadError error={error} retry={() => void refetch()} />
        : data.content.length === 0 ? <p className="muted">Nothing recorded.</p>
        : (
          <>
            <ol className="rows">
              {data.content.map((event) => (
                <li key={event.id} className="row event-row">
                  <span className={event.type === 'LOGIN_SUCCEEDED' || event.type === 'FILE_DOWNLOAD' ? 'tag tag-open' : 'tag'}>{label(event.type)}</span>
                  <span className="row-main">
                    {detail(event) && <code>{detail(event)}</code>}
                    {!ip && <small>{event.srcIp}</small>}
                  </span>
                  <small><Ago at={event.occurredAt} now={now} /></small>
                </li>
              ))}
            </ol>
            {data.totalPages > 1 && (
              <nav className="pager" aria-label="Pages">
                <button className="btn" disabled={page === 0} onClick={() => onShow({ page: page - 1 })}>Newer</button>
                <span>{plural(data.totalElements, 'action')}, page {page + 1} of {data.totalPages}</span>
                <button className="btn" disabled={page + 1 >= data.totalPages} onClick={() => onShow({ page: page + 1 })}>Older</button>
              </nav>
            )}
          </>
        )}
    </section>
  );
}

function Rules({ status }: { status: AttackStatus }) {
  if (status.rules.length === 0) return null;
  return (
    <details>
      <summary>What Straja looks for ({plural(status.rules.length, 'rule')})</summary>
      <div className="more">
        <ul className="rows">
          {status.rules.map((rule) => (
            <li key={rule.id} className="row incident-row">
              <SeverityBadge severity={rule.severity} />
              <span className="row-main"><strong>{rule.title}</strong><small>{rule.description}</small></span>
              <span className="points"><small>MITRE {rule.mitre}</small>{rule.sendsMessage && <small>Sends a message</small>}</span>
            </li>
          ))}
        </ul>
        <p className="muted">Each rule is a small file in the <code>rules</code> folder. Changes work within 30 seconds.</p>
      </div>
    </details>
  );
}

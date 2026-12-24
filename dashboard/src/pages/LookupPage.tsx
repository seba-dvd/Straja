import { CircleAlert, CircleCheck, CircleDashed, ShieldAlert } from 'lucide-react';
import { useState, type SubmitEvent } from 'react';
import { Link, useSearchParams } from 'react-router';
import { useIntelStatus, useIpLookup, useRecentLookups } from '../api/hooks';
import type { IntelSource, IpReputation, RiskLevel, SourceResult } from '../api/types';
import { useSession } from '../auth/session';
import { Ago, LoadError, PageTitle, Skeleton } from '../components/ui';
import { country } from '../lib/words';
import { useNow } from '../lib/useNow';

const VERDICT: Record<RiskLevel, { icon: typeof CircleCheck; title: string; advice: string }> = {
  HIGH: { icon: ShieldAlert, title: 'Dangerous', advice: 'Many sources link this address to attacks. Block it on your router if it contacted you.' },
  MEDIUM: { icon: CircleAlert, title: 'Suspicious', advice: 'There are some reports of abuse. Be careful, and check what it wanted from you.' },
  LOW: { icon: CircleCheck, title: 'No strong signs of danger', advice: 'Few or no reports. That is a good sign, but not a guarantee.' },
  UNKNOWN: { icon: CircleDashed, title: 'Not known', advice: 'No source could judge this address, so it is neither safe nor dangerous as far as Straja knows.' },
};

const SOURCES: Record<IntelSource, { name: string; signup: string; variables: string[] }> = {
  ABUSEIPDB: { name: 'AbuseIPDB', signup: 'https://www.abuseipdb.com/register', variables: ['ABUSEIPDB_API_KEY'] },
  VIRUSTOTAL: { name: 'VirusTotal', signup: 'https://www.virustotal.com/gui/join-us', variables: ['VIRUSTOTAL_API_KEY'] },
  GEOLITE: { name: 'MaxMind GeoLite', signup: 'https://www.maxmind.com/en/geolite2/signup', variables: ['MAXMIND_ACCOUNT_ID', 'MAXMIND_LICENSE_KEY'] },
};

export function LookupPage() {
  const now = useNow();
  const { canEdit, canDelete } = useSession();
  const [params, setParams] = useSearchParams();
  const ip = params.get('ip') ?? '';
  const status = useIntelStatus();
  const ready = status.data?.lookupsAvailable ?? false;
  const lookup = useIpLookup(ip, canEdit && ready);
  const recent = useRecentLookups();

  return (
    <>
      <header className="page-head">
        <div>
          <PageTitle area="lookup" />
          <p className="muted">Saw an unknown address in a log or an alert? See whether others reported it for attacks.</p>
        </div>
      </header>

      {status.isPending ? <Skeleton rows={2} />
        : !status.data ? <LoadError error={status.error} retry={() => void status.refetch()} />
        : (
          <>
            {canEdit && ready && <LookupForm key={ip} initial={ip} onSubmit={(value) => (value === ip ? void lookup.refetch() : setParams({ ip: value }))} />}
            {!canEdit && <p className="notice">Your role can read past lookups. An analyst or admin can look up new addresses.</p>}
            {ip && canEdit && ready && (
              lookup.isFetching && !lookup.data ? <Skeleton rows={4} />
                : lookup.error ? <LoadError error={lookup.error} retry={() => void lookup.refetch()} />
                : lookup.data && <Result result={lookup.data} now={now} />
            )}
            {status.data.missing.length > 0 && <Setup missing={status.data.missing} first={!ready} admin={canDelete} />}
          </>
        )}

      <section>
        <h2>Looked up before</h2>
        {recent.isPending ? <Skeleton rows={2} />
          : !recent.data ? <LoadError error={recent.error} retry={() => void recent.refetch()} />
          : recent.data.content.length === 0 ? <p className="muted">Nothing yet. Addresses you look up are kept here.</p>
          : (
            <ul className="rows">
              {recent.data.content.map((item) => (
                <li key={item.ip}>
                  <Row to={canEdit && ready ? `/lookup?ip=${encodeURIComponent(item.ip)}` : undefined}>
                    <Verdict level={item.riskLevel} />
                    <span className="row-main">
                      <strong><code>{item.ip}</code></strong>
                      <small>{[country(item.countryCode), item.networkOwner].filter(Boolean).join(', ') || 'Location not known'}</small>
                    </span>
                    <small><Ago at={item.checkedAt} now={now} /></small>
                  </Row>
                </li>
              ))}
            </ul>
          )}
      </section>
    </>
  );
}

const Row = ({ to, children }: { to?: string; children: React.ReactNode }) =>
  to ? <Link className="row lookup-row" to={to}>{children}</Link> : <div className="row lookup-row">{children}</div>;

function Verdict({ level }: { level: RiskLevel }) {
  const { icon: Icon, title } = VERDICT[level];
  return <span className={`status risk-${level.toLowerCase()}`}><Icon aria-hidden="true" /> {level === 'LOW' ? 'Low risk' : title}</span>;
}

function LookupForm({ initial, onSubmit }: { initial: string; onSubmit: (ip: string) => void }) {
  const [value, setValue] = useState(initial);
  const submit = (event: SubmitEvent) => {
    event.preventDefault();
    if (value.trim()) onSubmit(value.trim());
  };
  return (
    <form className="lookup" onSubmit={submit}>
      <label className="sr-only" htmlFor="ip">IP address</label>
      <input id="ip" value={value} onChange={(event) => setValue(event.target.value)} required maxLength={45}
        placeholder="For example 8.8.8.8" autoComplete="off" spellCheck={false} autoCapitalize="none" />
      <button className="btn btn-primary">Look up</button>
    </form>
  );
}

function Result({ result, now }: { result: IpReputation; now: number }) {
  const { icon: Icon, title, advice } = VERDICT[result.riskLevel];
  const level = result.riskLevel.toLowerCase();
  return (
    <section aria-label="Result" className="verdict">
      <div className={`verdict-head risk-${level}`}>
        <Icon aria-hidden="true" />
        <div>
          <h2>{title}</h2>
          <p>{advice}</p>
        </div>
        {result.riskScore !== null && (
          <p className="score"><strong>{result.riskScore}</strong> <span>out of 100</span></p>
        )}
      </div>
      <dl className="uptimes">
        <div className="figure"><dt>Address</dt><dd><code>{result.ip}</code></dd></div>
        <div className="figure"><dt>Country</dt><dd>{country(result.countryCode) ?? 'Not known'}</dd></div>
        <div className="figure"><dt>Network</dt><dd>{result.networkOwner ?? 'Not known'} {result.asn && <small>{result.asn}</small>}</dd></div>
      </dl>
      <h3>Where this comes from</h3>
      <ul className="rows">
        {result.sources.filter((source) => source.status !== 'NOT_CONFIGURED').map((source) => <Source key={source.source} source={source} level={level} />)}
      </ul>
      <p className="muted">
        Checked <Ago at={result.checkedAt} now={now} />{result.cached && ' and saved, so no new request was made'}.
        {result.sources.some((source) => source.source === 'GEOLITE' && source.status === 'OK') && (
          <> Includes GeoLite Data created by MaxMind, available from <a href="https://www.maxmind.com" target="_blank" rel="noreferrer">maxmind.com</a>.</>
        )}
      </p>
    </section>
  );
}

function Source({ source, level }: { source: SourceResult; level: string }) {
  return (
    <li className="row">
      <span className="row-main">
        <strong>{SOURCES[source.source].name}</strong>
        <small>{source.detail}</small>
        {source.contribution !== null && source.score !== null && (
          <span className="bar"><span className={`bar-risk risk-${level}`} style={{ width: `${source.score}%` }} /></span>
        )}
      </span>
      <span className="points">
        {source.contribution !== null ? <><strong>{source.score}</strong><small>adds {source.contribution} points</small></>
          : <small>{source.status === 'FAILED' ? 'Left out' : 'No score'}</small>}
      </span>
    </li>
  );
}

function Setup({ missing, first, admin }: { missing: IntelSource[]; first: boolean; admin: boolean }) {
  const steps = (
    <>
      <p>{admin ? 'The accounts are free. Put each key in your .env file, then run the start file again.' : 'Whoever runs Straja can do this. The accounts are free.'}</p>
      <ul className="setup">
        {missing.map((source) => (
          <li key={source}>
            <a href={SOURCES[source].signup} target="_blank" rel="noreferrer">{SOURCES[source].name}: get a free key</a>
            <span>{SOURCES[source].variables.map((variable) => <code key={variable}>{variable}</code>)}</span>
          </li>
        ))}
      </ul>
    </>
  );
  return first
    ? <section className="start"><h2>Connect a source to begin</h2>{steps}</section>
    : <details><summary>Get better answers: {missing.map((source) => SOURCES[source].name).join(' and ')} not connected</summary><div className="more">{steps}</div></details>;
}

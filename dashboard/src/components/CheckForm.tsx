import { useState, type SubmitEvent } from 'react';
import { ApiError } from '../api/client';
import { useSaveCheck } from '../api/hooks';
import { CHECK_TYPES, type Check, type CheckType } from '../api/types';
import { duration, label } from '../lib/format';
import { Dialog, Field, Segmented } from './ui';

const EXPLAIN: Record<CheckType, string> = {
  PING: 'Asks the device if it is there. Works for most devices, but Windows PCs and sleeping phones may not answer.',
  HTTP: 'Opens a web page and expects it to load.',
  TCP: 'Knocks on a port. Use 22 for remote login (SSH), 445 for Windows file sharing.',
  TLS_EXPIRY: 'Warns you before the security certificate of a website expires.',
};

export function CheckForm(props: { assetId: number; check?: Check; onClose: () => void; onSaved: () => void }) {
  const { check } = props;
  const save = useSaveCheck(props.assetId, check?.id);
  const [type, setType] = useState<CheckType>(check?.type ?? 'PING');
  const [interval, setInterval] = useState(check?.intervalSeconds ?? 30);
  const [threshold, setThreshold] = useState(check?.failureThreshold ?? 3);
  const fields = save.error instanceof ApiError ? save.error.fields : {};

  const submit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const port = String(form.get('port') ?? '');
    save.mutate(
      {
        type,
        port: port === '' ? null : Number(port),
        path: type === 'HTTP' ? String(form.get('path') || '/') : null,
        tls: type === 'HTTP' && form.has('tls'),
        intervalSeconds: interval,
        timeoutMs: Number(form.get('timeoutMs')),
        failureThreshold: threshold,
        enabled: form.has('enabled'),
      },
      { onSuccess: props.onSaved },
    );
  };

  return (
    <Dialog title={check ? 'Edit check' : 'Add a check'} onClose={props.onClose}>
      <form onSubmit={submit}>
        <Segmented legend="Type of check" value={type} onChange={setType}
          options={CHECK_TYPES.map((value) => ({ value, label: label(value) }))} />
        <p className="muted">{EXPLAIN[type]}</p>
        {type !== 'PING' && <div className="field-row">
          <Field label="Port" error={fields.port} hint={type === 'TCP' ? undefined : type === 'HTTP' ? 'Empty: 80, or 443 with HTTPS' : 'Empty: 443'}>
            {(id, note) => <input id={id} name="port" type="number" min={1} max={65535} required={type === 'TCP'} defaultValue={check?.port ?? ''} aria-describedby={note} />}
          </Field>
          {type === 'HTTP' && (
            <Field label="Path" error={fields.path}>
              {(id, note) => <input id={id} name="path" pattern="/\S*" title="Starts with / and has no spaces" maxLength={255} defaultValue={check?.path ?? '/'} aria-describedby={note} spellCheck={false} />}
            </Field>
          )}
        </div>}
        {type === 'HTTP' && (
          <label className="toggle"><input type="checkbox" name="tls" defaultChecked={check?.tls} /> Use HTTPS</label>
        )}
        <details>
          <summary>Timing</summary>
          <div className="more">
        <div className="field-row">
          <Field label="Every (seconds)" error={fields.intervalSeconds}>
            {(id, note) => <input id={id} type="number" min={10} max={86400} required value={interval} onChange={(e) => setInterval(e.target.valueAsNumber)} aria-describedby={note} />}
          </Field>
          <Field label="Wait for an answer (ms)" error={fields.timeoutMs}>
            {(id, note) => <input id={id} name="timeoutMs" type="number" min={100} max={30000} required defaultValue={check?.timeoutMs ?? 3000} aria-describedby={note} />}
          </Field>
          <Field label="Failures before an incident" error={fields.failureThreshold}>
            {(id, note) => <input id={id} type="number" min={1} max={20} required value={threshold} onChange={(e) => setThreshold(e.target.valueAsNumber)} aria-describedby={note} />}
          </Field>
        </div>
        {interval > 0 && threshold > 0 && (
          <p className="muted">An incident opens after about {duration(interval * threshold * 1000)} of failures.</p>
        )}
          </div>
        </details>
        <label className="toggle">
          <input type="checkbox" name="enabled" defaultChecked={check?.enabled ?? true} /> Run this check
        </label>
        {save.error && Object.keys(fields).length === 0 && <p className="notice notice-down" role="alert">{save.error.message}</p>}
        <footer className="dialog-foot">
          <button type="button" className="btn" onClick={props.onClose}>Cancel</button>
          <button className="btn btn-primary" disabled={save.isPending}>{check ? 'Save changes' : 'Add check'}</button>
        </footer>
      </form>
    </Dialog>
  );
}

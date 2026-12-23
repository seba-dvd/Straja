import { useState, type SubmitEvent } from 'react';
import { ApiError } from '../api/client';
import { useAddDevice, useSaveAsset } from '../api/hooks';
import {
  ASSET_TYPES, CRITICALITIES, LOCATIONS, type Asset, type AssetLocation, type AssetRequest, type AssetType, type Criticality,
} from '../api/types';
import { label } from '../lib/format';
import { DEFAULT_PROBE, PROBES } from '../lib/words';
import { Dialog, Field } from './ui';

/** Name, address and type, then the settings most people never need. */
function DeviceFields({ asset, fields, type, onType }: {
  asset?: Asset; fields: Record<string, string>; type: AssetType; onType: (type: AssetType) => void;
}) {
  return (
    <>
      <Field label="Name" error={fields.name}>
        {(id, note) => <input id={id} name="name" required maxLength={100} defaultValue={asset?.name} aria-describedby={note} autoComplete="off" placeholder="Living room router" />}
      </Field>
      <Field label="Address" error={fields.host} hint="An IP address or host name of something you own.">
        {(id, note) => (
          <input id={id} name="host" required maxLength={253} defaultValue={asset?.host} aria-describedby={note}
            autoComplete="off" spellCheck={false} autoCapitalize="none" placeholder="192.168.1.1" />
        )}
      </Field>
      <Field label="What is it?" error={fields.type}>
        {(id) => (
          <select id={id} value={type} onChange={(event) => onType(event.target.value as AssetType)}>
            {ASSET_TYPES.map((value) => <option key={value} value={value}>{label(value)}</option>)}
          </select>
        )}
      </Field>
    </>
  );
}

function MoreOptions({ asset }: { asset?: Asset }) {
  return (
    <details>
      <summary>More options</summary>
      <div className="more">
        <div className="field-row">
          <Field label="How important is it?" hint="Sets how serious its incidents are.">
            {(id, note) => (
              <select id={id} name="criticality" defaultValue={asset?.criticality ?? 'MEDIUM'} aria-describedby={note}>
                {CRITICALITIES.map((value) => <option key={value} value={value}>{label(value)}</option>)}
              </select>
            )}
          </Field>
          <Field label="Where is it?">
            {(id) => (
              <select id={id} name="location" defaultValue={asset?.location ?? 'HOME'}>
                {LOCATIONS.map((value) => <option key={value} value={value}>{label(value)}</option>)}
              </select>
            )}
          </Field>
        </div>
        <label className="toggle">
          <input type="checkbox" name="enabled" defaultChecked={asset?.enabled ?? true} /> Watch this device
        </label>
      </div>
    </details>
  );
}

function readDevice(form: FormData, type: AssetType): AssetRequest {
  return {
    name: String(form.get('name')).trim(),
    host: String(form.get('host')).trim(),
    type,
    criticality: form.get('criticality') as Criticality,
    location: form.get('location') as AssetLocation,
    enabled: form.has('enabled'),
  };
}

function Footer({ error, busy, action, onClose }: { error: Error | null; busy: boolean; action: string; onClose: () => void }) {
  const hasFields = error instanceof ApiError && Object.keys(error.fields).length > 0;
  return (
    <>
      {error && !hasFields && <p className="notice notice-down" role="alert">{error.message}</p>}
      <footer className="dialog-foot">
        <button type="button" className="btn" onClick={onClose}>Cancel</button>
        <button className="btn btn-primary" disabled={busy}>{action}</button>
      </footer>
    </>
  );
}

export function EditDevice(props: { asset: Asset; onClose: () => void }) {
  const [type, setType] = useState(props.asset.type);
  const save = useSaveAsset(props.asset.id);
  const submit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    save.mutate(readDevice(new FormData(event.currentTarget), type), { onSuccess: props.onClose });
  };
  return (
    <Dialog title={`Edit ${props.asset.name}`} onClose={props.onClose}>
      <form onSubmit={submit}>
        <DeviceFields asset={props.asset} fields={save.error instanceof ApiError ? save.error.fields : {}} type={type} onType={setType} />
        <MoreOptions asset={props.asset} />
        <Footer error={save.error} busy={save.isPending} action="Save changes" onClose={props.onClose} />
      </form>
    </Dialog>
  );
}

/** Adds the device and its first check together, so it is being watched when the dialog closes. */
export function AddDevice(props: { onClose: () => void; onAdded: (asset: Asset, watched: boolean) => void }) {
  const [type, setType] = useState<AssetType>('ROUTER');
  const [chosen, setChosen] = useState<string | null>(null);
  const add = useAddDevice();
  const probe = PROBES.find((option) => option.value === (chosen ?? DEFAULT_PROBE[type]));

  const submit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const check = probe?.check;
    add.mutate(
      {
        device: readDevice(form, type),
        check: check
          ? { ...check, port: check.port === 0 ? Number(form.get('port')) : check.port, intervalSeconds: 30, timeoutMs: 3000, failureThreshold: 3, enabled: true }
          : null,
      },
      { onSuccess: ({ asset, watched }) => props.onAdded(asset, watched) },
    );
  };

  return (
    <Dialog title="Add a device" onClose={props.onClose}>
      <form onSubmit={submit}>
        <DeviceFields fields={add.error instanceof ApiError ? add.error.fields : {}} type={type} onType={setType} />
        <div className="field-row">
          <Field label="How can Straja tell it is online?" hint={probe?.value === 'ping' ? 'Works for most devices. Windows PCs and sleeping phones may not answer.' : probe?.check ? 'Checked every 30 seconds. You can add more checks later.' : 'Straja cannot watch it until you add a check.'}>
            {(id, note) => (
              <select id={id} value={probe?.value} onChange={(event) => setChosen(event.target.value)} aria-describedby={note}>
                {PROBES.map((option) => <option key={option.value} value={option.value}>{option.text}</option>)}
              </select>
            )}
          </Field>
          {probe?.value === 'port' && (
            <Field label="Port number">
              {(id) => <input id={id} name="port" type="number" min={1} max={65535} required />}
            </Field>
          )}
        </div>
        <MoreOptions />
        <Footer error={add.error} busy={add.isPending} action="Add device" onClose={props.onClose} />
      </form>
    </Dialog>
  );
}

import type { SubmitEvent } from 'react';
import { ApiError } from '../api/client';
import { useSaveAsset } from '../api/hooks';
import {
  ASSET_TYPES, CRITICALITIES, LOCATIONS, type Asset, type AssetLocation, type AssetType, type Criticality,
} from '../api/types';
import { label } from '../lib/format';
import { Dialog, Field } from './ui';

export function AssetForm(props: { asset?: Asset; onClose: () => void; onSaved: (asset: Asset) => void }) {
  const { asset } = props;
  const save = useSaveAsset(asset?.id);
  const fields = save.error instanceof ApiError ? save.error.fields : {};

  const submit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    save.mutate(
      {
        name: String(form.get('name')).trim(),
        host: String(form.get('host')).trim(),
        type: form.get('type') as AssetType,
        criticality: form.get('criticality') as Criticality,
        location: form.get('location') as AssetLocation,
        enabled: form.has('enabled'),
      },
      { onSuccess: props.onSaved },
    );
  };

  const select = (name: 'type' | 'criticality' | 'location', title: string, options: readonly string[], initial: string) => (
    <Field label={title} error={fields[name]}>
      {(id) => (
        <select id={id} name={name} defaultValue={asset?.[name] ?? initial}>
          {options.map((option) => <option key={option} value={option}>{label(option)}</option>)}
        </select>
      )}
    </Field>
  );

  return (
    <Dialog title={asset ? `Edit ${asset.name}` : 'Add an asset'} onClose={props.onClose}>
      <form onSubmit={submit}>
        <Field label="Name" error={fields.name}>
          {(id, note) => <input id={id} name="name" required maxLength={100} defaultValue={asset?.name} aria-describedby={note} autoComplete="off" />}
        </Field>
        <Field label="Hostname or IP address" error={fields.host} hint="It must be on the allowlist: MONITOR_ALLOWED_TARGETS in .env.">
          {(id, note) => (
            <input id={id} name="host" required maxLength={253} defaultValue={asset?.host} aria-describedby={note}
              autoComplete="off" spellCheck={false} autoCapitalize="none" />
          )}
        </Field>
        <div className="field-row">
          {select('type', 'Type', ASSET_TYPES, 'SERVER')}
          {select('criticality', 'Criticality', CRITICALITIES, 'MEDIUM')}
          {select('location', 'Location', LOCATIONS, 'HOME')}
        </div>
        <label className="toggle">
          <input type="checkbox" name="enabled" defaultChecked={asset?.enabled ?? true} /> Monitor this asset
        </label>
        {save.error && Object.keys(fields).length === 0 && <p className="notice notice-down" role="alert">{save.error.message}</p>}
        <footer className="dialog-foot">
          <button type="button" className="btn" onClick={props.onClose}>Cancel</button>
          <button className="btn btn-primary" disabled={save.isPending}>{asset ? 'Save changes' : 'Add asset'}</button>
        </footer>
      </form>
    </Dialog>
  );
}

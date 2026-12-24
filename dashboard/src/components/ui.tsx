import { CircleAlert, CircleCheck, CircleDashed, CircleX, X } from 'lucide-react';
import { useEffect, useId, useRef, type ReactNode } from 'react';
import type { IncidentStatus, OverallStatus, Severity } from '../api/types';
import { ago, dateTime, label } from '../lib/format';
import { AREAS, type Area } from './areas';

const STATUS_ICON = { UP: CircleCheck, DEGRADED: CircleAlert, DOWN: CircleX, UNKNOWN: CircleDashed };

/** The title of a main page, with the icon and color it has in the menu. */
export function PageTitle({ area }: { area: Area }) {
  const { name, icon: Icon } = AREAS[area];
  return <div className="page-title"><span className="area-icon"><Icon aria-hidden="true" /></span><h1>{name}</h1></div>;
}

export function StatusBadge({ status }: { status: OverallStatus }) {
  const Icon = STATUS_ICON[status];
  return (
    <span className={`status status-${status.toLowerCase()}`}>
      <Icon aria-hidden="true" /> {label(status)}
    </span>
  );
}

export const SeverityBadge = ({ severity }: { severity: Severity }) => (
  <span className={`severity severity-${severity.toLowerCase()}`}>{label(severity)}</span>
);

export const IncidentBadge = ({ status }: { status: IncidentStatus }) => (
  <span className={`tag tag-${status.toLowerCase()}`}>{label(status)}</span>
);

export const Ago = ({ at, now }: { at: string; now: number }) => (
  <time dateTime={at} title={dateTime(at)}>{ago(at, now)}</time>
);

export function Empty({ title, children, action }: { title: string; children: ReactNode; action?: ReactNode }) {
  return (
    <div className="empty">
      <h2>{title}</h2>
      <p>{children}</p>
      {action}
    </div>
  );
}

export function LoadError({ error, retry }: { error: Error; retry: () => void }) {
  return (
    <div className="notice notice-down" role="alert">
      <span>{error.message}</span>
      <button className="btn" onClick={retry}>Try again</button>
    </div>
  );
}

export const Skeleton = ({ rows = 3 }: { rows?: number }) => (
  <div className="skeleton" role="status" aria-label="Loading">
    {Array.from({ length: rows }, (_, row) => <span key={row} />)}
  </div>
);

/** Pick one of a few options; built on radio buttons for keyboard support. */
export function Segmented<T extends string>(props: {
  legend: string;
  options: readonly { value: T; label: string }[];
  value: T;
  onChange: (value: T) => void;
}) {
  const name = useId();
  return (
    <fieldset className="segmented">
      <legend className="sr-only">{props.legend}</legend>
      {props.options.map((option) => (
        <label key={option.value}>
          <input
            type="radio"
            name={name}
            checked={option.value === props.value}
            onChange={() => props.onChange(option.value)}
          />
          <span>{option.label}</span>
        </label>
      ))}
    </fieldset>
  );
}

/** Modal on the native dialog element, which provides the focus trap and Escape. Mount it to open it. */
export function Dialog(props: { title: string; onClose: () => void; children: ReactNode; className?: string }) {
  const ref = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  useEffect(() => {
    const dialog = ref.current;
    dialog?.showModal();
    return () => dialog?.close();
  }, []);
  return (
    <dialog
      ref={ref}
      className={props.className}
      aria-labelledby={titleId}
      onCancel={(event) => {
        event.preventDefault();
        props.onClose();
      }}
    >
      <header className="dialog-head">
        <h2 id={titleId}>{props.title}</h2>
        <button type="button" className="btn btn-icon" aria-label="Close" onClick={props.onClose}><X /></button>
      </header>
      {props.children}
    </dialog>
  );
}

export function Field(props: { label: string; hint?: string; error?: string; children: (id: string, describedBy?: string) => ReactNode }) {
  const id = useId();
  const note = props.error ?? props.hint;
  return (
    <div className={props.error ? 'field field-error' : 'field'}>
      <label htmlFor={id}>{props.label}</label>
      {props.children(id, note ? `${id}-note` : undefined)}
      {note && <small id={`${id}-note`}>{note}</small>}
    </div>
  );
}

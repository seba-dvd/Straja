import { useRemove } from '../api/hooks';
import { Dialog } from './ui';

export function ConfirmRemove(props: { title: string; text: string; path: string; onClose: () => void; onRemoved: () => void }) {
  const remove = useRemove(props.path);
  return (
    <Dialog title={props.title} onClose={props.onClose}>
      <p>{props.text}</p>
      {remove.error && <p className="notice notice-down" role="alert">{remove.error.message}</p>}
      <footer className="dialog-foot">
        <button className="btn" autoFocus onClick={props.onClose}>Cancel</button>
        <button className="btn btn-danger" disabled={remove.isPending} onClick={() => remove.mutate(undefined, { onSuccess: props.onRemoved })}>
          Delete
        </button>
      </footer>
    </Dialog>
  );
}

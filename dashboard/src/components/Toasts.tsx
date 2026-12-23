import { X } from 'lucide-react';
import { useCallback, useRef, useState, type ReactNode } from 'react';
import { Link } from 'react-router';
import { ToastContext, type Toast } from './toast-context';

const VISIBLE_MS = 8000;

export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<(Toast & { id: number })[]>([]);
  const nextId = useRef(0);
  const dismiss = useCallback((id: number) => setToasts((all) => all.filter((toast) => toast.id !== id)), []);
  const show = useCallback((toast: Toast) => {
    const id = nextId.current++;
    setToasts((all) => [...all.slice(-3), { ...toast, id }]);
    setTimeout(() => dismiss(id), VISIBLE_MS);
  }, [dismiss]);

  return (
    <ToastContext value={show}>
      {children}
      <div className="toasts" role="status" aria-live="polite">
        {toasts.map((toast) => (
          <div key={toast.id} className={`toast toast-${toast.tone}`}>
            <div>
              <strong>{toast.title}</strong>
              {toast.text && <p>{toast.text}</p>}
              {toast.to && <Link to={toast.to} onClick={() => dismiss(toast.id)}>View incident</Link>}
            </div>
            <button className="btn btn-icon" aria-label="Dismiss" onClick={() => dismiss(toast.id)}><X /></button>
          </div>
        ))}
      </div>
    </ToastContext>
  );
}

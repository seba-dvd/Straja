import { createContext, useContext } from 'react';

export interface Toast {
  tone: 'up' | 'down' | 'neutral';
  title: string;
  text?: string;
  to?: string;
}

export const ToastContext = createContext<(toast: Toast) => void>(() => undefined);
export const useToast = () => useContext(ToastContext);

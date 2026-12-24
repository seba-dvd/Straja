import { useState } from 'react';

export type Theme = 'system' | 'light' | 'dark';
const KEY = 'straja.theme';
const NEXT: Record<Theme, Theme> = { system: 'light', light: 'dark', dark: 'system' };

export function useTheme() {
  const [theme, setTheme] = useState<Theme>(() => (document.documentElement.dataset.theme as Theme) ?? 'system');
  const cycle = () => {
    const next = NEXT[theme];
    if (next === 'system') {
      delete document.documentElement.dataset.theme;
      localStorage.removeItem(KEY);
    } else {
      document.documentElement.dataset.theme = next;
      localStorage.setItem(KEY, next);
    }
    setTheme(next);
  };
  return { theme, cycle };
}

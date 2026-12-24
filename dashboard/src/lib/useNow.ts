import { useEffect, useState } from 'react';

/** The current time, refreshed so that relative times ("2m ago") stay true. */
export function useNow(interval = 5000): number {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), interval);
    return () => clearInterval(timer);
  }, [interval]);
  return now;
}

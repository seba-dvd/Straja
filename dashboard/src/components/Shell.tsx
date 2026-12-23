import { Fingerprint, House, LogOut, Monitor, Moon, Search, Server, Siren, Sun, Swords } from 'lucide-react';
import { useEffect, useState, type ReactNode } from 'react';
import { useAuth } from 'react-oidc-context';
import { NavLink } from 'react-router';
import { useSession } from '../auth/session';
import { label } from '../lib/format';
import { useTheme } from '../lib/theme';
import { Logo } from './Logo';
import { QuickSearch } from './QuickSearch';
import { useIncidentWatch } from './useIncidentWatch';

const THEME_ICON = { system: Monitor, light: Sun, dark: Moon };

export function Shell({ children }: { children: ReactNode }) {
  const auth = useAuth();
  const session = useSession();
  const { theme, cycle } = useTheme();
  const activeIncidents = useIncidentWatch();
  const [searching, setSearching] = useState(false);
  const ThemeIcon = THEME_ICON[theme];

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault();
        // Not on top of another dialog, where a half-filled form could get lost behind it.
        if (!document.querySelector('dialog[open]')) setSearching(true);
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, []);

  return (
    <div className="shell">
      <a className="skip" href="#main">Skip to content</a>
      <header className="side">
        <NavLink to="/" className="brand"><Logo /> Straja</NavLink>
        <button className="search-button" onClick={() => setSearching(true)}>
          <Search aria-hidden="true" /> <span>Search</span> <kbd>Ctrl K</kbd>
        </button>
        <nav aria-label="Main">
          <NavLink to="/" end><House aria-hidden="true" /> Home</NavLink>
          <NavLink to="/assets"><Server aria-hidden="true" /> Devices</NavLink>
          <NavLink to="/incidents">
            <Siren aria-hidden="true" /> Incidents
            {activeIncidents > 0 && (
              <span className="count" aria-label={`${activeIncidents} active`}>{activeIncidents}</span>
            )}
          </NavLink>
          <NavLink to="/attacks"><Swords aria-hidden="true" /> Attacks</NavLink>
          <NavLink to="/lookup"><Fingerprint aria-hidden="true" /> IP lookup</NavLink>
        </nav>
        <div className="account">
          <p>
            <strong>{session.username}</strong>
            <span>{session.role ? label(session.role) : 'No role'}</span>
          </p>
          <button className="btn btn-icon" onClick={cycle} aria-label={`Theme: ${theme}. Change theme`} title={`Theme: ${theme}`}>
            <ThemeIcon />
          </button>
          <button
            className="btn btn-icon"
            aria-label="Sign out"
            title="Sign out"
            onClick={() => {
              sessionStorage.removeItem('straja.resume');
              void auth.signoutRedirect();
            }}
          >
            <LogOut />
          </button>
        </div>
      </header>
      <main id="main" tabIndex={-1}>{children}</main>
      {searching && <QuickSearch onClose={() => setSearching(false)} />}
    </div>
  );
}

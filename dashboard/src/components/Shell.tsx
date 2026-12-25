import { KeyRound, LogOut, Monitor, Moon, Search, Sun } from 'lucide-react';
import { useEffect, useState, type ReactNode } from 'react';
import { useAuth } from 'react-oidc-context';
import { NavLink, useLocation } from 'react-router';
import { PASSWORD_CHANGED, returnTo, useSession } from '../auth/session';
import { label } from '../lib/format';
import { useTheme } from '../lib/theme';
import { AREA_NAMES, AREAS, areaOf } from './areas';
import { Logo } from './Logo';
import { QuickSearch } from './QuickSearch';
import { useToast } from './toast-context';
import { useIncidentWatch } from './useIncidentWatch';

const THEME_ICON = { system: Monitor, light: Sun, dark: Moon };

export function Shell({ children }: { children: ReactNode }) {
  const auth = useAuth();
  const session = useSession();
  const { theme, cycle } = useTheme();
  const activeIncidents = useIncidentWatch();
  const area = areaOf(useLocation().pathname);
  const [searching, setSearching] = useState(false);
  const toast = useToast();
  const ThemeIcon = THEME_ICON[theme];

  useEffect(() => {
    if (sessionStorage.getItem(PASSWORD_CHANGED) === null) return;
    sessionStorage.removeItem(PASSWORD_CHANGED);
    toast({ tone: 'up', title: 'Your password was changed', text: 'Use the new one from now on.' });
  }, [toast]);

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
          {AREA_NAMES.map((key) => {
            const { path, name, icon: Icon } = AREAS[key];
            return (
              <NavLink key={key} to={path} end={key === 'home'} data-area={key}>
                <Icon aria-hidden="true" /> {name}
                {key === 'incidents' && activeIncidents > 0 && (
                  <span className="count" aria-label={`${activeIncidents} active`}>{activeIncidents}</span>
                )}
              </NavLink>
            );
          })}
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
            aria-label="Change your password"
            title="Change your password"
            // Keycloak asks for the new password on its own page, then comes back here.
            onClick={() => void auth.signinRedirect({ extraQueryParams: { kc_action: 'UPDATE_PASSWORD' }, state: returnTo() })}
          >
            <KeyRound />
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
      <main id="main" tabIndex={-1} data-area={area}>{children}</main>
      {searching && <QuickSearch onClose={() => setSearching(false)} />}
    </div>
  );
}

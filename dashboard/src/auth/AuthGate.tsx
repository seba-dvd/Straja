import { useEffect, useState, type ReactNode } from 'react';
import { hasAuthParams, useAuth } from 'react-oidc-context';
import { Logo } from '../components/Logo';
import { WatchScene } from '../components/WatchScene';
import { ownAddress } from './oidc';
import { goBack, returnTo } from './session';

const RESUME_KEY = 'straja.resume';

/** Signing in works at one address only. A page opened at another one goes there; true when the setting is unusable. */
function useWrongAddress() {
  const [wrong, setWrong] = useState(false);
  useEffect(() => {
    ownAddress().then(
      (address) => {
        if (address === null) setWrong(true);
        // Joined as text: resolving a path like //other.site against the address would leave it.
        else if (address !== window.location.origin) window.location.replace(address + returnTo().returnTo);
      },
      () => undefined, // Keycloak is still starting. Signing in says so.
    );
  }, []);
  return wrong;
}

/** Shows the app only to a signed-in user; after a reload it resumes the Keycloak session without a click. */
export function AuthGate({ children }: { children: ReactNode }) {
  const auth = useAuth();
  const wrongAddress = useWrongAddress();
  const signedIn = auth.isAuthenticated;
  const canResume =
    !signedIn && !auth.isLoading && !auth.activeNavigator && !auth.error && !hasAuthParams() &&
    sessionStorage.getItem(RESUME_KEY) !== null;

  useEffect(() => {
    if (signedIn) sessionStorage.setItem(RESUME_KEY, '1');
  }, [signedIn]);

  const { signinRedirect } = auth;
  useEffect(() => {
    if (!canResume) return;
    // Removed first, so an ended Keycloak session shows the sign-in screen instead of a redirect loop.
    sessionStorage.removeItem(RESUME_KEY);
    void signinRedirect({ prompt: 'none', state: returnTo() });
  }, [canResume, signinRedirect]);

  const { error } = auth;
  useEffect(() => {
    // Otherwise a reload or the next sign-in would take this old answer for a new one.
    if (error && hasAuthParams()) goBack((error.innerError as { state?: unknown } | undefined)?.state);
  }, [error]);

  if (signedIn) return children;
  if (auth.isLoading || auth.activeNavigator || canResume) {
    return (
      <main className="gate" aria-busy="true">
        <Logo />
        <p role="status">Checking your session…</p>
      </main>
    );
  }

  const sessionEnded = auth.error && /login_required|Login required/.test(auth.error.message);
  return (
    <main className="gate">
      <div className="gate-art hero-up"><WatchScene tone="up" tall /></div>
      <div className="gate-body">
        <h1>Straja</h1>
        <p>Keeps watch over your network, and tells you when something goes wrong.</p>
        {wrongAddress && (
          <p className="notice notice-down" role="alert">
            The address of Straja is not set correctly. In <code>.env</code>, <code>STRAJA_URL</code> must look like{' '}
            <code>https://straja.example.ts.net</code>, in small letters and without a slash at the end. Then start
            Straja again.
          </p>
        )}
        {auth.error && !wrongAddress && (
          <p className="notice notice-down" role="alert">
            {sessionEnded
              ? 'Your session ended. Sign in again to continue.'
              : `Sign-in did not work. Straja may still be starting. Wait a minute, then try again. (${auth.error.message})`}
          </p>
        )}
        <button
          className="btn btn-primary btn-lg"
          onClick={() => void auth.signinRedirect({ state: returnTo() }).catch(() => undefined)}
        >
          Sign in
        </button>
      </div>
    </main>
  );
}

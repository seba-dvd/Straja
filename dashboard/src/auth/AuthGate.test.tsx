import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { AuthGate } from './AuthGate';

// What Keycloak answers. A plain function: Vitest reports a rejection inside vi.fn even when the page handles it.
let answer: () => Promise<string | null>;
vi.mock('./oidc', () => ({ ownAddress: () => answer() }));
let error: unknown;
vi.mock('react-oidc-context', () => ({
  hasAuthParams: () => window.location.search.includes('state='),
  useAuth: () => ({ isAuthenticated: false, isLoading: false, signinRedirect: vi.fn(), error }),
}));

describe('sign-in page', () => {
  it('says what to do when the address is not set correctly', async () => {
    answer = () => Promise.resolve(null);
    render(<AuthGate>app</AuthGate>);
    expect(await screen.findByRole('alert')).toHaveTextContent('STRAJA_URL must look like https://straja.example.ts.net');
  });

  it('offers to sign in at the right address', async () => {
    answer = () => Promise.resolve(window.location.origin);
    render(<AuthGate>app</AuthGate>);
    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeVisible();
    expect(screen.queryByRole('alert')).toBeNull();
    expect(screen.queryByText('app')).toBeNull();
  });

  it('puts the wanted page back when the session has ended', async () => {
    answer = () => Promise.resolve(window.location.origin);
    error = { message: 'login_required', innerError: { state: { returnTo: '/incidents?status=OPEN' } } };
    window.history.replaceState({}, '', '/?error=login_required&state=x');
    render(<AuthGate>app</AuthGate>);
    expect(await screen.findByRole('alert')).toHaveTextContent('Your session ended');
    expect(window.location.pathname + window.location.search).toBe('/incidents?status=OPEN');
    error = undefined;
  });

  it('offers to sign in while Keycloak is starting', async () => {
    answer = () => Promise.reject(new Error('502'));
    render(<AuthGate>app</AuthGate>);
    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeVisible();
    expect(screen.queryByRole('alert')).toBeNull();
  });
});

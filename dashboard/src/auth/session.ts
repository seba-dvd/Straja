import { useAuth } from 'react-oidc-context';
import { atLeast, roleFromToken } from './roles';

/** Set in sessionStorage when Keycloak reports a new password, until the page has told the user. */
export const PASSWORD_CHANGED = 'straja.password-changed';

/** Where to return after a visit to Keycloak, carried there and back in the OIDC state. */
export function returnTo() {
  return { returnTo: window.location.pathname + window.location.search };
}

/** Puts the page back that returnTo() remembered, in place of the address with Keycloak's answer. */
export function goBack(state: unknown) {
  window.history.replaceState({}, '', (state as { returnTo?: string } | null | undefined)?.returnTo ?? '/');
}

export function useSession() {
  const { user } = useAuth();
  const role = roleFromToken(user?.access_token);
  return {
    username: user?.profile.preferred_username ?? 'user',
    role,
    canEdit: atLeast(role, 'ANALYST'),
    canDelete: atLeast(role, 'ADMIN'),
  };
}

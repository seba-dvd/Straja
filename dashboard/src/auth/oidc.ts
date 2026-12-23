import { InMemoryWebStorage, UserManager, WebStorageStateStore } from 'oidc-client-ts';

const origin = window.location.origin;

/**
 * Tokens live in memory only, so injected script cannot read them back from web storage (ADR 0007).
 * Only the short-lived PKCE state of a login in progress is kept in sessionStorage.
 */
export const userManager = new UserManager({
  authority: import.meta.env.VITE_OIDC_AUTHORITY ?? 'http://localhost:8180/realms/straja',
  client_id: import.meta.env.VITE_OIDC_CLIENT_ID ?? 'straja-web',
  redirect_uri: `${origin}/`,
  post_logout_redirect_uri: `${origin}/`,
  scope: 'openid',
  automaticSilentRenew: true,
  userStore: new WebStorageStateStore({ store: new InMemoryWebStorage() }),
  stateStore: new WebStorageStateStore({ store: window.sessionStorage }),
});

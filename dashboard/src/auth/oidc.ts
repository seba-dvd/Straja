import { InMemoryWebStorage, UserManager, WebStorageStateStore } from 'oidc-client-ts';

const origin = window.location.origin;

/**
 * Keycloak answers under the dashboard's own address (ADR 0012).
 * Tokens live in memory only, so injected script cannot read them back from web storage (ADR 0007).
 * Only the short-lived PKCE state of a login in progress is kept in sessionStorage.
 */
export const userManager = new UserManager({
  authority: `${origin}/auth/realms/straja`,
  client_id: 'straja-web',
  redirect_uri: `${origin}/`,
  post_logout_redirect_uri: `${origin}/`,
  scope: 'openid',
  automaticSilentRenew: true,
  userStore: new WebStorageStateStore({ store: new InMemoryWebStorage() }),
  stateStore: new WebStorageStateStore({ store: window.sessionStorage }),
});

/**
 * The one address where signing in works (STRAJA_URL), or null when that setting is not a usable address.
 * Keycloak names it, so the dashboard needs no setting of its own.
 */
export async function ownAddress(): Promise<string | null> {
  const issuer = await userManager.metadataService.getIssuer();
  const address = new URL(issuer).origin;
  return issuer === `${address}/auth/realms/straja` ? address : null;
}

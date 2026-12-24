export type Role = 'VIEWER' | 'ANALYST' | 'ADMIN';

const RANK: Role[] = ['VIEWER', 'ANALYST', 'ADMIN'];

/**
 * Highest realm role in a Keycloak access token. The signature is not checked: this only decides which buttons
 * to show. The gateway and the services enforce the real rules.
 */
export function roleFromToken(accessToken: string | undefined): Role | null {
  try {
    const payload = (accessToken ?? '').split('.')[1] ?? '';
    const bytes = Uint8Array.from(atob(payload.replace(/-/g, '+').replace(/_/g, '/')), (c) => c.charCodeAt(0));
    const claims = JSON.parse(new TextDecoder().decode(bytes)) as { realm_access?: { roles?: unknown } };
    const roles = claims.realm_access?.roles;
    return Array.isArray(roles) ? (RANK.findLast((role) => roles.includes(role)) ?? null) : null;
  } catch {
    return null;
  }
}

export function atLeast(role: Role | null, required: Role): boolean {
  return role !== null && RANK.indexOf(role) >= RANK.indexOf(required);
}

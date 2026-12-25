import { describe, expect, it, vi } from 'vitest';
import { ownAddress, userManager } from './oidc';

describe('the address of Straja', () => {
  it('signs in under the address of the dashboard', () => {
    expect(userManager.settings.authority).toBe(`${window.location.origin}/auth/realms/straja`);
    expect(userManager.settings.redirect_uri).toBe(`${window.location.origin}/`);
  });

  it.each([
    ['https://straja.example.ts.net/auth/realms/straja', 'https://straja.example.ts.net'],
    ['http://localhost:5173/auth/realms/straja', 'http://localhost:5173'],
    ['https://straja.example.ts.net//auth/realms/straja', null], // STRAJA_URL ends with a slash
    ['https://Straja.example.ts.net/auth/realms/straja', null], // browsers write the name in small letters
    ['http://localhost:8180/realms/straja', null], // what Keycloak falls back to when STRAJA_URL is not an address
  ])('takes it from Keycloak: %s', async (issuer, expected) => {
    vi.spyOn(userManager.metadataService, 'getIssuer').mockResolvedValue(issuer);
    expect(await ownAddress()).toBe(expected);
  });
});

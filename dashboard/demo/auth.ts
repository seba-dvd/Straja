/**
 * Stands in for signing in (vite.demo.config.ts): the demo has no accounts. The visitor may press every button, because
 * nothing they do leaves the page.
 */
const claims = { realm_access: { roles: ['ADMIN'] } };
const user = { access_token: `demo.${btoa(JSON.stringify(claims))}.demo`, profile: { preferred_username: 'visitor' } };

/** Asks the demo bar to explain a button that has nothing to do here. */
export const DEMO_NOTE = 'straja-demo-note';
const note = (text: string) => {
  window.dispatchEvent(new CustomEvent(DEMO_NOTE, { detail: text }));
  return Promise.resolve();
};
const auth = {
  user,
  signinRedirect: () => note('In your own Straja you change your password here.'),
  signoutRedirect: () => note('In your own Straja you sign out here.'),
};

export const useAuth = () => auth;
export const userManager = { getUser: () => Promise.resolve(user), removeUser: () => Promise.resolve() };

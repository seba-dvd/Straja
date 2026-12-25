import '@fontsource-variable/archivo';
import './styles.css';
import { MutationCache, QueryCache, QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { AuthProvider } from 'react-oidc-context';
import { BrowserRouter } from 'react-router';
import { ApiError } from './api/client';
import { App } from './App';
import { AuthGate } from './auth/AuthGate';
import { userManager } from './auth/oidc';
import { PASSWORD_CHANGED } from './auth/session';
import { ToastProvider } from './components/Toasts';

/** A rejected token cannot recover by retrying: drop it, which brings back the sign-in screen. */
function onError(error: Error) {
  if (error instanceof ApiError && error.status === 401) void userManager.removeUser();
}

const queryClient = new QueryClient({
  queryCache: new QueryCache({ onError }),
  mutationCache: new MutationCache({ onError }),
  defaultOptions: {
    queries: {
      staleTime: 5000,
      retry: (failures, error) => failures < 2 && !(error instanceof ApiError && error.status >= 400 && error.status < 500),
    },
  },
});

const root = document.getElementById('root');
if (!root) throw new Error('#root is missing');

createRoot(root).render(
  <StrictMode>
    <AuthProvider
      userManager={userManager}
      onSigninCallback={(user) => {
        const changed = new URLSearchParams(window.location.search).get('kc_action_status') === 'success';
        if (changed) sessionStorage.setItem(PASSWORD_CHANGED, '1');
        const target = (user?.state as { returnTo?: string } | undefined)?.returnTo ?? '/';
        window.history.replaceState({}, '', target);
        // The router may already be mounted; tell it that the address changed.
        window.dispatchEvent(new PopStateEvent('popstate'));
      }}
    >
      <AuthGate>
        <QueryClientProvider client={queryClient}>
          <BrowserRouter>
            <ToastProvider>
              <App />
            </ToastProvider>
          </BrowserRouter>
        </QueryClientProvider>
      </AuthGate>
    </AuthProvider>
  </StrictMode>,
);

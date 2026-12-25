import '@fontsource-variable/archivo';
import '../src/styles.css';
import './demo.css';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router';
import { App } from '../src/App';
import { ToastProvider } from '../src/components/Toasts';
import { DemoBar } from './DemoBar';
import { DemoServer } from './server';

const server = new DemoServer();
window.fetch = server.fetch as typeof window.fetch;

const queryClient = new QueryClient({ defaultOptions: { queries: { staleTime: 5000, retry: false } } });
const root = document.getElementById('root');
if (!root) throw new Error('#root is missing');

createRoot(root).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <BrowserRouter basename={import.meta.env.BASE_URL}>
        <ToastProvider>
          <App />
          <DemoBar server={server} />
        </ToastProvider>
      </BrowserRouter>
    </QueryClientProvider>
  </StrictMode>,
);

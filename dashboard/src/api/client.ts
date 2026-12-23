import { userManager } from '../auth/oidc';
import type { Page } from './types';

export class ApiError extends Error {
  readonly status: number;
  /** Messages per form field, from the ProblemDetail "errors" property. */
  readonly fields: Record<string, string>;

  constructor(status: number, message: string, fields: Record<string, string> = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.fields = fields;
  }
}

const FALLBACK: Record<number, string> = {
  401: 'Your session ended. Sign in again.',
  403: 'Your role does not allow this.',
  404: 'This item no longer exists.',
  429: 'Too many requests. Wait a few seconds and try again.',
};

export async function api<T>(method: 'GET' | 'POST' | 'PUT' | 'DELETE', path: string, body?: unknown): Promise<T> {
  const user = await userManager.getUser();
  let response: Response;
  try {
    response = await fetch(path, {
      method,
      headers: {
        Accept: 'application/json',
        ...(user && { Authorization: `Bearer ${user.access_token}` }),
        ...(body !== undefined && { 'Content-Type': 'application/json' }),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError(0, 'Straja cannot be reached. Check that the gateway is running.');
  }
  if (response.ok) {
    return (response.status === 204 ? undefined : await response.json()) as T;
  }
  if (response.status === 401 && user) {
    // The token is no longer accepted: show the sign-in screen instead of old data that looks current.
    // The resume flag goes first, so a server that refuses every token cannot cause a login loop.
    sessionStorage.removeItem('straja.resume');
    await userManager.removeUser();
  }
  const problem = (await response.json().catch(() => ({}))) as { detail?: string; errors?: Record<string, string> };
  throw new ApiError(
    response.status,
    problem.detail ??
      FALLBACK[response.status] ??
      (response.status >= 500 ? 'A Straja service is not responding. Try again in a moment.' : 'The request failed.'),
    problem.errors,
  );
}

/** The services cap a page at 100 items. */
export const MAX_PAGE_SIZE = 100;

export async function fetchAll<T>(path: string): Promise<T[]> {
  const items: T[] = [];
  const separator = path.includes('?') ? '&' : '?';
  for (let page = 0; ; page++) {
    const result = await api<Page<T>>('GET', `${path}${separator}page=${page}&size=${MAX_PAGE_SIZE}`);
    items.push(...result.content);
    if (page + 1 >= result.totalPages) return items;
  }
}

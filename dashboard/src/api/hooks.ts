import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, fetchAll, MAX_PAGE_SIZE } from './client';
import type {
  Alert, Asset, AssetRequest, AssetStatus, AttackEvent, AttackSource, AttackStatus, AttackSummary, AttackWindow, Check, CheckRequest, CheckResult, Incident, IncidentEvent,
  IncidentStatus, IntelStatus, IpReputation, LatencySeries, Page, RecentLookup, Severity, TimeWindow, Uptime,
} from './types';

/** Checks run every 10 seconds at most, so refreshing faster would show nothing new. */
const LIVE = 10_000;
const SLOW = 60_000;

export const useAssetStatuses = () =>
  useQuery({
    queryKey: ['assets', 'status'],
    queryFn: () => fetchAll<AssetStatus>('/api/assets/status'),
    refetchInterval: LIVE,
  });

export const useAsset = (id: number) =>
  useQuery({ queryKey: ['assets', id], queryFn: () => api<Asset>('GET', `/api/assets/${id}`) });

export const useChecks = (assetId: number) =>
  useQuery({
    queryKey: ['assets', assetId, 'checks'],
    queryFn: () => fetchAll<Check>(`/api/assets/${assetId}/checks`),
    refetchInterval: LIVE,
  });

export const useUptime = (assetId: number, window: TimeWindow) =>
  useQuery({
    queryKey: ['assets', assetId, 'uptime', window],
    queryFn: () => api<Uptime>('GET', `/api/assets/${assetId}/uptime?window=${window}`),
    refetchInterval: SLOW,
  });

export const useLatency = (checkId: number, window: TimeWindow) =>
  useQuery({
    queryKey: ['checks', checkId, 'latency', window],
    queryFn: () => api<LatencySeries>('GET', `/api/checks/${checkId}/latency?window=${window}`),
    refetchInterval: window === '1h' ? LIVE : SLOW,
    placeholderData: (previous) => (previous?.checkId === checkId ? previous : undefined),
  });

export const useLatestResults = (checkId: number) =>
  useQuery({
    queryKey: ['checks', checkId, 'results'],
    queryFn: () => api<Page<CheckResult>>('GET', `/api/checks/${checkId}/results?size=8`),
    refetchInterval: LIVE,
  });

export interface IncidentFilter {
  status?: IncidentStatus;
  severity?: Severity;
  assetId?: number;
  page?: number;
  size?: number;
}

export const useIncidents = (filter: IncidentFilter) =>
  useQuery({
    queryKey: ['incidents', 'list', filter],
    queryFn: () => {
      const query = new URLSearchParams();
      for (const [key, value] of Object.entries(filter)) if (value !== undefined) query.set(key, String(value));
      return api<Page<Incident>>('GET', `/api/incidents?${query}`);
    },
    refetchInterval: LIVE,
    placeholderData: keepPreviousData,
  });

/** Every incident that is not resolved: OPEN first, then ACKNOWLEDGED. */
export const useActiveIncidents = () =>
  useQuery({
    queryKey: ['incidents', 'active'],
    queryFn: async () => {
      const [open, acknowledged] = await Promise.all([
        fetchAll<Incident>('/api/incidents?status=OPEN'),
        fetchAll<Incident>('/api/incidents?status=ACKNOWLEDGED'),
      ]);
      // An incident acknowledged between the two requests would be in both.
      return [...new Map([...open, ...acknowledged].map((incident) => [incident.id, incident])).values()];
    },
    refetchInterval: LIVE,
    refetchIntervalInBackground: true,
  });

export const useIncident = (id: number) =>
  useQuery({
    queryKey: ['incidents', id],
    queryFn: () => api<Incident>('GET', `/api/incidents/${id}`),
    refetchInterval: LIVE,
  });

/** Newest first; an incident that stays open collects a repeat event per signal, so only the last 100 are loaded. */
export const useIncidentEvents = (id: number) =>
  useQuery({
    queryKey: ['incidents', id, 'events'],
    queryFn: () => api<Page<IncidentEvent>>('GET', `/api/incidents/${id}/events?size=${MAX_PAGE_SIZE}&sort=id,desc`),
    refetchInterval: LIVE,
  });

export const useIncidentAlerts = (id: number) =>
  useQuery({
    queryKey: ['incidents', id, 'alerts'],
    queryFn: () => fetchAll<Alert>(`/api/incidents/${id}/alerts`),
    refetchInterval: LIVE,
  });

function useWrite<V, R>(area: 'assets' | 'incidents', write: (variables: V) => Promise<R>) {
  const client = useQueryClient();
  return useMutation({
    mutationFn: write,
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: [area] });
      if (area === 'assets') void client.invalidateQueries({ queryKey: ['checks'] });
    },
  });
}

export const useSaveAsset = (id?: number) =>
  useWrite('assets', (body: AssetRequest) =>
    id === undefined ? api<Asset>('POST', '/api/assets', body) : api<Asset>('PUT', `/api/assets/${id}`, body));

/** A device with its first check. When only the check fails the device is kept, and the caller offers to add one. */
export const useAddDevice = () =>
  useWrite('assets', async ({ device, check }: { device: AssetRequest; check: CheckRequest | null }) => {
    const asset = await api<Asset>('POST', '/api/assets', device);
    const watched = check !== null &&
      await api<Check>('POST', `/api/assets/${asset.id}/checks`, check).then(() => true, () => false);
    return { asset, watched };
  });

export const useSaveCheck = (assetId: number, id?: number) =>
  useWrite('assets', (body: CheckRequest) =>
    id === undefined
      ? api<Check>('POST', `/api/assets/${assetId}/checks`, body)
      : api<Check>('PUT', `/api/checks/${id}`, body));

/** Not invalidated here: refetching the deleted item before leaving its page would flash a 404. */
export const useRemove = (path: string) => useMutation({ mutationFn: () => api<undefined>('DELETE', path) });

export const useIncidentAction = (id: number) =>
  useWrite('incidents', ({ action, comment }: { action: 'ack' | 'resolve' | 'comments'; comment: string }) =>
    api<unknown>('POST', `/api/incidents/${id}/${action}`, { comment: comment || null }));

export const useIntelStatus = () =>
  useQuery({ queryKey: ['intel', 'status'], queryFn: () => api<IntelStatus>('GET', '/api/intel/status') });

/** Costs provider quota, so it never refetches on its own. */
export const useIpLookup = (ip: string, enabled: boolean) => {
  const client = useQueryClient();
  return useQuery({
    queryKey: ['intel', 'ip', ip],
    queryFn: async () => {
      const result = await api<IpReputation>('GET', `/api/intel/ip/${encodeURIComponent(ip)}`);
      void client.invalidateQueries({ queryKey: ['intel', 'lookups'] });
      return result;
    },
    enabled: enabled && ip !== '',
    staleTime: Infinity,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
    retry: false,
  });
};

export const useRecentLookups = () =>
  useQuery({ queryKey: ['intel', 'lookups'], queryFn: () => api<Page<RecentLookup>>('GET', '/api/intel/lookups?size=10') });

export const useAttackStatus = (enabled = true) =>
  useQuery({
    queryKey: ['attacks', 'status'],
    queryFn: () => api<AttackStatus>('GET', '/api/attacks/status'),
    refetchInterval: LIVE,
    enabled,
  });

export const useAttackSummary = (source: AttackSource, window: AttackWindow, enabled: boolean) =>
  useQuery({
    queryKey: ['attacks', 'summary', source, window],
    queryFn: () => api<AttackSummary>('GET', `/api/attacks/summary?source=${source}&window=${window}`),
    refetchInterval: SLOW,
    enabled,
  });

export const useAttackEvents = (source: AttackSource, ip: string, page: number, enabled: boolean) =>
  useQuery({
    queryKey: ['attacks', 'events', source, ip, page],
    queryFn: () => {
      const query = new URLSearchParams({ source, page: String(page), size: '15' });
      if (ip) query.set('ip', ip);
      return api<Page<AttackEvent>>('GET', `/api/attacks/events?${query}`);
    },
    refetchInterval: SLOW,
    placeholderData: keepPreviousData,
    enabled,
  });

export const usePractice = () => {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (action: 'start' | 'remove') =>
      api<undefined>(action === 'start' ? 'POST' : 'DELETE', '/api/attacks/practice'),
    // Practice opens and closes real incidents, so both areas change.
    onSuccess: () => Promise.all([
      client.invalidateQueries({ queryKey: ['attacks'] }),
      client.invalidateQueries({ queryKey: ['incidents'] }),
    ]),
  });
};

/** Mirrors the DTO records of the services. Instants are ISO-8601 strings in UTC. */

export const ASSET_TYPES = ['SERVER', 'WEBSITE', 'ROUTER', 'IOT', 'VM'] as const;
export const CRITICALITIES = ['LOW', 'MEDIUM', 'HIGH'] as const;
export const LOCATIONS = ['HOME', 'CLOUD'] as const;
export const CHECK_TYPES = ['PING', 'HTTP', 'TCP', 'TLS_EXPIRY'] as const;
export const SEVERITIES = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW', 'INFO'] as const;
export const INCIDENT_STATUSES = ['OPEN', 'ACKNOWLEDGED', 'RESOLVED'] as const;
export const TIME_WINDOWS = ['1h', '24h', '7d', '30d'] as const;

export type AssetType = (typeof ASSET_TYPES)[number];
export type Criticality = (typeof CRITICALITIES)[number];
export type AssetLocation = (typeof LOCATIONS)[number];
export type CheckType = (typeof CHECK_TYPES)[number];
export type Severity = (typeof SEVERITIES)[number];
export type IncidentStatus = (typeof INCIDENT_STATUSES)[number];
export type TimeWindow = (typeof TIME_WINDOWS)[number];
export type CheckStatus = 'UP' | 'DOWN' | 'DEGRADED';
export type OverallStatus = CheckStatus | 'UNKNOWN';

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface AssetRequest {
  name: string;
  host: string;
  type: AssetType;
  criticality: Criticality;
  location: AssetLocation;
  enabled: boolean;
}

export interface Asset extends AssetRequest {
  id: number;
  createdAt: string;
  updatedAt: string;
}

export interface CheckStatusView {
  checkId: number;
  type: CheckType;
  port: number | null;
  path: string | null;
  enabled: boolean;
  currentStatus: CheckStatus | null;
  consecutiveFailures: number;
  failureThreshold: number;
  failing: boolean;
  lastCheckedAt: string | null;
}

export interface AssetStatus extends AssetRequest {
  assetId: number;
  overall: OverallStatus;
  checks: CheckStatusView[];
}

export interface CheckRequest {
  type: CheckType;
  port: number | null;
  path: string | null;
  tls: boolean;
  intervalSeconds: number;
  timeoutMs: number;
  failureThreshold: number;
  enabled: boolean;
}

export interface Check extends CheckRequest {
  id: number;
  assetId: number;
  currentStatus: CheckStatus | null;
  consecutiveFailures: number;
  lastCheckedAt: string | null;
  nextRunAt: string;
}

export interface CheckResult {
  id: number;
  checkId: number;
  status: CheckStatus;
  latencyMs: number | null;
  message: string | null;
  checkedAt: string;
}

export interface Uptime {
  assetId: number;
  window: TimeWindow;
  uptimePercent: number | null;
  totalResults: number;
  downResults: number;
}

export interface LatencyPoint {
  at: string;
  avgLatencyMs: number | null;
  maxLatencyMs: number | null;
  totalResults: number;
  downResults: number;
}

export interface LatencySeries {
  checkId: number;
  window: TimeWindow;
  from: string;
  to: string;
  bucketSeconds: number;
  points: LatencyPoint[];
}

export interface Incident {
  id: number;
  assetId: number | null;
  assetName: string | null;
  source: 'HONEYPOT' | 'PROBE' | 'MONITOR' | 'SIMULATION';
  type: 'ASSET_DOWN' | 'TLS_EXPIRING' | 'NEW_OPEN_PORT' | 'ATTACK';
  severity: Severity;
  status: IncidentStatus;
  title: string;
  mitreTechnique: string | null;
  srcIp: string | null;
  ruleId: string | null;
  occurrenceCount: number;
  openedAt: string;
  lastSeenAt: string;
  ackedAt: string | null;
  resolvedAt: string | null;
}

export type IntelSource = 'ABUSEIPDB' | 'VIRUSTOTAL' | 'GEOLITE';
export type RiskLevel = 'UNKNOWN' | 'LOW' | 'MEDIUM' | 'HIGH';

export interface IntelStatus {
  lookupsAvailable: boolean;
  configured: IntelSource[];
  missing: IntelSource[];
}

export interface SourceResult {
  source: IntelSource;
  status: 'OK' | 'NO_DATA' | 'FAILED' | 'NOT_CONFIGURED';
  score: number | null;
  weight: number;
  contribution: number | null;
  detail: string;
}

export interface RecentLookup {
  ip: string;
  riskScore: number | null;
  riskLevel: RiskLevel;
  countryCode: string | null;
  asn: string | null;
  networkOwner: string | null;
  checkedAt: string;
}

export interface IpReputation extends RecentLookup {
  sources: SourceResult[];
  expiresAt: string;
  cached: boolean;
}

export interface IncidentEvent {
  id: number;
  incidentId: number;
  actor: string;
  action: 'OPENED' | 'DEDUPLICATED' | 'ACKNOWLEDGED' | 'RESOLVED' | 'AUTO_RESOLVED' | 'COMMENTED';
  comment: string | null;
  createdAt: string;
}

export interface Alert {
  id: number;
  channel: 'TELEGRAM' | 'EMAIL';
  trigger: 'OPENED' | 'RESOLVED';
  status: 'SENT' | 'FAILED' | 'SKIPPED';
  detail: string | null;
  createdAt: string;
  sentAt: string | null;
}

export type AttackSource = 'HONEYPOT' | 'SIMULATION';
export const ATTACK_WINDOWS = ['24h', '7d', '30d'] as const;
export type AttackWindow = (typeof ATTACK_WINDOWS)[number];

export interface DetectionRule {
  id: string;
  title: string;
  description: string;
  mitre: string;
  severity: Severity;
  sendsMessage: boolean;
}

export interface AttackStatus {
  honeypotEnabled: boolean;
  honeypotEvents: number;
  lastHoneypotEventAt: string | null;
  practiceEvents: number;
  lookupsEnabled: boolean;
  rules: DetectionRule[];
  rulesProblem: string | null;
}

export interface Attacker {
  ip: string;
  countryCode: string | null;
  networkOwner: string | null;
  riskScore: number | null;
  events: number;
  lastSeenAt: string;
}

export interface ValueCount {
  value: string;
  count: number;
}

export interface AttackSummary {
  from: string;
  to: string;
  events: number;
  attackers: number;
  loginsTried: number;
  loginsSucceeded: number;
  bucketSeconds: number;
  timeline: { at: string; events: number }[];
  topAttackers: Attacker[];
  topCountries: { countryCode: string; attackers: number; events: number }[];
  topUsernames: ValueCount[];
  topPasswords: ValueCount[];
  topCommands: ValueCount[];
}

export interface AttackEvent {
  id: number;
  type: 'CONNECTION' | 'LOGIN_FAILED' | 'LOGIN_SUCCEEDED' | 'COMMAND' | 'FILE_DOWNLOAD';
  srcIp: string;
  username: string | null;
  password: string | null;
  command: string | null;
  sessionId: string | null;
  occurredAt: string;
}
